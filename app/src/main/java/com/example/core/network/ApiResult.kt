// app/src/main/java/com/example/core/network/ApiResult.kt
package com.example.core.network

import com.example.core.model.ApiErrorResponse
import com.squareup.moshi.Moshi
import retrofit2.Response
import java.io.IOException

sealed interface ApiResult<out T> {
    data class Success<T>(val data: T, val statusCode: Int) : ApiResult<T>
    data class HttpError(
        val statusCode: Int,
        val errorCode: String,
        val retryAfterSeconds: Long? = null,
    ) : ApiResult<Nothing>
    data class NetworkError(val throwable: Throwable) : ApiResult<Nothing>
}

suspend fun <T> safeApiCall(
    moshi: Moshi,
    block: suspend () -> Response<T>,
): ApiResult<T> {
    return try {
        val response = block()
        if (response.isSuccessful) {
            val body = response.body()
            if (body != null) {
                ApiResult.Success(body, response.code())
            } else {
                ApiResult.HttpError(response.code(), "empty_response")
            }
        } else {
            val rawError = response.errorBody()?.string()
            val errorCode = parseErrorCode(moshi, rawError) ?: "http_${response.code()}"
            val retryAfter = response.headers()["Retry-After"]?.toLongOrNull()
            ApiResult.HttpError(
                statusCode = response.code(),
                errorCode = errorCode,
                retryAfterSeconds = retryAfter,
            )
        }
    } catch (io: IOException) {
        ApiResult.NetworkError(io)
    } catch (t: Throwable) {
        ApiResult.NetworkError(t)
    }
}

fun parseErrorCode(moshi: Moshi, rawJson: String?): String? {
    if (rawJson.isNullOrBlank()) return null
    return runCatching {
        moshi.adapter(ApiErrorResponse::class.java).fromJson(rawJson)?.error
    }.getOrNull()
}
