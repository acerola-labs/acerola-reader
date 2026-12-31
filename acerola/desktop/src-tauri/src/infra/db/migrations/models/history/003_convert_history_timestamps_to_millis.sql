-- History timestamps are milliseconds, like Android's: they are compared between devices to decide
-- which progress is newer. The desktop used to write seconds, which always lost (and sorted last).
UPDATE reading_history SET updated_at = updated_at * 1000 WHERE updated_at < 100000000000;

UPDATE chapter_read SET created_at = created_at * 1000 WHERE created_at < 100000000000;
