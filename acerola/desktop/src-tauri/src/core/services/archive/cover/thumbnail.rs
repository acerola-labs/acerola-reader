use std::io::Cursor;

use image::{codecs::jpeg::JpegEncoder, GenericImageView};

const MAX_WIDTH: u32 = 480;
const MAX_HEIGHT: u32 = 720;
const JPEG_QUALITY: u8 = 80;

/// Shrinks a cover to what a library grid shows: the original can have several MB, and a whole
/// library of them takes minutes over a relay. Keeps the original when it is already small, when
/// it cannot be decoded or when the result would not be smaller.
///
/// Blocking (decodes the whole image): never call it directly from an async context.
pub fn cover_thumbnail(original: Vec<u8>) -> Vec<u8> {
    let Ok(cover) = image::load_from_memory(&original) else {
        return original;
    };
    let (width, height) = cover.dimensions();
    if width <= MAX_WIDTH && height <= MAX_HEIGHT {
        return original;
    }

    let mut thumbnail = Vec::new();
    let encoded = cover.thumbnail(MAX_WIDTH, MAX_HEIGHT).to_rgb8().write_with_encoder(
        JpegEncoder::new_with_quality(Cursor::new(&mut thumbnail), JPEG_QUALITY),
    );

    match encoded {
        Ok(()) if thumbnail.len() < original.len() => thumbnail,
        _ => original,
    }
}

#[cfg(test)]
mod tests {
    use image::{ImageFormat, Rgb, RgbImage};

    use super::*;

    fn png(width: u32, height: u32) -> Vec<u8> {
        let image = RgbImage::from_fn(width, height, |x, y| {
            Rgb([(x * 7 % 256) as u8, (y * 13 % 256) as u8, ((x * y) % 256) as u8])
        });
        let mut bytes = Vec::new();
        image.write_to(&mut Cursor::new(&mut bytes), ImageFormat::Png).unwrap();
        bytes
    }

    #[test]
    fn a_large_cover_is_shrunk_and_keeps_its_proportion() {
        let original = png(1200, 1800);
        let thumbnail = cover_thumbnail(original.clone());

        assert!(thumbnail.len() < original.len());
        assert_eq!(image::load_from_memory(&thumbnail).unwrap().dimensions(), (480, 720));
    }

    #[test]
    fn a_small_or_unreadable_cover_is_kept() {
        let small = png(200, 300);
        assert_eq!(cover_thumbnail(small.clone()), small);

        let broken = b"not an image".to_vec();
        assert_eq!(cover_thumbnail(broken.clone()), broken);
    }
}
