//! Connection for a browser on a computer attached by USB debugging.

use crate::{page, same_origin, session::Session};
use axum::{
    Router,
    extract::{
        Query, State,
        ws::{Message, WebSocket, WebSocketUpgrade},
    },
    http::{HeaderMap, StatusCode},
    response::{IntoResponse, Response},
    routing::get,
};
use deskwizer_core::{
    hub::Packet,
    protocol::{self, Event, MAX_MESSAGE},
};
use futures_util::{SinkExt, StreamExt};
use serde::Deserialize;
use subtle::ConstantTimeEq;
use tokio::net::TcpListener;

/// `listener` must be bound to a loopback address: this connection is not encrypted.
pub async fn serve(listener: TcpListener, session: Session) -> std::io::Result<()> {
    let app = Router::new()
        .route("/", get(async || page("cable")))
        .route("/session", get(connect))
        .with_state(session);
    crate::serve(listener, app).await
}

#[derive(Deserialize)]
struct Auth {
    token: String,
}

async fn connect(
    State(s): State<Session>,
    Query(auth): Query<Auth>,
    headers: HeaderMap,
    ws: WebSocketUpgrade,
) -> Response {
    let allowed = bool::from(auth.token.as_bytes().ct_eq(s.token().as_bytes()));
    if !allowed || !same_origin(&headers) {
        return StatusCode::FORBIDDEN.into_response();
    }
    ws.max_message_size(MAX_MESSAGE)
        .on_upgrade(move |socket| run(socket, s))
}

async fn run(socket: WebSocket, s: Session) {
    let (mut tx, mut rx) = socket.split();
    let _member = s.join();
    let mut streams = s.hub().subscribe();
    s.emit(Event::KeyframeNeeded);

    // Input has its own task so it never waits behind video.
    let session = s.clone();
    let mut input = tokio::spawn(async move {
        while let Some(Ok(msg)) = rx.next().await {
            if let Message::Binary(b) = msg
                && let Some(event) = protocol::parse(&b)
                && !session.emit(event)
            {
                break;
            }
        }
    });
    let (width, height) = s.size();
    let output = async {
        loop {
            let packet = tokio::select! {
                Some(sound) = streams.sound.recv() => Packet::Frame(sound),
                Some(video) = streams.video.recv() => video,
                else => break,
            };
            let msg = match packet {
                Packet::Config(codec) => Message::Text(
                    serde_json::json!({ "codec": codec, "width": width, "height": height, "build": crate::build() }).to_string().into(),
                ),
                Packet::Frame(b) => Message::Binary(b),
            };
            if tx.send(msg).await.is_err() {
                break;
            }
        }
    };
    tokio::select! { _ = output => {}, _ = &mut input => {} }
    input.abort();
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::{sync::mpsc, time::Duration};
    use tokio_tungstenite::{
        connect_async,
        tungstenite::{Message as Ws, client::IntoClientRequest},
    };

    async fn start() -> (String, Session, mpsc::Receiver<Event>) {
        let listener = TcpListener::bind("127.0.0.1:0").await.unwrap();
        let addr = listener.local_addr().unwrap().to_string();
        let (events, rx) = mpsc::channel();
        let session = Session::new(events, "secret".into(), (1920, 1080));
        tokio::spawn(serve(listener, session.clone()));
        (addr, session, rx)
    }

    #[tokio::test]
    async fn rejects_wrong_token_and_foreign_sites() {
        let (addr, ..) = start().await;
        assert!(
            connect_async(format!("ws://{addr}/session?token=nope"))
                .await
                .is_err()
        );
        assert!(connect_async(format!("ws://{addr}/session")).await.is_err());
        let mut req = format!("ws://{addr}/session?token=secret")
            .into_client_request()
            .unwrap();
        req.headers_mut()
            .insert("origin", "http://evil.example".parse().unwrap());
        assert!(connect_async(req).await.is_err());
    }

    #[tokio::test(flavor = "multi_thread")]
    async fn carries_video_out_and_input_back() {
        let (addr, session, events) = start().await;
        let (mut ws, _) = connect_async(format!("ws://{addr}/session?token=secret"))
            .await
            .unwrap();
        let next = || events.recv_timeout(Duration::from_secs(2)).unwrap();
        assert_eq!(
            (next(), next()),
            (Event::Receivers(1), Event::KeyframeNeeded)
        );

        session
            .hub()
            .set_parameter_sets(&[0, 0, 1, 0x67, 0x42, 0xc0, 0x29]);
        session.hub().push(b"picture", true, 7);
        let text = ws.next().await.unwrap().unwrap().into_text().unwrap();
        let config: serde_json::Value = serde_json::from_str(&text).unwrap();
        assert_eq!(config["codec"], "avc1.42c029");
        assert_eq!(
            (&config["width"], &config["height"]),
            (&1920.into(), &1080.into())
        );
        assert_eq!(config["build"], crate::build());
        assert!(
            ws.next()
                .await
                .unwrap()
                .unwrap()
                .into_data()
                .ends_with(b"picture")
        );

        ws.send(Ws::binary(vec![1u8, 0, 0, 5, 0, 6, 0]))
            .await
            .unwrap();
        session.hub().push_sound(b"opus", 9);
        let sound = ws.next().await.unwrap().unwrap().into_data();
        assert_eq!((sound[0], &sound[9..]), (2, &b"opus"[..]));
        assert!(matches!(next(), Event::Pointer { x: 5, y: 6, .. }));
        drop(ws);
        assert_eq!((next(), next()), (Event::Receivers(0), Event::ReceiverLeft));
    }
}
