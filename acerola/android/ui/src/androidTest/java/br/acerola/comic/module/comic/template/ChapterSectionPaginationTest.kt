package br.acerola.comic.module.comic.template

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import br.acerola.comic.config.preference.types.VolumeViewType
import br.acerola.comic.dto.ChapterDto
import br.acerola.comic.dto.archive.ChapterFileDto
import br.acerola.comic.dto.archive.VolumeArchiveDto
import br.acerola.comic.dto.archive.VolumeChapterGroupDto
import br.acerola.comic.fixtures.ComicFixtures
import br.acerola.comic.module.comic.Comic
import br.acerola.comic.setAcerolaContent
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ChapterSectionPaginationTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun should_load_volume_pages_one_by_one_when_expanding() {
        val calls = mutableListOf<Int>()
        val volume1 = VolumeArchiveDto(id = 10L, name = "Vol. 1", volumeSort = "1", isSpecial = false)

        val chapters =
            ChapterDto(
                archive =
                    ComicFixtures.createChapterArchivePageDto().copy(
                        volumes = listOf(volume1),
                        volumeSections =
                            listOf(
                                VolumeChapterGroupDto(
                                    volume = volume1,
                                    items =
                                        (1..50).map { i ->
                                            ChapterFileDto(id = i.toLong(), name = "Cap. $i", path = "", chapterSort = "$i", volumeId = 10L)
                                        },
                                    totalChapters = 100,
                                    loadedCount = 50,
                                    hasMore = true,
                                    currentPage = 0,
                                    totalPages = 4,
                                ),
                            ),
                    ),
                showVolumeHeaders = true,
            )

        composeTestRule.setAcerolaContent {
            // Small height to simulate that the end is NOT visible
            LazyColumn(modifier = Modifier.height(200.dp)) {
                Comic.Template.chapterSection(
                    scope = this,
                    chapters = chapters,
                    currentPage = 0,
                    totalPages = 1,
                    onChapterClick = { _ -> },
                    onToggleRead = {},
                    onPageChange = {},
                    volumeViewMode = VolumeViewType.VOLUME,
                    activeVolumeId = 10L, // Expanded
                    onLoadVolumeChaptersPage = { _, page -> calls.add(page) },
                )
            }
        }

        composeTestRule.waitForIdle()

        assertTrue("Should not load next page if volume footer is not visible. Calls: ${calls.size}", calls.isEmpty())
    }

    @Test
    fun should_detect_cascading_search_in_volume_mode() {
        val calls = mutableListOf<Int>()
        val volume1 = VolumeArchiveDto(id = 10L, name = "Vol. 1", volumeSort = "1", isSpecial = false)

        // Simulates a small list that fits on the screen
        val chapters =
            ChapterDto(
                archive =
                    ComicFixtures.createChapterArchivePageDto().copy(
                        volumes = listOf(volume1),
                        volumeSections =
                            listOf(
                                VolumeChapterGroupDto(
                                    volume = volume1,
                                    items =
                                        (1..2).map { i ->
                                            ChapterFileDto(id = i.toLong(), name = "Cap. $i", path = "", chapterSort = "$i", volumeId = 10L)
                                        },
                                    totalChapters = 100,
                                    loadedCount = 2,
                                    hasMore = true,
                                    currentPage = 0,
                                    totalPages = 10,
                                ),
                            ),
                    ),
                showVolumeHeaders = true,
            )

        composeTestRule.setAcerolaContent {
            // Large height to make sure the trigger is visible
            LazyColumn(modifier = Modifier.height(1000.dp)) {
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
                    onLoadVolumeChaptersPage = { _, page -> calls.add(page) },
                )
            }
        }

        composeTestRule.waitForIdle()
    }
}
