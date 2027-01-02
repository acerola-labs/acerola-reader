package br.acerola.comic.usecase.network

import br.acerola.comic.logging.AcerolaLogger
import br.acerola.comic.logging.LogSource
import br.acerola.comic.service.ConnectedPeerInfo
import br.acerola.comic.service.NetworkMode
import br.acerola.comic.service.P2pService
import br.acerola.comic.service.PeerAddress
import br.acerola.comic.service.RelaySettings
import br.acerola.comic.service.SyncDirection
import br.acerola.comic.service.network.MobileDataSyncGate
import br.acerola.comic.service.network.cover.RemoteCoverCache
import java.io.Closeable
import javax.inject.Inject

class P2pUseCase
    @Inject
    constructor(
        private val p2pService: P2pService,
        private val mobileDataSyncGate: MobileDataSyncGate,
        private val remoteCoverCache: RemoteCoverCache,
    ) : Closeable {
        fun getLocalId(): String {
            val id = p2pService.getLocalId()
            AcerolaLogger.d("P2pUseCase", "getLocalId: $id", LogSource.NETWORK)
            return id
        }

        fun getLocalAddress(): PeerAddress {
            val addr = p2pService.getLocalAddress()
            AcerolaLogger.d("P2pUseCase", "getLocalAddress: ${addr.id}", LogSource.NETWORK)
            return addr
        }

        fun setLocalDeviceName(name: String) {
            AcerolaLogger.i("P2pUseCase", "Renaming local device to: $name", LogSource.NETWORK)
            p2pService.setLocalDeviceName(name)
        }

        /** Suspends on [MobileDataSyncGate.ensureAllowed] before opening the connection — covers both
         *  the pairing handshake and the sync triggers (history/files), since
         *  both go through the same generic `connect` (the only difference is the ALPN). Returns `false`
         *  without opening anything if the user declines in the dialog — the caller must check this so
         *  a "syncing" spinner is not left stuck forever waiting for an event that
         *  will never arrive (see [SyncComicWithPeerUseCase]/[SyncHistoryEntryWithPeerUseCase]/
         *  `SyncHistoryWithPeerUseCase`). */
        suspend fun connect(
            peerAddress: PeerAddress,
            alpn: ByteArray,
        ): Boolean {
            if (!mobileDataSyncGate.ensureAllowed()) return false
            AcerolaLogger.i("P2pUseCase", "Connecting to peer: ${peerAddress.id}", LogSource.NETWORK)
            p2pService.connect(peerAddress, alpn)
            return true
        }

        suspend fun syncComic(
            peerAddress: PeerAddress,
            comicName: String,
            direction: SyncDirection,
            chapters: List<String> = emptyList(),
        ): Boolean {
            if (!mobileDataSyncGate.ensureAllowed()) return false
            AcerolaLogger.i(
                "P2pUseCase",
                "Syncing comic '$comicName' with peer: ${peerAddress.id} ($direction)",
                LogSource.NETWORK,
            )
            p2pService.syncComic(peerAddress, comicName, direction, chapters)
            return true
        }

        suspend fun syncHistoryEntry(
            peerAddress: PeerAddress,
            comicName: String,
            chapterSorts: List<String>,
        ): Boolean {
            if (!mobileDataSyncGate.ensureAllowed()) return false
            AcerolaLogger.i(
                "P2pUseCase",
                "Syncing history entry for '$comicName' with peer: ${peerAddress.id}",
                LogSource.NETWORK,
            )
            p2pService.syncHistoryEntry(peerAddress, comicName, chapterSorts)
            return true
        }

        fun browseLibrary(peerAddress: PeerAddress) {
            AcerolaLogger.i("P2pUseCase", "Browsing library of peer: ${peerAddress.id}", LogSource.NETWORK)
            p2pService.browseLibrary(peerAddress)
        }

        /** Cover already on disk for this exact version, so it needs no connection at all. */
        fun cachedCover(
            peerId: String,
            comicName: String,
            coverVersion: Long,
        ): String? = remoteCoverCache.find(peerId, comicName, coverVersion)

        fun browseCover(
            peerAddress: PeerAddress,
            comicName: String,
            knownVersion: Long?,
        ) {
            AcerolaLogger.i(
                "P2pUseCase",
                "Browsing cover of '$comicName' from peer: ${peerAddress.id}",
                LogSource.NETWORK,
            )
            p2pService.browseCover(peerAddress, comicName, knownVersion)
        }

        fun switchToLocal() {
            AcerolaLogger.i("P2pUseCase", "Switching to LOCAL mode", LogSource.NETWORK)
            p2pService.switchToLocal()
        }

        fun switchToRelay() {
            AcerolaLogger.i("P2pUseCase", "Switching to RELAY mode", LogSource.NETWORK)
            p2pService.switchToRelay()
        }

        fun getMode(): NetworkMode = p2pService.getMode()

        fun getConnectedPeers(): Map<String, List<ByteArray>> = p2pService.getConnectedPeers()

        fun getConnectedPeersWithInfo(): List<ConnectedPeerInfo> = p2pService.getConnectedPeersWithInfo()

        fun getPairedPeers(): List<PeerAddress> = p2pService.getPairedPeers()

        fun hasIrohServicesTicket(): Boolean = p2pService.hasIrohServicesTicket()

        fun setIrohServicesTicket(ticket: String) {
            AcerolaLogger.i("P2pUseCase", "Setting Iroh Services ticket", LogSource.NETWORK)
            p2pService.setIrohServicesTicket(ticket)
        }

        fun clearIrohServicesTicket() {
            AcerolaLogger.i("P2pUseCase", "Clearing Iroh Services ticket", LogSource.NETWORK)
            p2pService.clearIrohServicesTicket()
        }

        fun restart(relaySettings: RelaySettings) {
            AcerolaLogger.i("P2pUseCase", "Restarting p2p node", LogSource.NETWORK)
            p2pService.restart(relaySettings)
        }

        fun removePairedPeer(id: String) {
            AcerolaLogger.i("P2pUseCase", "Removing paired peer: $id", LogSource.NETWORK)
            p2pService.removePairedPeer(id)
        }

        fun shutdown() {
            p2pService.shutdown()
        }

        override fun close() {
            p2pService.close()
        }
    }
