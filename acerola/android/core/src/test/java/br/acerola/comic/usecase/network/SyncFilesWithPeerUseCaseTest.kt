package br.acerola.comic.usecase.network

import br.acerola.comic.service.PeerAddress
import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test

class SyncFilesWithPeerUseCaseTest {
    private val p2pUseCase = mockk<P2pUseCase>()
    private val useCase = SyncFilesWithPeerUseCase(p2pUseCase)
    private val peer = PeerAddress(id = "peer-1", deviceId = "device-1", addrs = byteArrayOf())

    @Test
    fun `starts the whole library protocol with the paired peer`() =
        runTest {
            every { p2pUseCase.getPairedPeers() } returns listOf(peer)
            coEvery { p2pUseCase.connect(any(), any()) } returns true

            assertThat(useCase("peer-1")).isEqualTo(SyncWithPeerResult.STARTED)

            coVerify { p2pUseCase.connect(peer, "acerola/sync-files/1".toByteArray()) }
        }

    @Test
    fun `reports declined when the mobile data gate says no`() =
        runTest {
            every { p2pUseCase.getPairedPeers() } returns listOf(peer)
            coEvery { p2pUseCase.connect(any(), any()) } returns false

            assertThat(useCase("peer-1")).isEqualTo(SyncWithPeerResult.DECLINED_MOBILE_DATA)
        }

    @Test
    fun `does not connect to a peer that is not paired`() =
        runTest {
            every { p2pUseCase.getPairedPeers() } returns listOf(peer)

            assertThat(useCase("other")).isEqualTo(SyncWithPeerResult.NOT_PAIRED)

            coVerify(exactly = 0) { p2pUseCase.connect(any(), any()) }
        }
}
