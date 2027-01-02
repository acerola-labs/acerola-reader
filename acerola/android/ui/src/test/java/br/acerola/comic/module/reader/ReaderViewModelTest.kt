package br.acerola.comic.module.reader

import android.content.Context
import app.cash.turbine.test
import arrow.core.Either
import br.acerola.comic.MainDispatcherRule
import br.acerola.comic.adapter.contract.gateway.ChapterReadGateway
import br.acerola.comic.adapter.contract.gateway.ChapterSyncStatusGateway
import br.acerola.comic.adapter.contract.gateway.HistoryGateway
import br.acerola.comic.config.preference.ChapterSortPreference
import br.acerola.comic.config.preference.ReadingModePreference
import br.acerola.comic.config.preference.types.ReadingMode
import br.acerola.comic.config.preference.types.sort.ChapterSortPreferenceData
import br.acerola.comic.config.preference.types.sort.ChapterSortType
import br.acerola.comic.config.preference.types.sort.SortDirection
import br.acerola.comic.dto.archive.ChapterFileDto
import br.acerola.comic.dto.archive.ChapterPageDto
import br.acerola.comic.dto.history.ReadingHistoryDto
import br.acerola.comic.error.message.ChapterError
import br.acerola.comic.service.reader.ReaderProcessor
import br.acerola.comic.usecase.chapter.ObserveChaptersUseCase
import br.acerola.comic.usecase.history.TrackReadingProgressUseCase
import br.acerola.comic.usecase.reader.ReaderUseCase
import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.slot
import io.mockk.unmockkObject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test


@OptIn(ExperimentalCoroutinesApi::class)
class ReaderViewModelTest {
    @get:Rule
    val coroutineRule = MainDispatcherRule()

    private val processor = mockk<ReaderProcessor>(relaxed = true)
    private val historyGateway = mockk<HistoryGateway>(relaxed = true)
    private val readGateway = mockk<ChapterReadGateway<ChapterPageDto>>(relaxed = true)
    private val statusGateway = mockk<ChapterSyncStatusGateway>(relaxed = true)
    private val context = mockk<Context>(relaxed = true)

    private lateinit var readerUseCase: ReaderUseCase
    private lateinit var trackReadingProgressUseCase: TrackReadingProgressUseCase
    private lateinit var observeChaptersUseCase: ObserveChaptersUseCase<ChapterPageDto>

    private lateinit var viewModel: ReaderViewModel

    private val chapter1 = ChapterFileDto(1L, "Cap 1", "/path/1", "1")
    private val chapter2 = ChapterFileDto(2L, "Cap 2", "/path/2", "2")

    @Before
    fun setup() {
        mockkObject(ReadingModePreference)
        every { ReadingModePreference.readingModeFlow(any()) } returns flowOf(ReadingMode.HORIZONTAL)

        mockkObject(ChapterSortPreference)
        every { ChapterSortPreference.sortFlow(any()) } returns
            flowOf(ChapterSortPreferenceData(ChapterSortType.NUMBER, SortDirection.ASCENDING))

        readerUseCase = ReaderUseCase(processor)
        trackReadingProgressUseCase = TrackReadingProgressUseCase(historyGateway)
        observeChaptersUseCase = ObserveChaptersUseCase(readGateway = readGateway, syncStatusGateway = statusGateway)

        every { readGateway.observeChapters(any(), any(), any()) } returns
            MutableStateFlow(ChapterPageDto(listOf(chapter1, chapter2), emptyList(), 20, 0, 2))
        every { statusGateway.isIndexing } returns MutableStateFlow(false)

        viewModel =
            ReaderViewModel(
                readerUseCase = readerUseCase,
                context = context,
                trackReadingProgressUseCase = trackReadingProgressUseCase,
                observeChaptersUseCase = observeChaptersUseCase,
            )
    }

    @After
    fun tearDown() {
        unmockkObject(ReadingModePreference)
        unmockkObject(ChapterSortPreference)
    }

    @Test
    fun `should update state when opening a chapter`() =
        runTest {
            coEvery { processor.openChapter(any()) } returns Either.Right(Unit)
            coEvery { processor.pageCount() } returns 10

            viewModel.openChapter(1L, chapter1, 0)

            viewModel.uiState.test {
                val state = awaitItem()
                assertThat(state.currentChapter).isEqualTo(chapter1)
                assertThat(state.pageCount).isEqualTo(10)
                assertThat(state.isLoading).isFalse()
            }
        }

    @Test
    fun `should mark chapter as read upon reaching 70 percent of pages`() =
        runTest {
            coEvery { processor.pageCount() } returns 10
            coEvery { processor.openChapter(any()) } returns Either.Right(Unit)

            viewModel.openChapter(1L, chapter1, 0)

            // Simulates viewing 7 pages (70% of 10)
            for (i in 0..6) {
                viewModel.onPageVisible(1L, "1", 1L, i)
            }

            viewModel.uiState.test {
                assertThat(awaitItem().isChapterRead).isTrue()
            }

            coVerify { historyGateway.markChapterAsRead(1L, "1", 1L) }
        }

    @Test
    fun `should save progress in history when changing page`() =
        runTest {
            coEvery { processor.pageCount() } returns 10
            coEvery { processor.openChapter(any()) } returns Either.Right(Unit)

            viewModel.openChapter(1L, chapter1, 0)
            viewModel.onCurrentPageChanged(1L, "1", 1L, 5)

            coVerify { historyGateway.upsertHistory(any()) }
        }

    @Test
    fun `should identify adjacent chapters correctly`() =
        runTest {
            coEvery { processor.openChapter(any()) } returns Either.Right(Unit)

            viewModel.openChapter(1L, chapter1, 0)

            viewModel.uiState.test {
                val state = awaitItem()
                assertThat(state.nextChapterId).isEqualTo(2L)
                assertThat(state.previousChapterId).isNull()
            }
        }

    @Test
    fun `should respect ascending sort when navigating between chapters`() =
        runTest {
            coEvery { processor.openChapter(any()) } returns Either.Right(Unit)

            viewModel.openChapter(1L, chapter1, 0)

            viewModel.uiState.test {
                val state = awaitItem()
                assertThat(state.nextChapterId).isEqualTo(2L)
            }
        }

    @Test
    fun `should respect descending sort when navigating between chapters`() =
        runTest {
            unmockkObject(ChapterSortPreference)
            mockkObject(ChapterSortPreference)
            every { ChapterSortPreference.sortFlow(any()) } returns
                flowOf(ChapterSortPreferenceData(ChapterSortType.NUMBER, SortDirection.DESCENDING))

            every { readGateway.observeChapters(any(), any(), any()) } returns
                MutableStateFlow(ChapterPageDto(listOf(chapter2, chapter1), emptyList(), 20, 0, 2))

            val viewModelDesc =
                ReaderViewModel(
                    readerUseCase = readerUseCase,
                    context = context,
                    trackReadingProgressUseCase = trackReadingProgressUseCase,
                    observeChaptersUseCase = observeChaptersUseCase,
                )

            coEvery { processor.openChapter(any()) } returns Either.Right(Unit)

            viewModelDesc.openChapter(1L, chapter2, 0)

            viewModelDesc.uiState.test {
                val state = awaitItem()
                assertThat(state.nextChapterId).isEqualTo(1L)
            }
        }

    @Test
    fun `should sort decimal chapters correctly`() =
        runTest {
            val chapter001 = ChapterFileDto(1L, "Cap 0.01", "/path/1", "0.01")
            val chapter010 = ChapterFileDto(10L, "Cap 0.10", "/path/10", "0.10")
            val chapter016 = ChapterFileDto(16L, "Cap 0.16", "/path/16", "0.16")
            val chapter002 = ChapterFileDto(2L, "Cap 0.02", "/path/2", "0.02")

            every { ChapterSortPreference.sortFlow(any()) } returns
                flowOf(ChapterSortPreferenceData(ChapterSortType.NUMBER, SortDirection.ASCENDING))

            every { readGateway.observeChapters(any(), any(), any()) } returns
                MutableStateFlow(
                    ChapterPageDto(
                        listOf(chapter001, chapter002, chapter010, chapter016),
                        emptyList(),
                        20,
                        0,
                        4,
                    ),
                )

            val viewModelDecimal =
                ReaderViewModel(
                    readerUseCase = readerUseCase,
                    context = context,
                    trackReadingProgressUseCase = trackReadingProgressUseCase,
                    observeChaptersUseCase = observeChaptersUseCase,
                )

            coEvery { processor.openChapter(any()) } returns Either.Right(Unit)

            viewModelDecimal.openChapter(1L, chapter010, 0)

            viewModelDecimal.uiState.test {
                val state = awaitItem()
                assertThat(state.nextChapterId).isEqualTo(16L)
                assertThat(state.previousChapterId).isEqualTo(2L)
            }
        }

    private fun openWithTenPages() {
        coEvery { processor.openChapter(any()) } returns Either.Right(Unit)
        coEvery { processor.pageCount() } returns 10
        viewModel.openChapter(1L, chapter1, 0)
    }

    @Test
    fun `seeing fewer than 70 percent of the pages, even repeatedly, does not mark as read`() =
        runTest {
            openWithTenPages()

            for (i in 0..5) {
                viewModel.onPageVisible(1L, "1", 1L, i)
                viewModel.onPageVisible(1L, "1", 1L, i)
            }

            assertThat(viewModel.uiState.value.isChapterRead).isFalse()
            coVerify(exactly = 0) { historyGateway.markChapterAsRead(any(), any(), any()) }
        }

    @Test
    fun `reaching the last page saves a completed progress and marks as read once`() =
        runTest {
            val saved = slot<ReadingHistoryDto>()
            coEvery { historyGateway.upsertHistory(capture(saved)) } returns Unit
            openWithTenPages()

            viewModel.onCurrentPageChanged(1L, "1", 1L, 9)

            assertThat(saved.captured.lastPage).isEqualTo(9)
            assertThat(saved.captured.isCompleted).isTrue()
            assertThat(viewModel.uiState.value.isChapterRead).isTrue()
            coVerify(exactly = 1) { historyGateway.markChapterAsRead(1L, "1", 1L) }
        }

    @Test
    fun `a middle page is saved as not completed`() =
        runTest {
            val saved = slot<ReadingHistoryDto>()
            coEvery { historyGateway.upsertHistory(capture(saved)) } returns Unit
            openWithTenPages()

            viewModel.onCurrentPageChanged(1L, "1", 1L, 4)

            assertThat(saved.captured.lastPage).isEqualTo(4)
            assertThat(saved.captured.isCompleted).isFalse()
        }

    @Test
    fun `the slider never leaves the chapter`() =
        runTest {
            openWithTenPages()

            viewModel.onSliderChanged(99)
            assertThat(viewModel.uiState.value.currentPage).isEqualTo(9)

            viewModel.onSliderChanged(-3)
            assertThat(viewModel.uiState.value.currentPage).isEqualTo(0)
        }

    @Test
    fun `a chapter that fails to open reports the error and stops loading`() =
        runTest {
            coEvery { processor.openChapter(any()) } returns Either.Left(ChapterError.StoragePermissionDenied)

            viewModel.uiEvents.test {
                viewModel.openChapter(1L, chapter1, 0)

                assertThat(awaitItem()).isEqualTo(ChapterError.StoragePermissionDenied)
            }
            assertThat(viewModel.uiState.value.isLoading).isFalse()
        }

    @Test
    fun `next chapter opens the following one`() =
        runTest {
            openWithTenPages()

            viewModel.loadNextChapter(1L)

            assertThat(viewModel.uiState.value.currentChapter).isEqualTo(chapter2)
        }

    @Test
    fun `a chapter missing from the library reports an error`() =
        runTest {
            viewModel.uiEvents.test {
                viewModel.loadAndOpenChapter(comicId = 1L, chapterId = null, chapterSort = "99")

                assertThat(awaitItem()).isInstanceOf(ChapterError.UnexpectedError::class.java)
            }
            assertThat(viewModel.uiState.value.isLoading).isFalse()
        }
}
