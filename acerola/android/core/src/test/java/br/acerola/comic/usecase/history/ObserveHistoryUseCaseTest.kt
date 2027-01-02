package br.acerola.comic.usecase.history

import br.acerola.comic.adapter.contract.gateway.HistoryGateway
import br.acerola.comic.dto.history.ReadingHistoryDto
import br.acerola.comic.dto.history.ReadingHistoryWithChapterDto
import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.Flow
import org.junit.Test

class ObserveHistoryUseCaseTest {
    private val gateway = mockk<HistoryGateway>()
    private val useCase = ObserveHistoryUseCase(gateway)
    private val comicUseCase = ObserveComicHistoryUseCase(gateway)

    @Test
    fun `the history screen gets entries with chapter and home gets the plain ones`() {
        val withChapter = mockk<Flow<List<ReadingHistoryWithChapterDto>>>()
        val plain = mockk<Flow<List<ReadingHistoryDto>>>()
        every { gateway.getAllRecentHistoryWithChapter() } returns withChapter
        every { gateway.getAllRecentHistory() } returns plain

        assertThat(useCase()).isSameInstanceAs(withChapter)
        assertThat(useCase.invokeRecent()).isSameInstanceAs(plain)
    }

    @Test
    fun `a comic observes only its own history and read chapters`() {
        val history = mockk<Flow<ReadingHistoryDto?>>()
        val read = mockk<Flow<List<String>>>()
        every { gateway.getHistoryByMangaId(7L) } returns history
        every { gateway.getReadChaptersByMangaId(7L) } returns read

        assertThat(comicUseCase.observeByComic(7L)).isSameInstanceAs(history)
        assertThat(comicUseCase.observeReadChapters(7L)).isSameInstanceAs(read)
    }
}
