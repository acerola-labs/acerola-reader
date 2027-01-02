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
