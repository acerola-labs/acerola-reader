package br.acerola.comic.common.viewmodel.library.metadata

import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import app.cash.turbine.test
import br.acerola.comic.MainDispatcherRule
import br.acerola.comic.adapter.contract.gateway.ComicGateway
import br.acerola.comic.dto.metadata.comic.ComicMetadataDto
import br.acerola.comic.error.UserMessage
import br.acerola.comic.usecase.comic.ObserveLibraryUseCase
import br.acerola.comic.usecase.metadata.ClearMetadataUseCase
import br.acerola.comic.usecase.metadata.ManageCategoriesUseCase
import br.acerola.comic.worker.contract.WorkerContract
import br.acerola.comic.worker.sync.MetadataSyncWorker
import com.google.common.truth.Truth.assertThat
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test


@OptIn(ExperimentalCoroutinesApi::class)
class ComicMetadataViewModelTest {
    @get:Rule
    val coroutineRule = MainDispatcherRule()

    private val comicRepo = mockk<ComicGateway<ComicMetadataDto>>(relaxed = true)
    private val workManager = mockk<WorkManager>(relaxed = true)
    private val manageCategoriesUseCase = mockk<ManageCategoriesUseCase>(relaxed = true)
    private val clearMetadataUseCase = mockk<ClearMetadataUseCase>(relaxed = true)

    private lateinit var observeLibraryUseCase: ObserveLibraryUseCase<ComicMetadataDto>
    private lateinit var viewModel: ComicMetadataViewModel

    @Before
    fun setup() {
        every { comicRepo.observeLibrary() } returns MutableStateFlow(emptyList())
        every { comicRepo.isIndexing } returns MutableStateFlow(false)
        every { comicRepo.progress } returns MutableStateFlow(-1)

        observeLibraryUseCase = ObserveLibraryUseCase(comicRepository = comicRepo)
        viewModel =
            ComicMetadataViewModel(
                workManager,
                manageCategoriesUseCase,
                clearMetadataUseCase,
                observeLibraryUseCase,
            )
    }

    @Test
    fun `should call use case to create category`() =
        runTest {
            viewModel.createCategory("Nova", 0xFF0000)
            coVerify { manageCategoriesUseCase.createCategory("Nova", 0xFF0000) }
        }

    @Test
    fun `should enqueue mangadex synchronization`() {
        viewModel.syncFromMangadex(1L)
        verify { workManager.enqueueUniqueWork(any(), ExistingWorkPolicy.REPLACE, any<OneTimeWorkRequest>()) }
    }

    @Test
    fun `should enqueue anilist synchronization`() {
        viewModel.syncFromAnilist(1L)
        verify { workManager.enqueueUniqueWork(any(), ExistingWorkPolicy.REPLACE, any<OneTimeWorkRequest>()) }
    }

    private fun createViewModel() =
        ComicMetadataViewModel(
            workManager,
            manageCategoriesUseCase,
            clearMetadataUseCase,
            observeLibraryUseCase,
        )

    @Test
    fun `clearing metadata affects only the chosen comic`() =
        runTest {
            viewModel.clearMetadata(5L)

            coVerify(exactly = 1) { clearMetadataUseCase(5L) }
        }

    @Test
    fun `library and single comic syncs do not replace each other`() {
        viewModel.syncLibrary()
        viewModel.syncFromAnilist(5L)

        verify { workManager.enqueueUniqueWork("metadata_sync_library_mangadex", ExistingWorkPolicy.REPLACE, any<OneTimeWorkRequest>()) }
        verify { workManager.enqueueUniqueWork("metadata_sync_anilist_5", ExistingWorkPolicy.REPLACE, any<OneTimeWorkRequest>()) }
    }

    @Test
    fun `a failed worker reports its error and stops indexing`() =
        runTest {
            val failed = mockk<WorkInfo>()
            every { failed.state } returns WorkInfo.State.FAILED
            every { failed.outputData } returns workDataOf(WorkerContract.KEY_ERROR to "offline")
            every { workManager.getWorkInfoByIdFlow(any()) } returns flowOf(failed)

            viewModel.uiEvents.test {
                viewModel.syncFromMangadex(1L)

                assertThat(awaitItem()).isEqualTo(UserMessage.Raw("offline"))
            }
            assertThat(viewModel.isIndexing.value).isFalse()
        }

    @Test
    fun `the running worker tags tell the source and type of the sync`() {
        val running = mockk<WorkInfo>()
        every { running.state } returns WorkInfo.State.RUNNING
        every { running.tags } returns setOf("metadata_sync", "source_anilist", "type_rescan")
        every { workManager.getWorkInfosByTagFlow("metadata_sync") } returns flowOf(listOf(running))

        val viewModel = createViewModel()

        assertThat(viewModel.activeSyncSource.value).isEqualTo(MetadataSyncWorker.SOURCE_ANILIST)
        assertThat(viewModel.activeSyncType.value).isEqualTo(MetadataSyncWorker.SYNC_TYPE_RESCAN)
    }
}
