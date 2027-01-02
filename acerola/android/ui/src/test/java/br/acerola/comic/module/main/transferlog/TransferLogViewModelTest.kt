package br.acerola.comic.module.main.transferlog

import br.acerola.comic.MainDispatcherRule
import br.acerola.comic.local.entity.sync.SyncHistoryLog
import br.acerola.comic.module.main.sync.state.LogState
import br.acerola.comic.usecase.network.history.SyncHistoryLogUseCase
import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TransferLogViewModelTest {
    @get:Rule
    val coroutineRule = MainDispatcherRule()

    private val useCase = mockk<SyncHistoryLogUseCase>(relaxed = true)

    @Before
    fun setup() {
        coEvery { useCase.findRecent(50) } returns
            listOf(
                SyncHistoryLog(id = 2, peerId = "p", kind = "files", status = "error", message = "boom", createdAt = 20L),
                SyncHistoryLog(id = 1, peerId = "p", kind = "history", status = "complete", createdAt = 10L),
            )
    }

    @Test
    fun `lists the saved sessions, newest first, with success or error`() =
        runTest {
            val viewModel = TransferLogViewModel(useCase)

            val entries = viewModel.uiState.first { it.loaded }.entries

            assertThat(entries.map { it.id }).containsExactly(2L, 1L).inOrder()
            assertThat(entries.map { it.state }).containsExactly(LogState.ERROR, LogState.SUCCESS).inOrder()
            assertThat(entries.first().message).isEqualTo("boom")
            assertThat(entries.first().timestamp).isEqualTo(20L)
        }

    @Test
    fun `clear erases the stored history and empties the list`() =
        runTest {
            val viewModel = TransferLogViewModel(useCase)
            viewModel.uiState.first { it.loaded }

            viewModel.clear()

            assertThat(viewModel.uiState.first { it.entries.isEmpty() }.loaded).isTrue()
            coVerify(exactly = 1) { useCase.clearAll() }
        }
}
