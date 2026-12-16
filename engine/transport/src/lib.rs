//! Serves the browser receiver and connects it to the desktop.
//!
//! * [`cable`] works over USB debugging: the browser talks to its own computer, video and input
//!   share one WebSocket.
//! * [`wifi`] works over the network: a WebSocket carries only the handshake, then everything is
//!   encrypted WebRTC.

mod cable;
mod rtc;
mod session;
mod wifi;

use axum::{
    Router,
    http::{HeaderMap, header},
    response::{Html, IntoResponse},
    serve::ListenerExt,
};
use deskwizer_core::pairing;
use std::sync::LazyLock;
use tokio::net::TcpListener;

pub use cable::serve as serve_cable;
pub use session::Session;
pub use wifi::WifiServer;

const PAGE: &str = include_str!("../../../receiver/web/dist/index.html");

async fn serve(listener: TcpListener, app: Router) -> std::io::Result<()> {
    // Small input and frame packets must leave immediately.
    let listener = listener.tap_io(|tcp| {
        let _ = tcp.set_nodelay(true);
    });
    axum::serve(listener, app).await
}

/// Identifies this version of the page, so that an outdated one can notice and reload.
fn build() -> &'static str {
    static BUILD: LazyLock<String> = LazyLock::new(|| pairing::digest(PAGE)[..12].to_owned());
    &BUILD
}

/// The receiver page. It picks the connection to use from `data-link`.
fn page(link: &'static str) -> impl IntoResponse {
    (
        [
            (header::CACHE_CONTROL, "no-store"),
            (header::REFERRER_POLICY, "no-referrer"),
            (header::X_FRAME_OPTIONS, "DENY"),
        ],
        Html(
            PAGE.replacen("data-link=\"\"", &format!("data-link=\"{link}\""), 1)
                .replacen("data-build=\"\"", &format!("data-build=\"{}\"", build()), 1),
        ),
    )
}

/// Stops other websites open in the same browser from connecting.
fn same_origin(headers: &HeaderMap) -> bool {
    let text = |name| headers.get(name).and_then(|v| v.to_str().ok());
    match (text(header::ORIGIN), text(header::HOST)) {
        (None, _) => true, // not a browser
        (Some(origin), Some(host)) => origin.split_once("://").is_some_and(|(_, o)| o == host),
        _ => false,
    }
}
