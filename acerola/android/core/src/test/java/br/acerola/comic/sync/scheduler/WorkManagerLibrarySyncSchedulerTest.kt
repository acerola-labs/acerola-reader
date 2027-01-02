package br.acerola.comic.sync.scheduler

import android.net.Uri
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkManager
import br.acerola.comic.worker.contract.WorkerContract
import br.acerola.comic.worker.sync.LibrarySyncWorker
import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WorkManagerLibrarySyncSchedulerTest {
    private val workManager = mockk<WorkManager>()
    private val scheduler = WorkManagerLibrarySyncScheduler(workManager)
    private val requests = mutableListOf<OneTimeWorkRequest>()

    @Before
    fun setup() {
        val request = slot<OneTimeWorkRequest>()
        every { workManager.enqueueUniqueWork(any<String>(), any(), capture(request)) } answers {
            requests.add(request.captured)
            mockk()
        }
    }

    private fun types() = requests.map { it.workSpec.input.getString(LibrarySyncWorker.KEY_SYNC_TYPE) }

    @Test
    fun `each library scan asks the worker for its own type`() {
        scheduler.enqueueIncremental(null)
        scheduler.enqueueRefresh(null)
        scheduler.enqueueRebuild(null)

        assertThat(types())
            .containsExactly(
                LibrarySyncWorker.SYNC_TYPE_INCREMENTAL,
                LibrarySyncWorker.SYNC_TYPE_REFRESH,
                LibrarySyncWorker.SYNC_TYPE_REBUILD,
            ).inOrder()
        verify(exactly = 3) {
            workManager.enqueueUniqueWork(WorkerContract.TAG_LIBRARY_SYNC, ExistingWorkPolicy.REPLACE, any<OneTimeWorkRequest>())
        }
    }

    @Test
    fun `a single comic scan does not replace the library one`() {
        scheduler.enqueueSpecific(42L, Uri.parse("content://tree/root"))

        val request = requests.single()
        assertThat(types()).containsExactly(LibrarySyncWorker.SYNC_TYPE_SPECIFIC)
        assertThat(request.workSpec.input.getLong(LibrarySyncWorker.KEY_MANGA_ID, -1L)).isEqualTo(42L)
        assertThat(request.workSpec.input.getString(LibrarySyncWorker.KEY_BASE_URI)).isEqualTo("content://tree/root")
        assertThat(request.tags).contains(WorkerContract.TAG_LIBRARY_SYNC)
        verify {
            workManager.enqueueUniqueWork("${WorkerContract.TAG_LIBRARY_SYNC}_42", ExistingWorkPolicy.REPLACE, any<OneTimeWorkRequest>())
        }
    }
}
