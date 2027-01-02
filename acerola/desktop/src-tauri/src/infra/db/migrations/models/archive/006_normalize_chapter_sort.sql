-- `chapter_sort` is the key history sync uses to match chapters between devices, and Android
-- stores it without padding ("01" -> "1", "2.0" -> "2"). Rows indexed before this rule kept it.
UPDATE chapter_archive
SET chapter_sort = substr(chapter_sort, 1, instr(chapter_sort, '.') - 1)
WHERE instr(chapter_sort, '.') > 1
  AND trim(substr(chapter_sort, instr(chapter_sort, '.') + 1), '0') = '';

UPDATE chapter_archive
SET chapter_sort = CASE
  WHEN ltrim(chapter_sort, '0') = '' OR ltrim(chapter_sort, '0') LIKE '.%'
    THEN '0' || ltrim(chapter_sort, '0')
  ELSE ltrim(chapter_sort, '0')
END
WHERE chapter_sort GLOB '0[0-9]*';
