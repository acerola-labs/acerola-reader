package br.acerola.comic.service.template

import br.acerola.comic.local.entity.archive.ArchiveTemplate
import br.acerola.comic.util.sort.SortType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TemplateMatcherTest {
    private val matcher = TemplateMatcher()
    private val short = ArchiveTemplate(id = 1L, label = "short", pattern = "Ch. {chapter}{extension}", type = SortType.CHAPTER)
    private val long = ArchiveTemplate(id = 2L, label = "long", pattern = "Chapter {chapter}{extension}", type = SortType.CHAPTER)

    @Test
    fun `detect returns the template that matches the whole file name`() {
        assertEquals(long, matcher.detect("Chapter 12.cbz", listOf(short, long)))
        assertEquals(short, matcher.detect("ch. 3.CBR", listOf(short, long)))
    }

    @Test
    fun `detect respects the order of the templates`() {
        val catchAll = ArchiveTemplate(id = 3L, label = "any", pattern = "*{extension}", type = SortType.CHAPTER)

        assertEquals(catchAll, matcher.detect("Ch. 1.cbz", listOf(catchAll, short)))
    }

    @Test
    fun `detect returns null when nothing matches`() {
        assertNull(matcher.detect("cover.jpg", listOf(short, long)))
    }

    @Test
    fun `detect picks up a template added after a previous call`() {
        assertNull(matcher.detect("Chapter 1.cbz", listOf(short)))

        assertEquals(long, matcher.detect("Chapter 1.cbz", listOf(short, long)))
    }

    @Test
    fun `detect follows a pattern edited after a previous call`() {
        assertEquals(short, matcher.detect("Ch. 1.cbz", listOf(short)))
        val edited = short.copy(pattern = "Episode {chapter}{extension}")

        assertEquals(edited, matcher.detect("Episode 1.cbz", listOf(edited)))
        assertNull(matcher.detect("Ch. 1.cbz", listOf(edited)))
    }
}
