//! Builds real comic archives inside temp folders, so tests need no binary fixtures.

use std::{fs::File, io::Write, path::Path};

use zip::{write::SimpleFileOptions, CompressionMethod, ZipWriter};

/// Writes a CBZ with the given entries, in the given order.
pub fn write_cbz(path: &Path, entries: &[(&str, &[u8])]) {
    let mut archive = ZipWriter::new(File::create(path).unwrap());
    let options = SimpleFileOptions::default().compression_method(CompressionMethod::Stored);

    for (name, bytes) in entries {
        archive.start_file(*name, options).unwrap();
        archive.write_all(bytes).unwrap();
    }

    archive.finish().unwrap();
}

/// Writes a CBR as a RAR 4 archive with uncompressed ("stored") entries, in the given order.
/// Entry names must be ASCII.
pub fn write_cbr(path: &Path, entries: &[(&str, &[u8])]) {
    const SIGNATURE: [u8; 7] = [0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x00];
    const END_BLOCK: [u8; 7] = [0xC4, 0x3D, 0x7B, 0x00, 0x40, 0x07, 0x00];

    let mut archive = SIGNATURE.to_vec();

    // Main header: type, flags, size, two reserved fields.
    let mut main = vec![0x73, 0x00, 0x00];
    main.extend_from_slice(&13u16.to_le_bytes());
    main.extend_from_slice(&[0; 6]);
    push_block(&mut archive, &main);

    for (name, bytes) in entries {
        let size = bytes.len() as u32;
        // File header: type, flags (0x8000 = data follows), header size.
        let mut header = vec![0x74, 0x00, 0x80];
        header.extend_from_slice(&(32 + name.len() as u16).to_le_bytes());
        header.extend_from_slice(&size.to_le_bytes()); // packed size
        header.extend_from_slice(&size.to_le_bytes()); // unpacked size
        header.push(2); // host OS: Windows
        header.extend_from_slice(&crc32(bytes).to_le_bytes());
        header.extend_from_slice(&0x5221_0000u32.to_le_bytes()); // DOS timestamp
        header.push(20); // version needed to extract
        header.push(0x30); // method: stored
        header.extend_from_slice(&(name.len() as u16).to_le_bytes());
        header.extend_from_slice(&0x20u32.to_le_bytes()); // attributes: regular file
        header.extend_from_slice(name.as_bytes());

        push_block(&mut archive, &header);
        archive.extend_from_slice(bytes);
    }

    archive.extend_from_slice(&END_BLOCK);
    std::fs::write(path, archive).unwrap();
}

/// Appends a RAR 4 block header preceded by its 16-bit checksum.
fn push_block(archive: &mut Vec<u8>, header: &[u8]) {
    archive.extend_from_slice(&(crc32(header) as u16).to_le_bytes());
    archive.extend_from_slice(header);
}

fn crc32(bytes: &[u8]) -> u32 {
    let mut crc = u32::MAX;
    for &byte in bytes {
        crc ^= u32::from(byte);
        for _ in 0..8 {
            crc = if crc & 1 == 1 { (crc >> 1) ^ 0xEDB8_8320 } else { crc >> 1 };
        }
    }
    !crc
}
