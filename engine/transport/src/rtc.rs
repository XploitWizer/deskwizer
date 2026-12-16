//! One encrypted WebRTC connection: video out, input back on a data channel.

use crate::{
    session::{MAX_BITRATE, Membership, Session},
    wifi::Network,
};
use axum::body::Bytes;
use axum::extract::ws::WebSocket;
use deskwizer_core::{
    hub::{self, Packet, Subscription},
    protocol::{self, Event as DesktopEvent, MAX_MESSAGE},
};
use std::{
    io,
    net::SocketAddr,
    time::{Duration, Instant},
};
use str0m::{
    Candidate, Event, IceConnectionState, Input, Output, Rtc, RtcError,
    bwe::{Bitrate, BweKind},
    change::SdpOffer,
    channel::ChannelId,
    format::Codec,
    media::{Frequency, MediaTime, Mid, Pt},
    net::{Protocol, Receive},
    rtp::Extension,
};
use tokio::{net::UdpSocket, time::sleep_until};

/// A new receiver asks repeatedly until its first picture arrives; one keyframe answers them all.
const KEYFRAME_PAUSE: Duration = Duration::from_millis(250);

/// Two sound packets are 20 ms apart unless there was silence between them.
const SOUND_GAP_US: u64 = 60_000;

/// Browsers take a silent stream for a broken one and ask for a new picture every few seconds.
const SILENCE: Duration = Duration::from_secs(2);
/// A refreshed picture is followed by a few frames that only sharpen it.
const REFRESH_TAIL: Duration = Duration::from_millis(1500);

pub struct Peer {
    rtc: Rtc,
    socket: UdpSocket,
    address: SocketAddr,
}

impl Peer {
    /// Prepares the phone's side of a connection. Returns it with the SDP answer.
    pub async fn accept(
        offer: &str,
        network: &Network,
        port: u16,
    ) -> Result<(Peer, String), Box<dyn std::error::Error + Send + Sync>> {
        let offer = SdpOffer::from_sdp_string(offer)?;
        // The well-known port suits port forwarding, but only one connection can have it.
        let socket = match network.bind_udp(port).await {
            Ok(socket) => socket,
            Err(_) => network.bind_udp(0).await?,
        };
        let address = socket.local_addr()?;
        let mut rtc = Rtc::builder()
            .set_ice_lite(true) // the phone is directly reachable; only the browser needs to probe
            .clear_codecs()
            .enable_h264(true)
            .enable_opus(true, false)
            .set_extension(5, Extension::PlayoutDelay)
            .enable_bwe(Some(Bitrate::bps(MAX_BITRATE as u64 / 2)))
            .build(Instant::now());
        rtc.bwe()
            .set_bitrate(Bitrate::ZERO, Bitrate::bps(MAX_BITRATE.into()));
        rtc.add_local_candidate(Candidate::host(address, "udp")?);
        let answer = rtc.sdp_api().accept_offer(offer)?.to_sdp_string();
        Ok((
            Peer {
                rtc,
                socket,
                address,
            },
            answer,
        ))
    }

    /// Runs until either side leaves. `grant` is a secret to hand over once the connection is encrypted.
    pub async fn run(self, session: Session, signalling: &mut WebSocket, grant: Option<String>) {
        let mut connection = Connection {
            member: session.join(),
            streams: session.hub().subscribe(),
            session,
            rtc: self.rtc,
            socket: self.socket,
            address: self.address,
            grant,
            track: None,
            sound_track: None,
            sound_sent: None,
            keyframe_asked: None,
            frame_sent: None,
            refreshed_still: false,
        };
        // The page keeps the handshake socket open, so losing it shows at once that the page is gone.
        tokio::select! {
            _ = connection.drive() => {}
            _ = signalling.recv() => {}
        }
    }
}

struct Connection {
    member: Membership,
    session: Session,
    streams: Subscription,
    rtc: Rtc,
    socket: UdpSocket,
    address: SocketAddr,
    grant: Option<String>,
    track: Option<(Mid, Pt)>,
    sound_track: Option<(Mid, Pt)>,
    /// Timestamp of the last sound packet, in microseconds.
    sound_sent: Option<u64>,
    keyframe_asked: Option<Instant>,
    frame_sent: Option<Instant>,
    /// The current still picture was already sent again once.
    refreshed_still: bool,
}

impl Connection {
    async fn drive(&mut self) -> Result<(), RtcError> {
        let mut buf = vec![0; 2000];
        while self.rtc.is_alive() {
            let wake = self.flush().await?;
            tokio::select! {
                biased; // input before video
                received = self.socket.recv_from(&mut buf) => match received {
                    Ok((n, source)) => {
                        if let Ok(contents) = buf[..n].try_into() {
                            let packet = Receive { proto: Protocol::Udp, source, destination: self.address, contents };
                            let input = Input::Receive(Instant::now(), packet);
                            if self.rtc.accepts(&input) {
                                self.rtc.handle_input(input)?;
                            }
                        }
                    }
                    // The browser's port can be briefly closed; the connection decides when to give up.
                    Err(e) if e.kind() == io::ErrorKind::ConnectionRefused => {}
                    Err(_) => return Ok(()),
                },
                Some(data) = self.streams.sound.recv() => self.send_sound(&data)?,
                packet = self.streams.video.recv() => match packet {
                    Some(Packet::Frame(data)) => self.send_frame(&data)?,
                    Some(Packet::Config(_)) => {} // WebRTC negotiates the codec itself
                    None => return Ok(()),
                },
                () = sleep_until(wake.into()) => self.rtc.handle_input(Input::Timeout(Instant::now()))?,
            }
        }
        Ok(())
    }

    /// Sends everything that is ready and returns when to look again.
    async fn flush(&mut self) -> Result<Instant, RtcError> {
        loop {
            match self.rtc.poll_output()? {
                Output::Timeout(at) => return Ok(at),
                Output::Transmit(t) => {
                    // A lost packet is normal on Wi-Fi and is repaired by WebRTC.
                    let _ = self.socket.send_to(&t.contents, t.destination).await;
                }
                Output::Event(event) => self.handle(event)?,
            }
        }
    }

    fn handle(&mut self, event: Event) -> Result<(), RtcError> {
        match event {
            Event::MediaAdded(m) => {
                let Some(writer) = self.rtc.writer(m.mid) else {
                    return Ok(());
                };
                for p in writer.payload_params() {
                    let spec = p.spec();
                    match spec.codec {
                        Codec::H264 if spec.format.packetization_mode == Some(1) => {
                            self.track.get_or_insert((m.mid, p.pt()));
                        }
                        Codec::Opus => {
                            self.sound_track.get_or_insert((m.mid, p.pt()));
                        }
                        _ => {}
                    }
                }
            }
            Event::Connected => self.ask_for_keyframe(),
            Event::IceConnectionStateChange(IceConnectionState::Disconnected) => {
                self.rtc.disconnect()
            }
            Event::ChannelOpen(id, _) => self.greet(id)?,
            Event::ChannelData(d) if d.data.len() <= MAX_MESSAGE => {
                if let Some(event) = protocol::parse(&d.data) {
                    self.session.emit(event);
                }
            }
            Event::KeyframeRequest(_) => {
                let still = self.frame_sent.is_some_and(|t| t.elapsed() > SILENCE);
                // Once is enough for a picture that does not change: WebRTC itself repairs lost packets.
                if !(still && self.refreshed_still) {
                    self.refreshed_still = still;
                    self.ask_for_keyframe();
                }
            }
            Event::EgressBitrateEstimate(BweKind::Twcc { estimate, .. }) => {
                // Leave room for repairs.
                self.member.set_bitrate(estimate.as_u64() * 9 / 10);
            }
            _ => {}
        }
        Ok(())
    }

    fn greet(&mut self, channel: ChannelId) -> Result<(), RtcError> {
        let (width, height) = self.session.size();
        let hello = serde_json::json!({ "width": width, "height": height, "build": crate::build(), "token": self.grant.take() });
        if let Some(mut c) = self.rtc.channel(channel) {
            c.write(false, hello.to_string().as_bytes())?;
        }
        Ok(())
    }

    fn ask_for_keyframe(&mut self) {
        if self
            .keyframe_asked
            .is_none_or(|t| t.elapsed() > KEYFRAME_PAUSE)
        {
            self.keyframe_asked = Some(Instant::now());
            self.session.emit(DesktopEvent::KeyframeNeeded);
        }
    }

    fn send_frame(&mut self, packet: &Bytes) -> Result<(), RtcError> {
        let Some((mid, pt)) = self.track else {
            return Ok(());
        };
        if !self.rtc.is_connected() {
            return Ok(());
        }
        let Some(writer) = self.rtc.writer(mid) else {
            return Ok(());
        };
        self.frame_sent = Some(Instant::now());
        if self
            .keyframe_asked
            .is_some_and(|t| t.elapsed() > REFRESH_TAIL)
        {
            self.refreshed_still = false; // the desktop really changed
        }
        let (pts_us, data) = hub::split(packet);
        let time = MediaTime::new(pts_us * 9 / 100, Frequency::NINETY_KHZ);
        // Show every picture on arrival instead of smoothing playback like a film.
        writer
            .playout_delay(MediaTime::ZERO, MediaTime::ZERO)
            .write(pt, Instant::now(), time, data)
    }

    fn send_sound(&mut self, packet: &Bytes) -> Result<(), RtcError> {
        let Some((mid, pt)) = self.sound_track.filter(|_| self.rtc.is_connected()) else {
            return Ok(());
        };
        let Some(writer) = self.rtc.writer(mid) else {
            return Ok(());
        };
        let (pts_us, data) = hub::split(packet);
        // Nothing is sent while the phone is silent. The browser has to know that this is not loss.
        let resumes = self
            .sound_sent
            .is_none_or(|last| pts_us.saturating_sub(last) > SOUND_GAP_US);
        self.sound_sent = Some(pts_us);
        let time = MediaTime::new(pts_us * 48 / 1000, Frequency::FORTY_EIGHT_KHZ);
        writer
            .start_of_talkspurt(resumes)
            .write(pt, Instant::now(), time, data)
    }
}
