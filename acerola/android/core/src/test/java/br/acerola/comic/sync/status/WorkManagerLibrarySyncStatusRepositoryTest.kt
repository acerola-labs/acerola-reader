package br.acerola.comic.sync.status

import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import br.acerola.comic.worker.contract.WorkerContract
import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WorkManagerLibrarySyncStatusRepositoryTest {
    private val infos = MutableStateFlow<List<WorkInfo>>(emptyList())
    private val workManager =
        mockk<WorkManager> {
            every { getWorkInfosByTagFlow(WorkerContract.TAG_LIBRARY_SYNC) } returns infos
        }

    private fun info(
        state: WorkInfo.State,
        progress: Int? = null,
    ): WorkInfo {
        val info = mockk<WorkInfo>()
        every { info.state } returns state
        every { info.progress } returns
            if (progress == null) workDataOf() else workDataOf(WorkerContract.KEY_PROGRESS to progress)
        return info
    }

    @Test
    fun `indexing while any work is unfinished, progress only from the running one`() =
        runTest(UnconfinedTestDispatcher()) {
            val repository = WorkManagerLibrarySyncStatusRepository(workManager, backgroundScope)
            backgroundScope.launch { repository.isIndexing.collect {} }
            backgroundScope.launch { repository.progress.collect {} }

            infos.value = listOf(info(WorkInfo.State.ENQUEUED))
            assertThat(repository.isIndexing.value).isTrue()
            assertThat(repository.progress.value).isEqualTo(-1)

            infos.value = listOf(info(WorkInfo.State.SUCCEEDED), info(WorkInfo.State.RUNNING, 40))
            assertThat(repository.isIndexing.value).isTrue()
            assertThat(repository.progress.value).isEqualTo(40)

            infos.value = listOf(info(WorkInfo.State.SUCCEEDED))
            assertThat(repository.isIndexing.value).isFalse()
            assertThat(repository.progress.value).isEqualTo(-1)
        }
}
