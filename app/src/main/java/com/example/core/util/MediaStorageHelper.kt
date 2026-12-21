// app/src/main/java/com/example/core/util/MediaStorageHelper.kt
package com.example.core.util

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File
import java.io.RandomAccessFile
import java.util.Locale

/**
 * Handles zero-permission MediaStore exports (Android 10+), reliable external file
 * viewing/sharing via FileProvider with MIME inference and wildcard chooser fallback,
 * and best-effort secure zero-overwrite deletion of local files.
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
     * Infers a usable MIME type from the provided value or filename extension.
     */
    fun resolveMimeType(displayName: String?, providedMime: String?): String {
        val cleaned = providedMime?.trim()?.lowercase(Locale.US)
        if (!cleaned.isNullOrBlank() && cleaned != "application/octet-stream" && cleaned != "*/*") {
            return cleaned
        }
        val ext = displayName
            ?.substringAfterLast('.', missingDelimiterValue = "")
            ?.trim()
            ?.lowercase(Locale.US)
            .orEmpty()
        if (ext.isNotEmpty()) {
            val inferred = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            if (!inferred.isNullOrBlank()) {
                return inferred
            }
        }
        return "*/*"
    }

    fun isImageMedia(mimeType: String?, displayName: String?): Boolean {
        val resolved = resolveMimeType(displayName, mimeType)
        if (resolved.startsWith("image/")) return true
        val ext = displayName?.substringAfterLast('.', "")?.trim()?.lowercase(Locale.US).orEmpty()
        return ext in IMAGE_EXTENSIONS
    }

    fun isAudioMedia(mimeType: String?, displayName: String?): Boolean {
        val resolved = resolveMimeType(displayName, mimeType)
        if (resolved.startsWith("audio/")) return true
        val ext = displayName?.substringAfterLast('.', "")?.trim()?.lowercase(Locale.US).orEmpty()
        return ext in AUDIO_EXTENSIONS
    }

    private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "avif")
    private val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "aac", "wav", "ogg", "opus", "flac", "wma", "amr", "mid", "midi")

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
        val cleanName = sanitizeDisplayName(displayName.ifBlank { sourceFile.name })
        val resolved = resolveMimeType(cleanName, mimeType)
        val resolvedMime = if (resolved == "*/*") "application/octet-stream" else resolved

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

    /**
     * Opens a local decrypted file in an external app via FileProvider.
     * Falls back to a wildcard chooser if the specific MIME type has no matching viewer.
     */
    fun openFileExternally(
        context: Context,
        file: File,
        displayName: String? = null,
        mimeType: String? = null,
        forceChooserAllTypes: Boolean = false,
    ): Result<Unit> = runCatching {
        if (!file.exists() || file.length() <= 0L) {
            throw IllegalStateException("file_missing")
        }
        val title = sanitizeDisplayName(displayName?.takeIf { it.isNotBlank() } ?: file.name)
        val shareableFile = prepareShareableFile(context, file, title)
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            shareableFile,
        )
        val resolvedMime = if (forceChooserAllTypes) "*/*" else resolveMimeType(title, mimeType)

        fun launchViewChooser(type: String) {
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, type)
                clipData = ClipData.newRawUri(title, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(viewIntent, title).apply {
                clipData = ClipData.newRawUri(title, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }

        try {
            launchViewChooser(resolvedMime)
        } catch (firstErr: ActivityNotFoundException) {
            if (resolvedMime != "*/*") {
                launchViewChooser("*/*")
            } else {
                throw firstErr
            }
        }
    }

    /**
     * Shares a local decrypted file via Android's share sheet using FileProvider.
     */
    fun shareFileExternally(
        context: Context,
        file: File,
        displayName: String? = null,
        mimeType: String? = null,
    ): Result<Unit> = runCatching {
        if (!file.exists() || file.length() <= 0L) {
            throw IllegalStateException("file_missing")
        }
        val title = sanitizeDisplayName(displayName?.takeIf { it.isNotBlank() } ?: file.name)
        val shareableFile = prepareShareableFile(context, file, title)
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            shareableFile,
        )
        val resolvedMime = resolveMimeType(title, mimeType)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = resolvedMime
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(title, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(sendIntent, title).apply {
            clipData = ClipData.newRawUri(title, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private fun prepareShareableFile(context: Context, sourceFile: File, cleanName: String): File {
        if (sourceFile.name == cleanName) return sourceFile
        return runCatching {
            val dir = File(context.cacheDir, SHARED_OPEN_DIR).apply { mkdirs() }
            val dest = File(dir, cleanName)
            sourceFile.inputStream().use { input ->
                dest.outputStream().use { output ->
                    input.copyTo(output, bufferSize = ZERO_BUFFER_SIZE)
                }
            }
            dest
        }.getOrDefault(sourceFile)
    }

    private fun sanitizeDisplayName(raw: String): String =
        raw.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifBlank { "file" }

    private const val SHARED_OPEN_DIR = "shared_open"
    private const val ZERO_BUFFER_SIZE = 32 * 1024
}
