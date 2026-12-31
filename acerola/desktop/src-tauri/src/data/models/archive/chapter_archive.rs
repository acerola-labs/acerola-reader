use serde::{Deserialize, Serialize};
use sqlx::{query::Query, sqlite::SqliteArguments, Sqlite};

use crate::data::repositories::{Bindable, Entity};

/// Contract with the generic [`crate::data::repositories::Repository`].
impl Entity for ChapterArchive {
    fn columns() -> &'static [&'static str] {
        &[
            "id",
            "chapter",
            "path",
            "chapter_sort",
            "is_special",
            "checksum",
            "comic_directory_fk",
            "volume_fk",
            "last_modified",
        ]
    }
    fn table_name() -> &'static str {
        "chapter_archive"
    }
    fn id(&self) -> i64 {
        self.id
    }
}

/// Ensures the code can deserialize the SQL row into the object
impl Bindable for ChapterArchive {
    fn bind_insert<'query>(
        &'query self, query: Query<'query, Sqlite, SqliteArguments>,
    ) -> Query<'query, Sqlite, SqliteArguments> {
        query
            .bind(self.id)
            .bind(&self.chapter)
            .bind(&self.path)
            .bind(&self.chapter_sort)
            .bind(self.is_special)
            .bind(&self.checksum)
            .bind(self.comic_directory_fk)
            .bind(self.volume_fk)
            .bind(self.last_modified)
    }

    fn bind_update<'query>(
        &'query self, query: Query<'query, Sqlite, SqliteArguments>,
    ) -> Query<'query, Sqlite, SqliteArguments> {
        query
            .bind(&self.chapter)
            .bind(&self.path)
            .bind(&self.chapter_sort)
            .bind(self.is_special)
            .bind(&self.checksum)
            .bind(self.comic_directory_fk)
            .bind(self.volume_fk)
            .bind(self.last_modified)
            .bind(self.id) // <- id for WHERE id = ?
    }
}

impl ChapterArchive {
    pub fn format_sort(chapter: u64, decimal: Option<String>) -> String {
        match decimal {
            Some(d) if d.chars().any(|digit| digit != '0') => format!("{chapter}.{d}"),
            _ => chapter.to_string(),
        }
    }

    pub fn fallback_sort(file_name: &str, index: usize) -> String {
        file_name
            .find(|character: char| character.is_ascii_digit())
            .map(|start_index| {
                file_name[start_index..]
                    .chars()
                    .scan(false, |has_decimal_separator, current_char| match current_char {
                        digit if digit.is_ascii_digit() => Some(digit),
                        separator
                            if (separator == '.' || separator == ',')
                                && !*has_decimal_separator =>
                        {
                            *has_decimal_separator = true;
                            Some('.')
                        },
                        _ => None,
                    })
                    .collect::<String>()
                    .trim_end_matches('.')
                    .to_string()
            })
            .filter(|numeric_sequence| !numeric_sequence.is_empty())
            .map(|numeric_sequence| Self::normalize_sort(&numeric_sequence))
            .unwrap_or_else(|| (index + 1).to_string())
    }

    /// Removes the padding of a numeric `chapter_sort` ("01" -> "1", "2.0" -> "2"), exactly like
    /// Android's `SortNormalizer.formatSort`: it is the key history sync uses to match chapters
    /// between devices. Anything that is not a plain number is returned as is.
    pub fn normalize_sort(sort: &str) -> String {
        let (integer, decimal) = sort.split_once('.').unwrap_or((sort, ""));
        let is_number = !integer.is_empty()
            && integer.chars().chain(decimal.chars()).all(|digit| digit.is_ascii_digit());
        if !is_number {
            return sort.to_string();
        }

        let integer = match integer.trim_start_matches('0') {
            "" => "0",
            trimmed => trimmed,
        };
        if decimal.chars().all(|digit| digit == '0') {
            integer.to_string()
        } else {
            format!("{integer}.{decimal}")
        }
    }
}

// NOTE: Migration in src-tauri\migrations\archive
#[derive(Debug, Serialize, Deserialize, Clone, sqlx::FromRow)]
pub struct ChapterArchive {
    pub id: i64,
    pub chapter: String,
    pub path: String,
    pub chapter_sort: String,
    pub is_special: bool,
    pub checksum: Option<String>,
    pub comic_directory_fk: i64,
    pub volume_fk: Option<i64>,
    pub last_modified: i64,
}

pub use crate::infra::pattern::volume_special::is_special_name;

#[cfg(test)]
mod tests {
    use super::ChapterArchive;

    // NOTE: Format sort

    #[test]
    fn test_formatting_detected_template() {
        assert_eq!(ChapterArchive::format_sort(10, Some("1".to_string())), "10.1");
    }

    #[test]
    fn test_formatting_without_decimal() {
        assert_eq!(ChapterArchive::format_sort(10, None), "10");
    }

    #[test]
    fn test_formatting_with_decimal_only() {
        assert_eq!(ChapterArchive::format_sort(0, Some("10".to_string())), "0.10");
    }

    #[test]
    fn test_formatting_preserves_leading_zero_in_decimal() {
        assert_eq!(ChapterArchive::format_sort(0, Some("01".to_string())), "0.01");
    }

    #[test]
    fn test_formatting_drops_zero_only_decimal() {
        assert_eq!(ChapterArchive::format_sort(2, Some("0".to_string())), "2");
    }

    // NOTE: Same cases as Android's `SortNormalizerTest`: both apps must reach the same key.

    #[test]
    fn test_fallback_drops_padding_like_android() {
        for (name, expected) in [
            ("Cap 01", "1"),
            ("001", "1"),
            ("Witchcraft_002", "2"),
            ("Out of This World Adventures 01_von", "1"),
            ("1.10", "1.10"),
            ("Ch. 0.01", "0.01"),
            ("Ch. 0.10", "0.10"),
            ("Cap 2.0", "2"),
        ] {
            assert_eq!(ChapterArchive::fallback_sort(name, 0), expected, "input: {name}");
        }
    }

    #[test]
    fn test_normalize_sort_keeps_what_is_not_a_number() {
        assert_eq!(ChapterArchive::normalize_sort("Ch. 05"), "Ch. 05");
        assert_eq!(ChapterArchive::normalize_sort("000"), "0");
    }

    // NOTE: Fallback sort
    #[test]
    fn test_fallback_without_detected_template() {
        assert_eq!(ChapterArchive::fallback_sort("10,5", 0), "10.5");
    }

    #[test]
    fn test_fallback_file_with_letters() {
        assert_eq!(ChapterArchive::fallback_sort("abc", 0), "1");
    }

    #[test]
    fn test_fallback_file_without_decimal() {
        assert_eq!(ChapterArchive::fallback_sort("10", 0), "10");
    }

    #[test]
    fn test_fallback_file_with_decimal_only() {
        assert_eq!(ChapterArchive::fallback_sort("0,10", 0), "0.10");
    }
}
