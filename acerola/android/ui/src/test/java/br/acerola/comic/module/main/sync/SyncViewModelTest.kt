package br.acerola.comic.module.main.sync

import android.content.Context
import br.acerola.comic.MainDispatcherRule
import br.acerola.comic.config.preference.DeviceAliasPreference
import br.acerola.comic.config.preference.PeerNicknamePreference
import br.acerola.comic.config.preference.RelayPreference
import br.acerola.comic.module.main.sync.state.ConnectError
import br.acerola.comic.module.main.sync.state.LogState
import br.acerola.comic.module.main.sync.state.SyncAction
import br.acerola.comic.module.main.sync.state.SyncUiState
import br.acerola.comic.service.NetworkMode
import br.acerola.comic.service.PeerAddress
import br.acerola.comic.service.RelaySettings
import br.acerola.comic.service.network.event.P2pEventBus
import br.acerola.comic.usecase.network.P2pUseCase
import br.acerola.comic.usecase.network.history.SyncHistoryLogUseCase
import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner


/**
 * Covers how [SyncViewModel] reacts to a `P2pUseCase.connect` declined by the
 * `MobileDataSyncGate` (user cancelled the global mobile data dialog) — without this, the
 * "syncing"/"connecting" spinner stayed stuck waiting for an event that never arrives
 * (60s timeout for `syncingKeys`, or the 15s `CONNECT_TIMEOUT_MS` for pairing, both
 * replaced by an immediate reaction to the returned `false`). The gate itself is already covered by
 * `P2pUseCaseTest`/`MobileDataSyncGateTest` (`core` module) — here only the UI reaction.
 *
 * Runs under Robolectric (same reason as [br.acerola.comic.module.comic.ComicViewModelTest]):
 * `refreshLocalInfo()` in `init` calls `PairingCode.encode`, which uses the real
 * `android.util.Base64`.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class SyncViewModelTest {
    @get:Rule
    val coroutineRule = MainDispatcherRule()

    private val context = mockk<Context>(relaxed = true)
    private val p2pUseCase = mockk<P2pUseCase>(relaxed = true)
    private val syncHistoryLogUseCase = mockk<SyncHistoryLogUseCase>(relaxed = true)
    private val p2pEventBus = P2pEventBus()

    private val pairedPeer = PeerAddress(id = "peer-1", deviceId = null, addrs = byteArrayOf(), deviceName = "Peer 1")

    @Before
    fun setup() {
        mockkObject(RelayPreference)
        mockkObject(DeviceAliasPreference)
        mockkObject(PeerNicknamePreference)

        every { RelayPreference.relaySettingsFlow(any()) } returns flowOf(RelayPreference.RelaySettings())
        every { DeviceAliasPreference.deviceAliasFlow(any()) } returns flowOf(null)
        every { PeerNicknamePreference.nicknamesFlow(any()) } returns flowOf(emptyMap())

        every { p2pUseCase.getLocalAddress() } returns pairedPeer.copy(id = "local-id", deviceName = null)
        every { p2pUseCase.getLocalId() } returns "local-id"
        every { p2pUseCase.getMode() } returns NetworkMode.LOCAL
        every { p2pUseCase.getPairedPeers() } returns listOf(pairedPeer)
        every { p2pUseCase.getConnectedPeersWithInfo() } returns emptyList()
        every { p2pUseCase.hasIrohServicesTicket() } returns false
        coEvery { syncHistoryLogUseCase.findRecent(any()) } returns emptyList()
    }

    @After
    fun tearDown() {
        unmockkObject(RelayPreference, DeviceAliasPreference, PeerNicknamePreference)
    }

    private fun createViewModel() = SyncViewModel(p2pUseCase, p2pEventBus, syncHistoryLogUseCase, context)

    /** A real `Thread.sleep` (not `delay()` — the work being awaited runs on the real
     *  `Dispatchers.IO`, its own thread pool, unaffected by this test's `TestDispatcher`
     *  virtual time) — it only exists to give the matching `viewModelScope.launch
     *  (Dispatchers.IO)` time to finish before the assertion. */
    private fun awaitState(
        viewModel: SyncViewModel,
        timeoutMs: Long = 2000,
        predicate: (SyncUiState) -> Boolean,
    ): SyncUiState {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val state = viewModel.uiState.value
            if (predicate(state)) return state
            Thread.sleep(20)
        }
        return viewModel.uiState.value
    }

    @Test
    fun `triggerSync clears the spinner immediately when the mobile-data gate declines`() =
        runTest {
            coEvery { p2pUseCase.connect(any(), any()) } returns false
            val viewModel = createViewModel()

            viewModel.onAction(SyncAction.SyncHistory(peerId = "peer-1"))

            // No "contains the key right after onAction" check: that races against the very
            // `viewModelScope.launch(Dispatchers.IO)` that decides to remove the key — in CI (slower/
            // more contended), that IO may finish before the assertion runs, making the
            // test fail for a reason that isn't a bug at all (the spinner just turned off too fast
            // for this check to see). What really matters is the final state.
            val finalState = awaitState(viewModel) { it.syncingKeys.isEmpty() }
            assertThat(finalState.syncingKeys).isEmpty()
        }

    @Test
    fun `triggerSync keeps the spinner on when the gate allows`() =
        runTest {
            coEvery { p2pUseCase.connect(any(), any()) } returns true
            val viewModel = createViewModel()

            viewModel.onAction(SyncAction.SyncHistory(peerId = "peer-1"))

            val state = awaitState(viewModel) { "peer-1:history" in it.syncingKeys }
            assertThat(state.syncingKeys).contains("peer-1:history")
        }

    @Test
    fun `confirmConnect resets without an error when the mobile-data gate declines`() =
        runTest {
            coEvery { p2pUseCase.connect(any(), any()) } returns false
            val viewModel = createViewModel()

            viewModel.onAction(SyncAction.ProposeConnect(encodePairingCode("peer-2")))
            assertThat(viewModel.uiState.value.pendingConnect).isNotNull()

            viewModel.onAction(SyncAction.ConfirmConnect)

            val finalState = awaitState(viewModel) { !it.connecting }
            assertThat(finalState.connecting).isFalse()
            // Declining mobile data isn't a connection failure — showing `CONNECTION_FAILED`
            // here would be misleading (the global dialog itself already communicated the choice).
            assertThat(finalState.connectError).isNull()
        }

    @Test
    fun `changing the relay restarts the node with the new config`() =
        runTest {
            val settings = MutableStateFlow(RelayPreference.RelaySettings())
            every { RelayPreference.relaySettingsFlow(any()) } returns settings
            createViewModel()

            settings.value = RelayPreference.RelaySettings(customRelayUrls = listOf("https://relay.test.local"))

            verify(timeout = 2000, exactly = 1) {
                p2pUseCase.restart(RelaySettings(useIrohPublicNetwork = false, customRelayUrls = listOf("https://relay.test.local")))
            }
        }

    @Test
    fun `opening the screen does not restart the node`() =
        runTest {
            // The same config emitted twice: the initial read and an unrelated rewrite.
            every { RelayPreference.relaySettingsFlow(any()) } returns
                flowOf(RelayPreference.RelaySettings(), RelayPreference.RelaySettings())
            createViewModel()

            Thread.sleep(300)
            verify(exactly = 0) { p2pUseCase.restart(any()) }
        }

    private fun encodePairingCode(peerId: String) =
        br.acerola.comic.util.p2p.PairingCode
            .encode(id = peerId, deviceId = null, addrs = byteArrayOf())

    @Test
    fun `a code that is not a pairing code is rejected`() =
        runTest {
            val viewModel = createViewModel()

            viewModel.onAction(SyncAction.ProposeConnect("not a pairing code"))

            assertThat(viewModel.uiState.value.connectError).isEqualTo(ConnectError.INVALID_CODE)
            assertThat(viewModel.uiState.value.pendingConnect).isNull()
        }

    @Test
    fun `sync all runs both protocols once even when tapped twice`() =
        runTest {
            coEvery { p2pUseCase.connect(any(), any()) } returns true
            val viewModel = createViewModel()

            viewModel.onAction(SyncAction.SyncAll(peerId = "peer-1"))
            viewModel.onAction(SyncAction.SyncAll(peerId = "peer-1"))

            assertThat(viewModel.uiState.value.syncingKeys).containsExactly("peer-1:history", "peer-1:files")
            Thread.sleep(300)
            coVerify(exactly = 2) { p2pUseCase.connect(any(), any()) }
        }

    @Test
    fun `a history error stops only the history spinner and marks the peer as failed`() =
        runTest {
            coEvery { p2pUseCase.connect(any(), any()) } returns true
            val viewModel = createViewModel()
            viewModel.onAction(SyncAction.SyncAll(peerId = "peer-1"))

            p2pEventBus.emit("sync:history:error", """{"peerId":"peer-1","message":"boom","code":null}""")

            val state = awaitState(viewModel) { "peer-1" in it.lastSyncResultByPeer }
            assertThat(state.syncingKeys).containsExactly("peer-1:files")
            assertThat(state.lastSyncResultByPeer["peer-1"]?.state).isEqualTo(LogState.ERROR)
            assertThat(state.lastSyncResultByPeer["peer-1"]?.message).isEqualTo("boom")
            assertThat(state.lastSyncedByPeer).doesNotContainKey("peer-1")
        }

    @Test
    fun `removing a peer unpairs it and forgets its nickname`() =
        runTest {
            coEvery { PeerNicknamePreference.setNickname(any(), any(), any()) } returns Unit
            val viewModel = createViewModel()
            assertThat(awaitState(viewModel) { it.pairedPeers.isNotEmpty() }.pairedPeers).hasSize(1)

            viewModel.onAction(SyncAction.RemovePeer(peerId = "peer-1"))

            assertThat(awaitState(viewModel) { it.pairedPeers.isEmpty() }.pairedPeers).isEmpty()
            verify { p2pUseCase.removePairedPeer("peer-1") }
            coVerify { PeerNicknamePreference.setNickname(context, "peer-1", null) }
        }

    @Test
    fun `the timeout of a finished sync does not stop the spinner of the next one`() =
        runTest {
            coEvery { p2pUseCase.connect(any(), any()) } returns true
            val viewModel = createViewModel()
            viewModel.onAction(SyncAction.SyncHistory(peerId = "peer-1"))
            p2pEventBus.emit("sync:history:error", """{"peerId":"peer-1","message":"boom","code":null}""")
            assertThat(awaitState(viewModel) { it.syncingKeys.isEmpty() }.syncingKeys).isEmpty()
            advanceTimeBy(40_000)

            viewModel.onAction(SyncAction.SyncHistory(peerId = "peer-1"))
            advanceTimeBy(30_000)
            assertThat(viewModel.uiState.value.syncingKeys).containsExactly("peer-1:history")

            advanceTimeBy(31_000)
            assertThat(viewModel.uiState.value.syncingKeys).isEmpty()
        }
}
