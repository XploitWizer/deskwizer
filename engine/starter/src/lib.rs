//! Starts the helper from the phone itself, without a computer.
//!
//! Android lets a paired client run commands through "Wireless debugging". Here the app is the
//! client and the phone it runs on is the device, so every connection goes to 127.0.0.1.

use libadb::{
    Connection, ConnectionConfig, Error, Feature, HostBanner, TlsClientConfig, TlsIdentity,
    TokioTcp,
    error::AuthError,
    keys::{AdbKey, KeyName, rsa::rand_core::OsRng},
    pairing::{PairingError, pair as adb_pair},
    shell::v2,
    transport::tls::MaybeTls,
};
use std::{
    fs, future::Future, io::Write, net::Ipv4Addr, os::unix::fs::OpenOptionsExt, path::Path,
    time::Duration,
};
use tokio::{net::TcpStream, time::timeout};

/// How the key appears under "Paired devices" in Android's settings.
const KEY_NAME: &str = "Deskwizer@this-phone";
const PAIR_TIME: Duration = Duration::from_secs(15);
/// Starting the desktop on a slow phone takes several seconds.
const RUN_TIME: Duration = Duration::from_secs(40);

#[derive(Debug, PartialEq, Eq)]
pub enum Failure {
    /// The pairing code was mistyped or has expired.
    WrongCode,
    /// Android no longer accepts our key, so pairing is needed again.
    NotPaired,
    /// Nothing listens on the port, for example because Android is just restarting the service.
    Unreachable,
    Other(String),
}

fn other(e: impl std::fmt::Display) -> Failure {
    Failure::Other(e.to_string())
}

/// Makes Android trust the key in `key_file`, which is created if missing.
pub fn pair(key_file: &Path, port: u16, code: &str) -> Result<(), Failure> {
    block_on(PAIR_TIME, async {
        let key = load_or_create(key_file)?;
        let mut transport = MaybeTls::plain(connect(port).await?);
        match adb_pair(&mut transport, &tls(&key)?, &key, code, &mut OsRng).await {
            Ok(_) => Ok(()),
            Err(PairingError::WrongCode | PairingError::Closed) => Err(Failure::WrongCode),
            Err(e) => Err(other(e)),
        }
    })
}

/// Runs a shell command with USB debugging rights. Returns its output; a failed command is an error.
pub fn run(key_file: &Path, port: u16, command: &str) -> Result<String, Failure> {
    block_on(RUN_TIME, async {
        if !key_file.exists() {
            return Err(Failure::NotPaired);
        }
        let key = load_or_create(key_file)?;
        let tls = tls(&key)?;
        let transport = MaybeTls::plain(connect(port).await?);
        let banner = HostBanner::Features(&[Feature::ShellV2]);
        let mut adb =
            Connection::connect_tls(transport, key, banner, ConnectionConfig::embedded(), &tls)
                .await
                .map_err(|e| {
                    if rejected(&e) {
                        Failure::NotPaired
                    } else {
                        other(e)
                    }
                })?;
        let out = v2::exec(&mut adb, command, &mut [0; 8192])
            .await
            .map_err(other)?;
        let text = String::from_utf8_lossy(&out.stdout).trim().to_owned();
        match out.exit_code {
            0 => Ok(text),
            _ => Err(Failure::Other(text)),
        }
    })
}

fn rejected<E>(e: &Error<libadb::transport::tls::TlsError<E>>) -> bool {
    match e {
        Error::Auth(AuthError::KeyNotTrusted | AuthError::TlsClosedBeforeConnect) => true,
        Error::Io(e) => e.is_key_rejected(),
        _ => false,
    }
}

async fn connect(port: u16) -> Result<TokioTcp, Failure> {
    let tcp = TcpStream::connect((Ipv4Addr::LOCALHOST, port))
        .await
        .map_err(|_| Failure::Unreachable)?;
    tcp.set_nodelay(true).map_err(other)?;
    Ok(TokioTcp::new(tcp))
}

fn tls(key: &AdbKey) -> Result<TlsClientConfig, Failure> {
    let identity = TlsIdentity::from_key(key, &mut OsRng).map_err(other)?;
    TlsClientConfig::adb(&identity).map_err(other)
}

fn load_or_create(file: &Path) -> Result<AdbKey, Failure> {
    let name = KeyName::new(KEY_NAME).map_err(other)?;
    if file.exists() {
        let pem = fs::read_to_string(file).map_err(other)?;
        return AdbKey::from_pkcs8_pem(&pem, &mut OsRng, name).map_err(other);
    }
    let key = AdbKey::generate(&mut OsRng, name).map_err(other)?;
    // This key can control the phone, so nobody else may read it.
    let mut out = fs::OpenOptions::new()
        .write(true)
        .create_new(true)
        .mode(0o600)
        .open(file)
        .map_err(other)?;
    out.write_all(key.to_pkcs8_pem().map_err(other)?.as_bytes())
        .map_err(other)?;
    Ok(key)
}

fn block_on<T>(
    limit: Duration,
    work: impl Future<Output = Result<T, Failure>>,
) -> Result<T, Failure> {
    let runtime = tokio::runtime::Builder::new_current_thread()
        .enable_all()
        .build()
        .map_err(other)?;
    runtime.block_on(async {
        timeout(limit, work)
            .await
            .unwrap_or_else(|_| Err(other("Android did not answer in time")))
    })
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::os::unix::fs::PermissionsExt;

    #[test]
    fn key_is_kept_and_private() {
        let file = std::env::temp_dir().join(format!("deskwizer-key-{}", std::process::id()));
        let _ = fs::remove_file(&file);
        let first = load_or_create(&file).unwrap().public_key_line().to_vec();
        assert_eq!(
            fs::metadata(&file).unwrap().permissions().mode() & 0o777,
            0o600
        );
        assert_eq!(load_or_create(&file).unwrap().public_key_line(), first);
        fs::remove_file(&file).unwrap();
    }

    #[test]
    fn never_paired_is_reported_without_connecting() {
        assert_eq!(
            run(Path::new("/nonexistent/key"), 1, "true"),
            Err(Failure::NotPaired)
        );
    }
}
