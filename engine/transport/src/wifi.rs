//! Connection over the local network: pairing on a WebSocket, then [`crate::rtc`].
//! [`deskwizer_core::pairing`] explains why this is safe on plain HTTP.

use crate::{page, rtc, same_origin, session::Session};
use axum::{
    Router,
    extract::{
        State,
        ws::{Message, WebSocket, WebSocketUpgrade},
    },
    http::{HeaderMap, StatusCode},
    response::{IntoResponse, Response},
    routing::get,
};
use deskwizer_core::pairing::{self, Side};
use serde::{Deserialize, Serialize, de::DeserializeOwned};
use std::{collections::HashMap, net::Ipv4Addr, str::FromStr, time::Duration};
use tokio::{
    net::{TcpListener, UdpSocket},
    task::AbortHandle,
    time::timeout,
};

/// An SDP offer from a browser is under 10 kB.
const MAX_HANDSHAKE: usize = 64 * 1024;
const HANDSHAKE_TIME: Duration = Duration::from_secs(10);
const APPROVAL_TIME: Duration = Duration::from_secs(60);

/// One of the phone's networks, like `192.168.1.5%wlan0`.
#[derive(Clone, Debug, PartialEq, Eq, Hash)]
pub struct Network {
    pub ip: Ipv4Addr,
    pub interface: String,
}

impl FromStr for Network {
    type Err = ();

    fn from_str(text: &str) -> Result<Self, ()> {
        let (ip, interface) = text.split_once('%').ok_or(())?;
        Ok(Network {
            ip: ip.parse().map_err(|_| ())?,
            interface: interface.to_owned(),
        })
    }
}

impl Network {
    /// Binds a UDP socket whose packets really leave through this network. Android otherwise prefers
    /// the network with internet access, for example mobile data over a Wi-Fi without internet.
    pub async fn bind_udp(&self, port: u16) -> std::io::Result<UdpSocket> {
        let socket = UdpSocket::bind((self.ip, port)).await?;
        #[cfg(any(target_os = "android", target_os = "linux"))]
        if let Err(e) = socket.bind_device(Some(self.interface.as_bytes())) {
            // Older kernels reserve this for root. The usual route is right in most cases.
            eprintln!("Cannot pin the connection to {}: {e}", self.interface);
        }
        Ok(socket)
    }
}

/// Listens on the phone's current networks and follows them as they change.
pub struct WifiServer {
    session: Session,
    port: u16,
    listening: HashMap<Network, AbortHandle>,
}

impl WifiServer {
    pub fn new(session: Session, port: u16) -> Self {
        WifiServer {
            session,
            port,
            listening: HashMap::new(),
        }
    }

    /// Starts and stops listening so that exactly `networks` are served. Returns those that work.
    pub async fn set_networks(&mut self, networks: &[Network]) -> Vec<Ipv4Addr> {
        self.listening.retain(|network, task| {
            let keep = networks.contains(network) && !task.is_finished();
            if !keep {
                task.abort();
            }
            keep
        });
        for network in networks {
            if self.listening.contains_key(network) {
                continue;
            }
            if let Ok(listener) = TcpListener::bind((network.ip, self.port)).await {
                let app = router(self.session.clone(), network.clone(), self.port);
                let task = tokio::spawn(crate::serve(listener, app));
                self.listening.insert(network.clone(), task.abort_handle());
            }
        }
        networks
            .iter()
            .filter(|n| self.listening.contains_key(n))
            .map(|n| n.ip)
            .collect()
    }
}

#[derive(Clone)]
struct Endpoint {
    session: Session,
    network: Network,
    port: u16,
}

fn router(session: Session, network: Network, port: u16) -> Router {
    Router::new()
        .route("/", get(async || page("wifi")))
        .route("/pair", get(connect))
        .with_state(Endpoint {
            session,
            network,
            port,
        })
}

async fn connect(State(e): State<Endpoint>, headers: HeaderMap, ws: WebSocketUpgrade) -> Response {
    if !same_origin(&headers) {
        return StatusCode::FORBIDDEN.into_response();
    }
    ws.max_message_size(MAX_HANDSHAKE)
        .on_upgrade(async move |mut socket| {
            if let Err(reason) = pair(&mut socket, e).await {
                let _ = send(&mut socket, &Reply::Error { error: reason }).await;
            }
        })
}

#[derive(Deserialize)]
struct Hello {
    offer: String,
    #[serde(flatten)]
    proof: Proof,
}

#[derive(Deserialize)]
#[serde(untagged)]
enum Proof {
    Signed { nonce: String, signature: String },
    Ask { commitment: String },
}

#[derive(Deserialize)]
struct Reveal {
    nonce: String,
}

#[derive(Serialize)]
#[serde(untagged)]
enum Reply<'a> {
    Signed { answer: &'a str, signature: String },
    Ask { answer: &'a str, nonce: &'a str },
    Error { error: &'static str },
}

async fn pair(socket: &mut WebSocket, e: Endpoint) -> Result<(), &'static str> {
    let hello: Hello = receive(socket).await?;
    if let Proof::Signed { nonce, signature } = &hello.proof
        && !pairing::verify(
            e.session.token(),
            Side::Receiver,
            nonce,
            &hello.offer,
            signature,
        )
    {
        return Err("expired");
    }
    let (peer, answer) = rtc::Peer::accept(&hello.offer, &e.network, e.port)
        .await
        .map_err(|_| "unsupported")?;

    match hello.proof {
        Proof::Signed { nonce, .. } => {
            let signature = pairing::sign(e.session.token(), Side::Phone, &nonce, &answer);
            send(
                socket,
                &Reply::Signed {
                    answer: &answer,
                    signature,
                },
            )
            .await?;
            peer.run(e.session, socket, None).await;
        }
        Proof::Ask { commitment } => {
            let mut random = [0; 16];
            getrandom::fill(&mut random).map_err(|_| "failed")?;
            let nonce = pairing::hex(&random);
            send(
                socket,
                &Reply::Ask {
                    answer: &answer,
                    nonce: &nonce,
                },
            )
            .await?;
            let reveal: Reveal = receive(socket).await?;
            if pairing::digest(&reveal.nonce) != commitment {
                return Err("failed");
            }
            let code = pairing::code(&hello.offer, &answer, &reveal.nonce, &nonce);
            let mut request = e.session.ask(code).ok_or("busy")?;
            let answered = tokio::select! {
                answer = timeout(APPROVAL_TIME, request.answered()) => answer.unwrap_or(false),
                _ = socket.recv() => return Ok(()), // the page was closed
            };
            if !answered {
                return Err("refused");
            }
            // From now on this browser can come back without asking.
            let token = e.session.token().to_owned();
            peer.run(e.session, socket, Some(token)).await;
        }
    }
    Ok(())
}

async fn receive<T: DeserializeOwned>(socket: &mut WebSocket) -> Result<T, &'static str> {
    match timeout(HANDSHAKE_TIME, socket.recv()).await {
        Ok(Some(Ok(Message::Text(text)))) => serde_json::from_str(&text).map_err(|_| "failed"),
        _ => Err("failed"),
    }
}

async fn send(socket: &mut WebSocket, reply: &Reply<'_>) -> Result<(), &'static str> {
    let text = serde_json::to_string(reply).map_err(|_| "failed")?;
    socket
        .send(Message::Text(text.into()))
        .await
        .map_err(|_| "failed")
}

#[cfg(test)]
mod tests {
    use super::*;
    use futures_util::{SinkExt, StreamExt};
    use std::sync::mpsc;
    use tokio_tungstenite::{connect_async, tungstenite::Message as Ws};

    async fn attempt(
        hello: serde_json::Value,
    ) -> (String, mpsc::Receiver<deskwizer_core::protocol::Event>) {
        let (events, rx) = mpsc::channel();
        let session = Session::new(events, "secret".into(), (1920, 1080));
        let listener = TcpListener::bind("127.0.0.1:0").await.unwrap();
        let address = listener.local_addr().unwrap();
        tokio::spawn(crate::serve(
            listener,
            router(session, "127.0.0.1%lo".parse().unwrap(), address.port()),
        ));
        let (mut ws, _) = connect_async(format!("ws://{address}/pair")).await.unwrap();
        ws.send(Ws::text(hello.to_string())).await.unwrap();
        (
            ws.next()
                .await
                .unwrap()
                .unwrap()
                .into_text()
                .unwrap()
                .to_string(),
            rx,
        )
    }

    #[tokio::test]
    async fn refuses_forged_and_malformed_offers() {
        let forged = pairing::sign("guess", Side::Receiver, "n", "v=0");
        let (reply, events) =
            attempt(serde_json::json!({ "offer": "v=0", "nonce": "n", "signature": forged })).await;
        assert_eq!(reply, r#"{"error":"expired"}"#);
        assert!(events.try_recv().is_err());

        // A signature for another offer must not be reusable.
        let reused = pairing::sign("secret", Side::Receiver, "n", "another offer");
        let (reply, _) =
            attempt(serde_json::json!({ "offer": "v=0", "nonce": "n", "signature": reused })).await;
        assert_eq!(reply, r#"{"error":"expired"}"#);

        let (reply, events) =
            attempt(serde_json::json!({ "offer": "rubbish", "commitment": "c" })).await;
        assert_eq!(reply, r#"{"error":"unsupported"}"#);
        assert!(
            events.try_recv().is_err(),
            "the user was bothered by a broken offer"
        );

        let (reply, _) = attempt(serde_json::json!({ "offer": "v=0" })).await;
        assert_eq!(reply, r#"{"error":"failed"}"#);
    }
}
