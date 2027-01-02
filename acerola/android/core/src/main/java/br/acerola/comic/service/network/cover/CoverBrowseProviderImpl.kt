package br.acerola.comic.service.network.cover

import android.content.Context
import androidx.core.net.toUri
import br.acerola.comic.local.dao.archive.ComicDirectoryDao
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import p2p.CoverBrowseProvider
import p2p.FfiCoverEntry
import javax.inject.Inject
import javax.inject.Singleton

/** Thumbnails made at the same time for other devices, however many the peer asks for. */
private const val MAX_PARALLEL_THUMBNAILS = 4

/**
 * Kotlin implementation of [CoverBrowseProvider] used by the Rust protocol
 * `acerola/browse-cover/1`. Covers are small enough to cross the FFI boundary as a whole
 * `ByteArray`, unlike chapters — no handle-based chunking needed here.
 */
@Singleton
class CoverBrowseProviderImpl
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val comicDirectoryDao: ComicDirectoryDao,
        private val remoteCoverCache: RemoteCoverCache,
    ) : CoverBrowseProvider {
        private val thumbnailSlots = Semaphore(MAX_PARALLEL_THUMBNAILS)

        override fun getLocalCover(comicName: String): FfiCoverEntry =
            runBlocking {
                val directory = comicDirectoryDao.getDirectoryByName(comicName)
                val bytes =
                    directory?.cover?.let { coverUri ->
                        thumbnailSlots.withPermit {
                            runCatching {
                                context.contentResolver.openInputStream(coverUri.toUri())?.use { coverThumbnail(it.readBytes()) }
                            }.getOrNull()
                        }
                    }
                FfiCoverEntry(coverVersion = directory?.lastModified ?: 0L, bytes = bytes)
            }

        override fun saveRemoteCover(
            peerId: String,
            comicName: String,
            coverVersion: Long,
            bytes: ByteArray,
        ): String = remoteCoverCache.save(peerId, comicName, coverVersion, bytes)
    }
