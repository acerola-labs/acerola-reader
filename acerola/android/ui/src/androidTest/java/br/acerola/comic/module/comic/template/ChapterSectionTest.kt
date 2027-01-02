package br.acerola.comic.module.comic.template

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import br.acerola.comic.config.preference.types.VolumeViewType
import br.acerola.comic.dto.ChapterDto
import br.acerola.comic.dto.archive.ChapterFileDto
import br.acerola.comic.dto.archive.VolumeArchiveDto
import br.acerola.comic.dto.archive.VolumeChapterGroupDto
import br.acerola.comic.fixtures.ComicFixtures
import br.acerola.comic.module.comic.Comic
import br.acerola.comic.setAcerolaContent
import org.junit.Rule
import org.junit.Test

class ChapterSectionTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `should_display_chapter_list`() {
        val chapters =
            ChapterDto(
                archive =
                    ComicFixtures.createChapterArchivePageDto(
                        items = ComicFixtures.createChapterList(2),
                    ),
            )

        composeTestRule.setAcerolaContent {
            LazyColumn {
                Comic.Template.chapterSection(
                    scope = this,
                    chapters = chapters,
                    currentPage = 0,
                    totalPages = 1,
                    onChapterClick = { _ -> },
                    onToggleRead = {},
                    onPageChange = {},
                )
            }
        }

        composeTestRule.onAllNodesWithText("Cap", substring = true).assertCountEquals(2)
    }

    @Test
    fun `should_display_collapsible_cards_by_volume`() {
        val volume1 = VolumeArchiveDto(id = 10L, name = "Vol. 1", volumeSort = "1", isSpecial = false)
        val volume2 = VolumeArchiveDto(id = 20L, name = "Vol. 2", volumeSort = "2", isSpecial = true)
        val chapters =
            ChapterDto(
                archive =
                    ComicFixtures
                        .createChapterArchivePageDto()
                        .copy(
                            volumes = listOf(volume1, volume2),
                            volumeSections =
                                listOf(
                                    VolumeChapterGroupDto(
                                        volume = volume1,
                                        items = listOf(ChapterFileDto(id = 1L, name = "Cap. 1", path = "", chapterSort = "1", volumeId = 10L)),
                                        totalChapters = 2,
                                        loadedCount = 1,
                                        hasMore = true,
                                    ),
                                    VolumeChapterGroupDto(
                                        volume = volume2,
                                        items = listOf(ChapterFileDto(id = 3L, name = "Cap. 3", path = "", chapterSort = "3", volumeId = 20L)),
                                        totalChapters = 1,
                                        loadedCount = 1,
                                        hasMore = false,
                                    ),
                                ),
                        ),
                showVolumeHeaders = true,
            )

        composeTestRule.setAcerolaContent {
            LazyColumn {
                Comic.Template.chapterSection(
                    scope = this,
                    chapters = chapters,
                    currentPage = 0,
                    totalPages = 1,
                    onChapterClick = { _ -> },
                    onToggleRead = {},
                    onPageChange = {},
                    volumeViewMode = VolumeViewType.VOLUME,
                    activeVolumeId = 10L,
                )
            }
        }

        composeTestRule.onNodeWithText("Vol. 1").assertIsDisplayed()
        composeTestRule.onNodeWithText("Vol. 2").assertIsDisplayed()
        composeTestRule.onNodeWithText("1 de 2", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("1 de 1", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Especial").assertIsDisplayed()
    }

    @Test
    fun `should_not_display_header_when_showVolumeHeaders_is_false`() {
        val volume1 = VolumeArchiveDto(id = 10L, name = "Vol. 1", volumeSort = "1", isSpecial = false)
        val chapters =
            ChapterDto(
                archive =
                    ComicFixtures
                        .createChapterArchivePageDto(
                            items =
                                listOf(
                                    ChapterFileDto(id = 1L, name = "Cap. 1", path = "", chapterSort = "1", volumeId = 10L),
                                    ChapterFileDto(id = 2L, name = "Cap. 2", path = "", chapterSort = "2", volumeId = 10L),
                                ),
                        ).copy(volumes = listOf(volume1)),
                showVolumeHeaders = false,
            )

        composeTestRule.setAcerolaContent {
            LazyColumn {
                Comic.Template.chapterSection(
                    scope = this,
                    chapters = chapters,
                    currentPage = 0,
                    totalPages = 1,
                    onChapterClick = { _ -> },
                    onToggleRead = {},
                    onPageChange = {},
                    volumeViewMode = VolumeViewType.CHAPTER,
                )
            }
        }

        composeTestRule.onNodeWithText("Vol. 1").assertDoesNotExist()
    }
}
