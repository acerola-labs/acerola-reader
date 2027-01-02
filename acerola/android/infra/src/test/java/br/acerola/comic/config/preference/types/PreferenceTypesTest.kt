package br.acerola.comic.config.preference.types

import br.acerola.comic.config.preference.types.sort.ChapterSortType
import br.acerola.comic.config.preference.types.sort.ComicSortType
import br.acerola.comic.config.preference.types.sort.SortDirection
import org.junit.Assert.assertEquals
import org.junit.Test

class PreferenceTypesTest {
    @Test
    fun `fromKey reads back every saved key`() {
        ChapterPageSizeType.entries.forEach { assertEquals(it, ChapterPageSizeType.fromKey(it.key)) }
        HomeLayoutType.entries.forEach { assertEquals(it, HomeLayoutType.fromKey(it.key)) }
        ReadingMode.entries.forEach { assertEquals(it, ReadingMode.fromKey(it.key)) }
        VolumeViewType.entries.forEach { assertEquals(it, VolumeViewType.fromKey(it.key)) }
        ChapterSortType.entries.forEach { assertEquals(it, ChapterSortType.fromKey(it.key)) }
        ComicSortType.entries.forEach { assertEquals(it, ComicSortType.fromKey(it.key)) }
        SortDirection.entries.forEach { assertEquals(it, SortDirection.fromKey(it.key)) }
    }

    @Test
    fun `fromKey falls back to the default for missing or unknown keys`() {
        listOf(null, "unknown").forEach { key ->
            assertEquals(ChapterPageSizeType.SHORT, ChapterPageSizeType.fromKey(key))
            assertEquals(HomeLayoutType.LIST, HomeLayoutType.fromKey(key))
            assertEquals(ReadingMode.HORIZONTAL, ReadingMode.fromKey(key))
            assertEquals(VolumeViewType.VOLUME, VolumeViewType.fromKey(key))
            assertEquals(ChapterSortType.NUMBER, ChapterSortType.fromKey(key))
            assertEquals(ComicSortType.TITLE, ComicSortType.fromKey(key))
            assertEquals(SortDirection.ASCENDING, SortDirection.fromKey(key))
        }
    }
}
