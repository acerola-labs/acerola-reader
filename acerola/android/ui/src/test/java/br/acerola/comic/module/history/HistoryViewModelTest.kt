package br.acerola.comic.module.history

import app.cash.turbine.test
import br.acerola.comic.MainDispatcherRule
import br.acerola.comic.adapter.contract.gateway.ComicGateway
import br.acerola.comic.adapter.contract.gateway.HistoryGateway
import br.acerola.comic.dto.archive.ComicDirectoryDto
import br.acerola.comic.dto.metadata.comic.ComicMetadataDto
import br.acerola.comic.error.UserMessage
import br.acerola.comic.logging.AcerolaLogger
import br.acerola.comic.module.main.history.HistoryViewModel
import br.acerola.comic.service.network.event.P2pEventBus
import br.acerola.comic.usecase.chapter.GetChapterCountUseCase
import br.acerola.comic.usecase.comic.ObserveLibraryUseCase
import br.acerola.comic.usecase.history.ObserveHistoryUseCase
import br.acerola.comic.usecase.metadata.ManageCategoriesUseCase
import br.acerola.comic.usecase.network.P2pUseCase
import br.acerola.comic.usecase.network.SyncWithPeerResult
import br.acerola.comic.usecase.network.history.SyncHistoryWithPeerUseCase
import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModelTest {
    @get:Rule
    val coroutineRule = MainDispatcherRule()

    private val historyGateway = mockk<HistoryGateway>(relaxed = true)
    private val mangadexRepo = mockk<ComicGateway<ComicMetadataDto>>(relaxed = true)
    private val directoryRepo = mockk<ComicGateway<ComicDirectoryDto>>(relaxed = true)
    private val manageCategoriesUseCase = mockk<ManageCategoriesUseCase>(relaxed = true)
    private val getChapterCountUseCase = mockk<GetChapterCountUseCase>(relaxed = true)
    private val p2pUseCase = mockk<P2pUseCase>(relaxed = true)
    private val syncHistoryWithPeerUseCase = mockk<SyncHistoryWithPeerUseCase>(relaxed = true)
    private val p2pEventBus = mockk<P2pEventBus>(relaxed = true)

    private lateinit var observeHistoryUseCase: ObserveHistoryUseCase
    private lateinit var mangadexObserve: ObserveLibraryUseCase<ComicMetadataDto>
    private lateinit var directoryObserve: ObserveLibraryUseCase<ComicDirectoryDto>

    private lateinit var viewModel: HistoryViewModel

    @Before
    fun setup() {
        mockkObject(AcerolaLogger)
        every { AcerolaLogger.d(any(), any(), any()) } returns Unit

        every { historyGateway.getAllRecentHistory() } returns MutableStateFlow(emptyList())
        every { mangadexRepo.observeLibrary() } returns MutableStateFlow(emptyList())
        every { directoryRepo.observeLibrary() } returns MutableStateFlow(emptyList())
        every { manageCategoriesUseCase.getAllComicCategories() } returns MutableStateFlow(emptyMap())
        every { getChapterCountUseCase() } returns MutableStateFlow(emptyMap())
        every { p2pEventBus.events } returns MutableSharedFlow()

        observeHistoryUseCase = ObserveHistoryUseCase(historyGateway)
        mangadexObserve = ObserveLibraryUseCase(comicRepository = mangadexRepo)
        directoryObserve = ObserveLibraryUseCase(comicRepository = directoryRepo)

        viewModel =
            HistoryViewModel(
                observeHistoryUseCase = observeHistoryUseCase,
                mangadexObserve = mangadexObserve,
                directoryObserve = directoryObserve,
                manageCategoriesUseCase = manageCategoriesUseCase,
                getChapterCountUseCase = getChapterCountUseCase,
                p2pUseCase = p2pUseCase,
                syncHistoryWithPeerUseCase = syncHistoryWithPeerUseCase,
                p2pEventBus = p2pEventBus,
            )
    }

    @After
    fun tearDown() {
        unmockkObject(AcerolaLogger)
    }

    @Test
    fun `should initialize with empty list`() =
        runTest {
            viewModel.historyItems.test {
                assertThat(awaitItem()).isEmpty()
            }
        }

    @Test
    fun `syncHistoryWithPeer sends an error and does not mark syncing when the peer is not paired`() =
        runTest {
            coEvery { syncHistoryWithPeerUseCase(any()) } returns SyncWithPeerResult.NOT_PAIRED

            viewModel.uiEvents.test {
                viewModel.syncHistoryWithPeer("peer-1")
                assertThat(awaitItem()).isInstanceOf(UserMessage.Raw::class.java)
            }
            assertThat(viewModel.isSyncingWithPeer.value).isFalse()
        }

    @Test
    fun `syncHistoryWithPeer does nothing when the mobile-data gate declines`() =
        runTest {
            coEvery { syncHistoryWithPeerUseCase(any()) } returns SyncWithPeerResult.DECLINED_MOBILE_DATA

            viewModel.syncHistoryWithPeer("peer-1")

            // Confirms the coroutine on `Dispatchers.IO` already ran to completion before checking
            // "nothing else happened" — without this the assertion below could pass just because
            // there wasn't enough time yet.
            coVerify(timeout = 2000) { syncHistoryWithPeerUseCase("peer-1") }

            assertThat(viewModel.isSyncingWithPeer.value).isFalse()
            viewModel.uiEvents.test {
                expectNoEvents()
            }
        }
}
