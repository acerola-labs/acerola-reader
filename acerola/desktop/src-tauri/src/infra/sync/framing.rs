use std::time::Duration;

use futures::SinkExt;
use serde::{de::DeserializeOwned, Serialize};
use tokio::io::{AsyncRead, AsyncWrite};
use tokio_stream::StreamExt;
use tokio_util::{
    bytes::Bytes,
    codec::{FramedRead, FramedWrite, LengthDelimitedCodec},
};

use crate::infra::error::RpcError;

/// Maximum size of a frame (JSON messages), in bytes.
pub const MAX_FRAME_LEN: usize = 1024 * 1024;
const FRAME_TIMEOUT: Duration = Duration::from_secs(30);

pub type FramedReader = FramedRead<Box<dyn AsyncRead + Send + Unpin>, LengthDelimitedCodec>;
pub type FramedWriter = FramedWrite<Box<dyn AsyncWrite + Send + Unpin>, LengthDelimitedCodec>;

fn codec() -> LengthDelimitedCodec {
    LengthDelimitedCodec::builder().max_frame_length(MAX_FRAME_LEN).new_codec()
}

pub fn framed_reader(recv: Box<dyn AsyncRead + Send + Unpin>) -> FramedReader {
    FramedRead::new(recv, codec())
}

pub fn framed_writer(send: Box<dyn AsyncWrite + Send + Unpin>) -> FramedWriter {
    FramedWrite::new(send, codec())
}

pub async fn write_json<T: Serialize>(
    writer: &mut FramedWriter, value: &T,
) -> Result<(), RpcError> {
    let bytes = serde_json::to_vec(value)?;
    writer.send(Bytes::from(bytes)).await?;
    Ok(())
}

pub async fn read_json<T: DeserializeOwned>(reader: &mut FramedReader) -> Result<T, RpcError> {
    let bytes = tokio::time::timeout(FRAME_TIMEOUT, reader.next())
        .await
        .map_err(|_| RpcError::Stream("timeout waiting for frame".into()))?
        .ok_or_else(|| RpcError::Stream("stream closed".into()))??;

    Ok(serde_json::from_slice(&bytes)?)
}

#[cfg(test)]
mod tests {
    use tokio::io::AsyncWriteExt;

    use super::*;

    #[tokio::test]
    async fn json_round_trips_through_the_frame_codec() {
        let (send, recv) = tokio::io::duplex(1024);
        let mut writer = framed_writer(Box::new(send));
        let mut reader = framed_reader(Box::new(recv));

        write_json(&mut writer, &vec!["first".to_string()]).await.unwrap();
        write_json(&mut writer, &vec!["second".to_string()]).await.unwrap();

        // Two frames written back to back must not be merged.
        assert_eq!(read_json::<Vec<String>>(&mut reader).await.unwrap(), vec!["first"]);
        assert_eq!(read_json::<Vec<String>>(&mut reader).await.unwrap(), vec!["second"]);
    }

    #[tokio::test]
    async fn write_refuses_a_message_above_the_frame_limit() {
        let (send, _recv) = tokio::io::duplex(1024);
        let mut writer = framed_writer(Box::new(send));

        let result = write_json(&mut writer, &"x".repeat(MAX_FRAME_LEN)).await;

        assert!(matches!(result, Err(RpcError::Stream(_))), "{result:?}");
    }

    #[tokio::test]
    async fn read_refuses_an_announced_length_above_the_frame_limit() {
        let (mut peer, recv) = tokio::io::duplex(1024);
        peer.write_u32(MAX_FRAME_LEN as u32 + 1).await.unwrap();
        let mut reader = framed_reader(Box::new(recv));

        // The peer stays open and sends no body: the length prefix alone must be rejected.
        let result = read_json::<serde_json::Value>(&mut reader).await;

        assert!(
            matches!(&result, Err(RpcError::Stream(message)) if !message.contains("timeout")),
            "{result:?}"
        );
    }

    #[tokio::test]
    async fn read_reports_a_closed_stream() {
        let (peer, recv) = tokio::io::duplex(1024);
        drop(peer);
        let mut reader = framed_reader(Box::new(recv));

        let result = read_json::<serde_json::Value>(&mut reader).await;

        assert!(
            matches!(&result, Err(RpcError::Stream(message)) if message == "stream closed"),
            "{result:?}"
        );
    }

    #[tokio::test]
    async fn read_fails_on_a_truncated_frame() {
        let (mut peer, recv) = tokio::io::duplex(1024);
        peer.write_u32(10).await.unwrap();
        peer.write_all(b"{\"a").await.unwrap();
        drop(peer);
        let mut reader = framed_reader(Box::new(recv));

        let result = read_json::<serde_json::Value>(&mut reader).await;

        assert!(matches!(result, Err(RpcError::Stream(_))), "{result:?}");
    }

    #[tokio::test]
    async fn read_reports_invalid_json_as_a_deserialize_error() {
        let (mut peer, recv) = tokio::io::duplex(1024);
        peer.write_u32(8).await.unwrap();
        peer.write_all(b"not json").await.unwrap();
        let mut reader = framed_reader(Box::new(recv));

        let result = read_json::<serde_json::Value>(&mut reader).await;

        assert!(matches!(result, Err(RpcError::Deserialize(_))), "{result:?}");
    }
}
