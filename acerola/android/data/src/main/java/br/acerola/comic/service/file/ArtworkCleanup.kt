package br.acerola.comic.service.file

import androidx.documentfile.provider.DocumentFile
import br.acerola.comic.pattern.media.MediaFile

/**
 * Removes what is left of a previous artwork (`cover.png` next to the new `cover.jpg`). Runs only
 * after the new file at [savedUri] is written, and only on the exact names the app uses: a loose
 * image such as `001.jpg` belongs to the user.
 */
fun DocumentFile.deleteReplacedArtwork(
    media: MediaFile,
    savedUri: String,
) {
    listFiles().forEach { file ->
        val name = file.name ?: return@forEach
        if (media.matches(name) && name != media.defaultFileName && file.uri.toString() != savedUri) file.delete()
    }
}
