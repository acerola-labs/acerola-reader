package br.acerola.comic.adapter.library.engine

import android.content.Context
import android.database.sqlite.SQLiteException
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import arrow.core.Either
import br.acerola.comic.adapter.contract.gateway.ComicLibraryWriteGateway
import br.acerola.comic.error.message.LibrarySyncError
import br.acerola.comic.local.dao.archive.ComicDirectoryDao
import br.acerola.comic.logging.AcerolaLogger
import br.acerola.comic.logging.LogSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ComicLibraryStateEngine
    @Inject
    constructor(
        private val directoryDao: ComicDirectoryDao,
        @param:ApplicationContext private val context: Context,
    ) : ComicLibraryWriteGateway {
        override suspend fun updateMangaSettings(
            comicId: Long,
            externalSyncEnabled: Boolean,
        ): Either<LibrarySyncError, Unit> =
            withContext(context = Dispatchers.IO) {
                AcerolaLogger.i(TAG, "Updating comic settings: $comicId (externalSyncEnabled=$externalSyncEnabled)", LogSource.REPOSITORY)
                try {
                    Either
                        .catch {
                            val existingManga = directoryDao.getDirectoryById(comicId) ?: return@catch
                            val updatedManga = existingManga.copy(externalSyncEnabled = externalSyncEnabled)
                            directoryDao.update(entity = updatedManga)
                        }.mapLeft { exception ->
                            AcerolaLogger.e(TAG, "Failed to update comic settings: $comicId", LogSource.REPOSITORY, throwable = exception)
                            when (exception) {
                                is SQLiteException -> LibrarySyncError.DatabaseError(cause = exception)
                                else -> LibrarySyncError.UnexpectedError(cause = exception)
                            }
                        }
                } finally {
                    // No progress needed for setting updates
                }
            }

        override suspend fun setMangaHidden(
            comicId: Long,
            hidden: Boolean,
        ): Either<LibrarySyncError, Unit> =
            withContext(context = Dispatchers.IO) {
                AcerolaLogger.i(TAG, "Setting hidden state for comic: $comicId to $hidden", LogSource.REPOSITORY)
                Either
                    .catch {
                        directoryDao.setDirectoryHidden(comicId, hidden = hidden)
                    }.mapLeft { exception ->
                        AcerolaLogger.e(TAG, "Failed to set hidden state for comic: $comicId", LogSource.REPOSITORY, throwable = exception)
                        LibrarySyncError.UnexpectedError(cause = exception)
                    }
            }

        override suspend fun hideManga(comicId: Long): Either<LibrarySyncError, Unit> =
            withContext(context = Dispatchers.IO) {
                AcerolaLogger.i(TAG, "Toggling hidden state for comic: $comicId", LogSource.REPOSITORY)
                Either
                    .catch {
                        val current = directoryDao.getDirectoryById(comicId)
                        val isHidden = current?.hidden ?: false
                        directoryDao.setDirectoryHidden(comicId, hidden = !isHidden)
                    }.mapLeft { exception ->
                        AcerolaLogger.e(TAG, "Failed to toggle hidden state for comic: $comicId", LogSource.REPOSITORY, throwable = exception)
                        LibrarySyncError.UnexpectedError(cause = exception)
                    }
            }

        override suspend fun deleteManga(comicId: Long): Either<LibrarySyncError, Unit> =
            withContext(context = Dispatchers.IO) {
                AcerolaLogger.i(TAG, "Deleting comic: $comicId", LogSource.REPOSITORY)
                Either
                    .catch {
                        val directory = directoryDao.getDirectoryById(comicId) ?: return@catch
                        val folderUri = directory.path.toUri()

                        // A folder that is already gone also answers `false`, and its row must still go away.
                        val folder = DocumentFile.fromSingleUri(context, folderUri)
                        if (folder != null && !folder.delete() && folder.exists()) {
                            throw IOException("Could not delete the folder of comic $comicId")
                        }
                        directoryDao.delete(entity = directory)
                    }.mapLeft { exception ->
                        AcerolaLogger.e(TAG, "Failed to delete comic: $comicId", LogSource.REPOSITORY, throwable = exception)
                        LibrarySyncError.UnexpectedError(cause = exception)
                    }
            }

        companion object {
            private const val TAG = "ComicLibraryStateEngine"
        }
    }
