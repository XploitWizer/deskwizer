//! State shared by all connections.

use deskwizer_core::{hub::Hub, protocol::Event};
use std::{
    collections::HashMap,
    sync::{Arc, Mutex, mpsc::Sender},
    time::{Duration, Instant},
};
use tokio::sync::oneshot;

/// Used while no connection has reported a limit. Matches the encoder's starting value.
pub const MAX_BITRATE: u32 = 8_000_000;
const MIN_BITRATE: u32 = 500_000;
/// After a refusal nobody can ask again for a while, so a stranger cannot pester the user.
const REFUSAL_PAUSE: Duration = Duration::from_secs(30);

#[derive(Clone)]
pub struct Session(Arc<Inner>);

struct Inner {
    hub: Hub,
    events: Sender<Event>,
    token: String,
    size: (u32, u32),
    shared: Mutex<Shared>,
}

#[derive(Default)]
struct Shared {
    next_id: u32,
    /// Bits per second each connected receiver can take.
    receivers: HashMap<u32, u32>,
    bitrate: Option<u32>,
    request: Option<(u32, oneshot::Sender<bool>)>,
    refused: Option<Instant>,
}

impl Session {
    pub fn new(events: Sender<Event>, token: String, size: (u32, u32)) -> Self {
        Session(Arc::new(Inner {
            hub: Hub::default(),
            events,
            token,
            size,
            shared: Mutex::default(),
        }))
    }

    pub fn hub(&self) -> &Hub {
        &self.0.hub
    }

    pub fn token(&self) -> &str {
        &self.0.token
    }

    pub fn size(&self) -> (u32, u32) {
        self.0.size
    }

    /// Returns false when the desktop is shutting down.
    pub fn emit(&self, event: Event) -> bool {
        self.0.events.send(event).is_ok()
    }

    /// Counts a receiver for as long as the result is kept.
    pub fn join(&self) -> Membership {
        let mut s = self.0.shared.lock().unwrap();
        s.next_id += 1;
        let id = s.next_id;
        s.receivers.insert(id, MAX_BITRATE);
        self.emit(Event::Receivers(s.receivers.len() as u32));
        Membership {
            session: self.clone(),
            id,
        }
    }

    /// Asks the user, showing `code`. `None` means another request is open or one was just refused.
    pub fn ask(&self, code: u32) -> Option<Request> {
        let mut s = self.0.shared.lock().unwrap();
        if s.request.is_some() || s.refused.is_some_and(|t| t.elapsed() < REFUSAL_PAUSE) {
            return None;
        }
        s.next_id += 1;
        let id = s.next_id;
        let (tx, answer) = oneshot::channel();
        s.request = Some((id, tx));
        self.emit(Event::ApprovalNeeded { id, code });
        Some(Request {
            session: self.clone(),
            id,
            answer,
        })
    }

    /// The user's answer to request `id`.
    pub fn decide(&self, id: u32, allow: bool) {
        let mut s = self.0.shared.lock().unwrap();
        if let Some((_, tx)) = s.request.take_if(|(open, _)| *open == id) {
            if !allow {
                s.refused = Some(Instant::now());
            }
            let _ = tx.send(allow);
            self.emit(Event::ApprovalClosed { id });
        }
    }

    fn update_bitrate(&self, s: &mut Shared) {
        let wanted = s.receivers.values().copied().min().unwrap_or(MAX_BITRATE);
        let now = s.bitrate.unwrap_or(MAX_BITRATE);
        // Retuning the encoder for every wobble would do more harm than good.
        if wanted.abs_diff(now) * 10 > now {
            s.bitrate = Some(wanted);
            self.emit(Event::Bitrate(wanted));
        }
    }
}

pub struct Membership {
    session: Session,
    id: u32,
}

impl Membership {
    pub fn set_bitrate(&self, bits_per_second: u64) {
        let limit = bits_per_second.clamp(MIN_BITRATE.into(), MAX_BITRATE.into()) as u32;
        let mut s = self.session.0.shared.lock().unwrap();
        s.receivers.insert(self.id, limit);
        self.session.update_bitrate(&mut s);
    }
}

impl Drop for Membership {
    fn drop(&mut self) {
        let mut s = self.session.0.shared.lock().unwrap();
        s.receivers.remove(&self.id);
        self.session.update_bitrate(&mut s);
        self.session
            .emit(Event::Receivers(s.receivers.len() as u32));
        self.session.emit(Event::ReceiverLeft);
    }
}

/// An open question to the user. Dropping it withdraws the question.
pub struct Request {
    session: Session,
    id: u32,
    answer: oneshot::Receiver<bool>,
}

impl Request {
    pub async fn answered(&mut self) -> bool {
        (&mut self.answer).await.unwrap_or(false)
    }
}

impl Drop for Request {
    fn drop(&mut self) {
        let mut s = self.session.0.shared.lock().unwrap();
        if s.request.take_if(|(open, _)| *open == self.id).is_some() {
            self.session.emit(Event::ApprovalClosed { id: self.id });
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::sync::mpsc;

    fn session() -> (Session, mpsc::Receiver<Event>) {
        let (tx, rx) = mpsc::channel();
        (Session::new(tx, "secret".into(), (1920, 1080)), rx)
    }

    #[tokio::test]
    async fn one_question_at_a_time_and_a_pause_after_no() {
        let (s, events) = session();
        let mut first = s.ask(123).unwrap();
        assert_eq!(
            events.recv().unwrap(),
            Event::ApprovalNeeded {
                id: first.id,
                code: 123
            }
        );
        assert!(s.ask(4).is_none());
        s.decide(first.id + 1, true); // an outdated answer changes nothing
        s.decide(first.id, true);
        assert!(first.answered().await);

        let abandoned = s.ask(5).unwrap();
        drop(abandoned);
        let mut refused = s.ask(6).unwrap();
        s.decide(refused.id, false);
        assert!(!refused.answered().await);
        assert!(s.ask(7).is_none());
    }

    #[test]
    fn slowest_receiver_sets_the_bitrate() {
        let (s, events) = session();
        let (a, b) = (s.join(), s.join());
        a.set_bitrate(2_000_000);
        b.set_bitrate(4_000_000);
        a.set_bitrate(2_050_000); // too small a change to matter
        drop(a);
        a_few(&events, &[2_000_000, 4_000_000]);
        b.set_bitrate(1);
        drop(b);
        a_few(&events, &[MIN_BITRATE, MAX_BITRATE]);
    }

    fn a_few(events: &mpsc::Receiver<Event>, expected: &[u32]) {
        let seen: Vec<_> = events
            .try_iter()
            .filter_map(|e| {
                if let Event::Bitrate(b) = e {
                    Some(b)
                } else {
                    None
                }
            })
            .collect();
        assert_eq!(seen, expected);
    }
}
