package br.acerola.comic.service.network.cover

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Covers of other devices already downloaded, in the app cache (never the user's tree). Survives
 * closing the screen and the app: a cover is only downloaded again when its version changes.
 * Same rules as Desktop's `remote_cover_cache.rs`.
 */
@Singleton
class RemoteCoverCache
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) {
        private val dir get() = File(context.cacheDir, "remote_covers")

        /** URI of this exact version, if it was already downloaded. Version 0 means "unknown". */
        fun find(
            peerId: String,
            comicName: String,
            coverVersion: Long,
        ): String? {
            if (coverVersion == 0L) return null
            val file = File(dir, "${key(peerId, comicName)}_$coverVersion.jpg")
            return if (file.isFile && file.length() > 0) file.toUri() else null
        }

        /** Writes to a temporary file and renames it, so [find] never sees half a cover. */
        fun save(
            peerId: String,
            comicName: String,
            coverVersion: Long,
            bytes: ByteArray,
        ): String {
            dir.mkdirs()
            val key = key(peerId, comicName)
            val file = File(dir, "${key}_$coverVersion.jpg")
            val temp = File.createTempFile(key, ".tmp", dir)
            try {
                temp.writeBytes(bytes)
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            } finally {
                temp.delete()
            }
            removeStale(peerId, key, file.name)
            return file.toUri()
        }

        /** Drops older versions of this cover and this peer's files in the previous naming
         *  (`<peer>_<title>_<version>.jpg`), which nothing reads anymore. */
        private fun removeStale(
            peerId: String,
            key: String,
            current: String,
        ) {
            dir
                .listFiles { file -> file.name != current && (file.name.startsWith("${key}_") || file.name.startsWith("${peerId}_")) }
                ?.forEach { it.delete() }
        }

        /** Hash of the raw names: replacing special characters made different titles share a file. */
        private fun key(
            peerId: String,
            comicName: String,
        ): String =
            MessageDigest
                .getInstance("SHA-256")
                .digest("$peerId\n$comicName".toByteArray())
                .take(16)
                .joinToString("") { "%02x".format(it) }

        private fun File.toUri(): String = toURI().toString()
    }
