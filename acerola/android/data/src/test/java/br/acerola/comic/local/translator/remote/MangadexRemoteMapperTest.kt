package br.acerola.comic.local.translator.remote

import android.content.Context
import br.acerola.comic.data.R
import br.acerola.comic.remote.mangadex.dto.comic.MangaAttributes
import br.acerola.comic.remote.mangadex.dto.comic.MangaMangadexDto
import br.acerola.comic.remote.mangadex.dto.comic.Tag
import br.acerola.comic.remote.mangadex.dto.comic.TagAttributes
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MangadexRemoteMapperTest {
    private val context = mockk<Context>()

    private fun manga(attributes: MangaAttributes) = MangaMangadexDto(id = "m1", type = "manga", attributes = attributes)

    @Test
    fun `toViewDto falls back to English when the preferred language is missing`() {
        val tag = Tag(id = "t1", type = "tag", attributes = TagAttributes(nameMap = mapOf("en" to "Action"), group = "genre", version = 1))
        val attributes =
            MangaAttributes(
                titleMap = mapOf("en" to "Title", "ja-ro" to "Taitoru"),
                descriptionMap = mapOf("en" to "About"),
                links = null,
                status = "ongoing",
                tags = listOf(tag),
            )

        val dto = manga(attributes).toViewDto(context, "pt-br")

        assertEquals("Title", dto.title)
        assertEquals("About", dto.description)
        assertEquals("Taitoru", dto.romanji)
        assertEquals(listOf("Action"), dto.genre.map { it.name })
    }

    @Test
    fun `toViewDto handles a manga without title, author or cover`() {
        every { context.getString(R.string.description_comic_untitled) } returns "Untitled"
        val attributes = MangaAttributes(titleMap = emptyMap(), links = null, status = "completed")

        val dto = manga(attributes).toViewDto(context)

        assertEquals("Untitled", dto.title)
        assertEquals("", dto.description)
        assertNull(dto.authors)
        assertNull(dto.cover)
        assertEquals("m1", dto.sources?.mangadex?.mangadexId)
    }
}
