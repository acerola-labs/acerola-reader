package br.acerola.comic.service.file

import android.content.Context
import androidx.documentfile.provider.DocumentFile
import arrow.core.Either
import arrow.core.left
import br.acerola.comic.error.message.IoError
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FileStorageHandler
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) {
        suspend fun saveFile(
            folder: DocumentFile,
            fileName: String,
            mimeType: String,
            bytes: ByteArray,
        ): Either<IoError, String> =
            withContext(Dispatchers.IO) {
                val existingFile = folder.findFile(fileName)
                val file =
                    existingFile ?: folder.createFile(mimeType, fileName)

                        ?: return@withContext IoError
                            .FileWriteError(
                                path = fileName,
                                cause = Exception("Could not create file in folder: ${folder.uri}. Ensure it's a writable Tree Document."),
                            ).left()

                Either
                    .catch {
                        val output = context.contentResolver.openOutputStream(file.uri, "wt") ?: throw IOException("No output stream for $fileName")
                        output.use { it.write(bytes) }
                        file.uri.toString()
                    }.mapLeft { cause ->
                        if (existingFile == null) file.delete()
                        IoError.FileWriteError(path = fileName, cause = cause)
                    }
            }
    }
