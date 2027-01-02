package br.acerola.comic.usecase.network.history

import br.acerola.comic.logging.AcerolaLogger
import br.acerola.comic.logging.LogSource
import br.acerola.comic.usecase.network.P2pUseCase
import br.acerola.comic.usecase.network.SyncWithPeerResult
import javax.inject.Inject

/** Must match `HISTORY_SYNC_ALPN` in `SyncViewModel` — no native method exposes history sync
 *  directly (unlike [P2pUseCase.syncComic]/[P2pUseCase.browseLibrary]), so the ALPN has to be
 *  supplied by the Kotlin caller via the generic [P2pUseCase.connect]. */
private const val HISTORY_SYNC_ALPN = "acerola/sync-history/1"

/**
 * Resolves a paired peer's address by id and fires an `acerola/sync-history/1` session —
 * shared by the Sync screen's peer menu and the History screen's own sync entry point, since
 * both trigger the exact same protocol handshake.
 */
class SyncHistoryWithPeerUseCase
    @Inject
    constructor(
        private val p2pUseCase: P2pUseCase,
    ) {
        suspend operator fun invoke(peerId: String): SyncWithPeerResult {
            val peerAddress = p2pUseCase.getPairedPeers().find { it.id == peerId }
            if (peerAddress == null) {
                AcerolaLogger.w("SyncHistoryWithPeerUseCase", "Peer not paired: $peerId", LogSource.NETWORK)
                return SyncWithPeerResult.NOT_PAIRED
            }

            val started = p2pUseCase.connect(peerAddress, HISTORY_SYNC_ALPN.toByteArray())
            return if (started) SyncWithPeerResult.STARTED else SyncWithPeerResult.DECLINED_MOBILE_DATA
        }
    }
