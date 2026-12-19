// app/src/main/java/com/example/core/util/MediaStorageHelper.kt
package com.example.core.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.io.RandomAccessFile

/**
 * Handles zero-permission MediaStore exports (Android 10+), external file viewing
 * via FileProvider, and best-effort secure zero-overwrite deletion of local files.
 */
object MediaStorageHelper {

    /**
     * Overwrites the file content with zeros and fsyncs before deleting it so
     * no readable bytes remain on app storage.
     */
    fun secureDeleteFile(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        val file = File(path)
        if (!file.exists()) return false
        return runCatching {
            val length = file.length()
            if (length > 0L) {
                RandomAccessFile(file, "rws").use { raf ->
                    val zeros = ByteArray(ZERO_BUFFER_SIZE)
                    var remaining = length
                    raf.seek(0L)
                    while (remaining > 0L) {
                        val toWrite = minOf(remaining, zeros.size.toLong()).toInt()
                        raf.write(zeros, 0, toWrite)
                        remaining -= toWrite
                    }
                    raf.fd.sync()
                }
            }
            file.delete()
        }.getOrDefault(false)
    }

    /**
     * Saves a local decrypted file to shared device storage using MediaStore
     * without requiring broad storage permissions (API 29+).
     */
    fun saveToDeviceStorage(
        context: Context,
        sourceFile: File,
        displayName: String,
        mimeType: String?,
    ): Result<String> = runCatching {
        require(sourceFile.exists() && sourceFile.length() > 0L) { "file_missing" }
        val resolvedMime = mimeType?.takeIf { it.isNotBlank() } ?: "application/octet-stream"
        val cleanName = displayName.ifBlank { sourceFile.name }
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")

        val (collection, relativePath) = when {
            resolvedMime.startsWith("image/") -> {
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to
                    "${Environment.DIRECTORY_PICTURES}/xMessenger"
            }
            resolvedMime.startsWith("audio/") -> {
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to
                    "${Environment.DIRECTORY_MUSIC}/xMessenger"
            }
            resolvedMime.startsWith("video/") -> {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to
                    "${Environment.DIRECTORY_MOVIES}/xMessenger"
            }
            else -> {
                MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to
                    "${Environment.DIRECTORY_DOWNLOADS}/xMessenger"
            }
        }

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, cleanName)
            put(MediaStore.MediaColumns.MIME_TYPE, resolvedMime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }

        val resolver = context.contentResolver
        val uri = resolver.insert(collection, values)
            ?: throw IllegalStateException("mediastore_insert_failed")

        try {
            resolver.openOutputStream(uri)?.use { out ->
                sourceFile.inputStream().use { input ->
                    input.copyTo(out, bufferSize = ZERO_BUFFER_SIZE)
                }
            } ?: throw IllegalStateException("mediastore_stream_failed")

            val finalize = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            resolver.update(uri, finalize, null, null)
            "$relativePath/$cleanName"
        } catch (t: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw t
        }
    }

    fun openFileExternally(
        context: Context,
        file: File,
        mimeType: String?,
    ): Boolean = runCatching {
        if (!file.exists()) return false
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType?.takeIf { it.isNotBlank() } ?: "*/*")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, file.name))
        true
    }.getOrDefault(false)

    private const val ZERO_BUFFER_SIZE = 32 * 1024
}
