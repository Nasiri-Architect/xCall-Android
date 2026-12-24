// app/src/main/java/com/example/core/util/AvatarStorageHelper.kt
package com.example.core.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer

/**
 * Stores, resizes, center-crops, and securely deletes user and peer profile avatars
 * inside app-private storage (filesDir/avatars/).
 *
 * Re-encoding through ImageDecoder + Bitmap.compress strips EXIF metadata (location,
 * device model, timestamps) and guarantees a compact 256x256 JPEG suitable for E2EE sync.
 */
object AvatarStorageHelper {
    private const val AVATARS_DIR = "avatars"
    private const val TARGET_SIZE_PX = 256
    private const val JPEG_QUALITY = 82
    const val MAX_AVATAR_BYTES = 2 * 1024 * 1024L

    fun avatarsDir(context: Context): File =
        File(context.filesDir, AVATARS_DIR).apply { mkdirs() }

    /**
     * Decodes an image picked via the zero-permission Photo Picker, handles EXIF rotation,
     * center-crops to a square 256x256 JPEG, writes to a unique file, and returns it.
     */
    fun saveAvatarFromUri(
        context: Context,
        uri: Uri,
        prefix: String,
    ): Result<File> = runCatching {
        val resolver = context.contentResolver
        val bitmap = runCatching {
            val source = ImageDecoder.createSource(resolver, uri)
            decodeAndResizeSquare(source)
        }.getOrElse {
            val rawBytes = resolver.openInputStream(uri)?.use { input ->
                val maxRead = 16 * 1024 * 1024
                val buffer = ByteArrayOutputStream()
                val chunk = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val read = input.read(chunk)
                    if (read <= 0) break
                    total += read
                    require(total <= maxRead) { "avatar_invalid_size" }
                    buffer.write(chunk, 0, read)
                }
                buffer.toByteArray()
            } ?: error("cannot_open_avatar")
            require(rawBytes.isNotEmpty()) { "avatar_invalid_size" }
            decodeAndResizeSquare(ImageDecoder.createSource(ByteBuffer.wrap(rawBytes)))
        }
        writeAvatarBitmap(context, bitmap, prefix)
    }

    /**
     * Re-encodes untrusted raw image bytes (from an incoming E2EE blob or backup restore)
     * into a sanitized square 256x256 JPEG file.
     */
    fun saveAvatarBytes(
        context: Context,
        bytes: ByteArray,
        prefix: String,
    ): Result<File> = runCatching {
        require(bytes.isNotEmpty() && bytes.size.toLong() <= MAX_AVATAR_BYTES) {
            "avatar_invalid_size"
        }
        val source = ImageDecoder.createSource(ByteBuffer.wrap(bytes))
        val bitmap = decodeAndResizeSquare(source)
        writeAvatarBitmap(context, bitmap, prefix)
    }

    /**
     * Re-encodes a decrypted avatar image file (from an incoming E2EE blob) into a sanitized
     * square 256x256 JPEG stored under filesDir/avatars/.
     */
    fun saveAvatarFromFile(
        context: Context,
        sourceFile: File,
        prefix: String,
    ): Result<File> = runCatching {
        require(sourceFile.exists() && sourceFile.length() in 1L..MAX_AVATAR_BYTES) {
            "avatar_invalid_size"
        }
        val source = ImageDecoder.createSource(sourceFile)
        val bitmap = decodeAndResizeSquare(source)
        writeAvatarBitmap(context, bitmap, prefix)
    }

    fun readAvatarBase64(path: String?): String? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
        if (!file.exists() || file.length() !in 1L..MAX_AVATAR_BYTES) return null
        return runCatching {
            Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
        }.getOrNull()
    }

    fun deleteAvatar(path: String?) {
        MediaStorageHelper.secureDeleteFile(path)
    }

    fun safePrefixForPeer(code: String): String {
        val clean = code.uppercase().replace(Regex("[^A-Z0-9_-]"), "")
        return "peer_${clean.ifEmpty { "unknown" }}"
    }

    fun myAvatarPrefix(): String = "my_avatar"

    private fun decodeAndResizeSquare(source: ImageDecoder.Source): Bitmap {
        val decoded = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.isMutableRequired = false
            val w = info.size.width.coerceAtLeast(1)
            val h = info.size.height.coerceAtLeast(1)
            val maxDim = maxOf(w, h)
            val targetMax = maxOf(TARGET_SIZE_PX, ((TARGET_SIZE_PX.toFloat() / minOf(w, h)) * maxDim).toInt())
            val scale = targetMax.toFloat() / maxDim.toFloat()
            if (scale < 1f) {
                decoder.setTargetSize(
                    (w * scale).toInt().coerceAtLeast(1),
                    (h * scale).toInt().coerceAtLeast(1),
                )
            }
        }
        val side = minOf(decoded.width, decoded.height).coerceAtLeast(1)
        val offsetX = (decoded.width - side) / 2
        val offsetY = (decoded.height - side) / 2
        val cropped = if (offsetX != 0 || offsetY != 0 || decoded.width != side || decoded.height != side) {
            Bitmap.createBitmap(decoded, offsetX, offsetY, side, side)
        } else {
            decoded
        }
        val finalBitmap = if (cropped.width != TARGET_SIZE_PX || cropped.height != TARGET_SIZE_PX) {
            Bitmap.createScaledBitmap(cropped, TARGET_SIZE_PX, TARGET_SIZE_PX, true)
        } else {
            cropped
        }
        if (cropped !== decoded && cropped !== finalBitmap) cropped.recycle()
        if (decoded !== finalBitmap) decoded.recycle()
        return finalBitmap
    }

    private fun writeAvatarBitmap(context: Context, bitmap: Bitmap, prefix: String): File {
        val safePrefix = prefix.replace(Regex("[^A-Za-z0-9_-]"), "_").ifEmpty { "avatar" }
        val file = File(avatarsDir(context), "${safePrefix}_${System.currentTimeMillis()}.jpg")
        try {
            val outBytes = ByteArrayOutputStream().use { baos ->
                check(bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, baos)) {
                    "avatar_compress_failed"
                }
                baos.toByteArray()
            }
            file.outputStream().use { out ->
                out.write(outBytes)
                out.flush()
            }
            return file
        } finally {
            bitmap.recycle()
        }
    }
}
