// app/src/main/java/com/example/core/network/BlobTransferClient.kt
package com.example.core.network

import android.content.Context
import com.example.core.crypto.SecureIdentityStore
import com.example.core.model.BlobUploadResponse
import com.example.core.model.DownloadedBlob
import com.squareup.moshi.Moshi
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

/**
 * Handles raw binary encrypted blob uploads and downloads against RelayServer v1.1.0.
 *
 * - POST /blobs uses raw application/octet-stream (NOT multipart/form-data) with
 *   headers X-Recipient and X-Blob-Kind (file|voice).
 * - Reports exact streaming byte upload progress for chat donut indicators.
 * - GET /blobs/{id} streams ciphertext straight to local storage BEFORE returning,
 *   because the server deletes each blob immediately after download completes.
 */
@Singleton
class BlobTransferClient @Inject constructor(
    @ApplicationContext private val context: Context,
    @Named("blob") private val okHttpClient: OkHttpClient,
    private val identityStore: SecureIdentityStore,
    private val moshi: Moshi,
) {
    private val uploadAdapter by lazy { moshi.adapter(BlobUploadResponse::class.java) }
    private val encryptedBlobDir: File by lazy {
        File(context.filesDir, BLOB_DIR_NAME).apply { mkdirs() }
    }

    suspend fun uploadEncryptedBlob(
        recipientCode: String,
        kind: BlobKind,
        encryptedBytes: ByteArray,
        onProgress: ((bytesWritten: Long, totalBytes: Long) -> Unit)? = null,
    ): ApiResult<BlobUploadResponse> = withContext(Dispatchers.IO) {
        val baseUrl = ServerUrlValidator.normalizeHttpsBaseUrl(identityStore.getServerBaseUrl())
            ?: return@withContext ApiResult.HttpError(400, "invalid_server_url")
        val token = identityStore.currentAuthToken()
            ?: return@withContext ApiResult.HttpError(401, "missing_auth_token")

        val totalBytes = encryptedBytes.size.toLong()
        onProgress?.invoke(0L, totalBytes)

        val streamingBody = object : RequestBody() {
            override fun contentType(): MediaType = OCTET_STREAM
            override fun contentLength(): Long = totalBytes

            override fun writeTo(sink: BufferedSink) {
                var offset = 0
                while (offset < encryptedBytes.size) {
                    val chunkSize = minOf(UPLOAD_CHUNK_SIZE, encryptedBytes.size - offset)
                    sink.write(encryptedBytes, offset, chunkSize)
                    sink.flush()
                    offset += chunkSize
                    onProgress?.invoke(offset.toLong(), totalBytes)
                }
            }
        }

        val request = Request.Builder()
            .url("$baseUrl/blobs")
            .header("Authorization", "Bearer $token")
            .header("X-Recipient", recipientCode)
            .header("X-Blob-Kind", kind.wireValue)
            .post(streamingBody)
            .build()

        try {
            okHttpClient.newCall(request).execute().use { response ->
                val rawBody = response.body?.string()
                if (response.isSuccessful && !rawBody.isNullOrBlank()) {
                    onProgress?.invoke(totalBytes, totalBytes)
                    val parsed = uploadAdapter.fromJson(rawBody)
                        ?: return@withContext ApiResult.HttpError(response.code, "invalid_blob_response")
                    ApiResult.Success(parsed, response.code)
                } else {
                    val err = parseErrorCode(moshi, rawBody) ?: "http_${response.code}"
                    ApiResult.HttpError(response.code, err)
                }
            }
        } catch (io: IOException) {
            ApiResult.NetworkError(io)
        } catch (t: Throwable) {
            ApiResult.NetworkError(t)
        }
    }

    suspend fun uploadEncryptedBlobFile(
        recipientCode: String,
        kind: BlobKind,
        encryptedFile: File,
        onProgress: ((bytesWritten: Long, totalBytes: Long) -> Unit)? = null,
    ): ApiResult<BlobUploadResponse> = withContext(Dispatchers.IO) {
        if (!encryptedFile.exists() || encryptedFile.length() <= 0L) {
            return@withContext ApiResult.HttpError(400, "empty_blob")
        }
        val baseUrl = ServerUrlValidator.normalizeHttpsBaseUrl(identityStore.getServerBaseUrl())
            ?: return@withContext ApiResult.HttpError(400, "invalid_server_url")
        val token = identityStore.currentAuthToken()
            ?: return@withContext ApiResult.HttpError(401, "missing_auth_token")

        val totalBytes = encryptedFile.length()
        onProgress?.invoke(0L, totalBytes)

        val streamingBody = object : RequestBody() {
            override fun contentType(): MediaType = OCTET_STREAM
            override fun contentLength(): Long = totalBytes

            override fun writeTo(sink: BufferedSink) {
                val buffer = ByteArray(UPLOAD_CHUNK_SIZE)
                var totalWritten = 0L
                var lastReportMs = 0L
                FileInputStream(encryptedFile).use { input ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        sink.write(buffer, 0, read)
                        totalWritten += read.toLong()
                        val now = System.currentTimeMillis()
                        if (now - lastReportMs >= 80L || totalWritten >= totalBytes) {
                            sink.flush()
                            lastReportMs = now
                            onProgress?.invoke(totalWritten, totalBytes)
                        }
                    }
                    sink.flush()
                }
            }
        }

        val request = Request.Builder()
            .url("$baseUrl/blobs")
            .header("Authorization", "Bearer $token")
            .header("X-Recipient", recipientCode)
            .header("X-Blob-Kind", kind.wireValue)
            .post(streamingBody)
            .build()

        try {
            okHttpClient.newCall(request).execute().use { response ->
                val rawBody = response.body?.string()
                if (response.isSuccessful && !rawBody.isNullOrBlank()) {
                    onProgress?.invoke(totalBytes, totalBytes)
                    val parsed = uploadAdapter.fromJson(rawBody)
                        ?: return@withContext ApiResult.HttpError(response.code, "invalid_blob_response")
                    ApiResult.Success(parsed, response.code)
                } else {
                    val err = parseErrorCode(moshi, rawBody) ?: "http_${response.code}"
                    ApiResult.HttpError(response.code, err)
                }
            }
        } catch (io: IOException) {
            ApiResult.NetworkError(io)
        } catch (t: Throwable) {
            ApiResult.NetworkError(t)
        }
    }

    suspend fun downloadEncryptedBlobToDisk(
        blobId: String,
    ): ApiResult<DownloadedBlob> = withContext(Dispatchers.IO) {
        val safeId = sanitizeBlobId(blobId)
            ?: return@withContext ApiResult.HttpError(400, "invalid_blob_id")
        val baseUrl = ServerUrlValidator.normalizeHttpsBaseUrl(identityStore.getServerBaseUrl())
            ?: return@withContext ApiResult.HttpError(400, "invalid_server_url")
        val token = identityStore.currentAuthToken()
            ?: return@withContext ApiResult.HttpError(401, "missing_auth_token")

        val request = Request.Builder()
            .url("$baseUrl/blobs/$safeId")
            .header("Authorization", "Bearer $token")
            .get()
            .build()

        val tempFile = File(encryptedBlobDir, "${safeId}.part")
        val finalFile = File(encryptedBlobDir, "${safeId}.enc")

        try {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val rawError = response.body?.string()
                    val err = parseErrorCode(moshi, rawError) ?: "http_${response.code}"
                    return@withContext ApiResult.HttpError(response.code, err)
                }
                val body = response.body
                    ?: return@withContext ApiResult.HttpError(response.code, "empty_blob_body")

                body.byteStream().use { input ->
                    tempFile.outputStream().use { output ->
                        input.copyTo(output, bufferSize = STREAM_BUFFER_SIZE)
                    }
                }
                if (finalFile.exists()) finalFile.delete()
                if (!tempFile.renameTo(finalFile)) {
                    tempFile.copyTo(finalFile, overwrite = true)
                    tempFile.delete()
                }
                ApiResult.Success(
                    DownloadedBlob(
                        blobId = safeId,
                        localEncryptedFile = finalFile,
                        kind = response.header("X-Blob-Kind"),
                        senderCode = response.header("X-Blob-Sender"),
                        contentLength = finalFile.length(),
                    ),
                    response.code,
                )
            }
        } catch (io: IOException) {
            tempFile.delete()
            ApiResult.NetworkError(io)
        } catch (t: Throwable) {
            tempFile.delete()
            ApiResult.NetworkError(t)
        }
    }

    private fun sanitizeBlobId(raw: String): String? {
        return try {
            UUID.fromString(raw.trim()).toString()
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    enum class BlobKind(val wireValue: String) {
        FILE("file"),
        VOICE("voice"),
    }

    companion object {
        private const val BLOB_DIR_NAME = "encrypted_blobs"
        private const val STREAM_BUFFER_SIZE = 64 * 1024
        private const val UPLOAD_CHUNK_SIZE = 64 * 1024
        private val OCTET_STREAM = "application/octet-stream".toMediaType()
    }
}
