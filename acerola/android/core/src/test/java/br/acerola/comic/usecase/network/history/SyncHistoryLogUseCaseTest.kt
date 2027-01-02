package br.acerola.comic.usecase.network.history

import br.acerola.comic.local.dao.sync.SyncHistoryLogDao
import br.acerola.comic.local.entity.sync.SyncHistoryLog
import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.Test

class SyncHistoryLogUseCaseTest {
    private val dao = mockk<SyncHistoryLogDao>(relaxed = true)
    private val useCase = SyncHistoryLogUseCase(dao)

    @Test
    fun `records the session outcome as given`() =
        runTest {
            val entry = slot<SyncHistoryLog>()
            coEvery { dao.insert(capture(entry)) } returns Unit

            useCase.record("peer-1", "files", "error", "boom")

            assertThat(entry.captured.peerId).isEqualTo("peer-1")
            assertThat(entry.captured.kind).isEqualTo("files")
            assertThat(entry.captured.status).isEqualTo("error")
            assertThat(entry.captured.message).isEqualTo("boom")
        }

    @Test
    fun `reads with the requested limit and clears everything`() =
        runTest {
            val stored = listOf(SyncHistoryLog(id = 1, peerId = "p", kind = "history", status = "complete"))
            coEvery { dao.findRecent(20) } returns stored

            assertThat(useCase.findRecent(20)).isEqualTo(stored)
            useCase.clearAll()

            coVerify { dao.deleteAll() }
        }
}
