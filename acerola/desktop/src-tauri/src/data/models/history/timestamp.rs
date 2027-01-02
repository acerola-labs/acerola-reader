use std::time::{SystemTime, UNIX_EPOCH};

/// Below this a history timestamp is in seconds: in milliseconds it would be March 1973.
const FIRST_MILLIS: i64 = 100_000_000_000;

/// Current time in milliseconds, the unit of every history timestamp (same as Android's
/// `System.currentTimeMillis()`): both apps compare them to decide which progress is newer.
pub fn now_millis() -> i64 {
    SystemTime::now().duration_since(UNIX_EPOCH).unwrap_or_default().as_millis() as i64
}

/// Converts a timestamp from a desktop version that still sends seconds; milliseconds are kept.
pub fn to_millis(timestamp: i64) -> i64 {
    if timestamp < FIRST_MILLIS {
        timestamp.saturating_mul(1000)
    } else {
        timestamp
    }
}

#[cfg(test)]
mod tests {
    use super::{now_millis, to_millis};

    #[test]
    fn seconds_become_millis_and_millis_are_kept() {
        assert_eq!(to_millis(1_798_675_283), 1_798_675_283_000);
        assert_eq!(to_millis(1_798_675_260_492), 1_798_675_260_492);
        let now = now_millis();
        assert_eq!(to_millis(now), now);
    }
}
