package com.inspiredevstudio.simmr.core.data

import com.inspiredevstudio.simmr.core.model.AppConstants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class BackendApiClient(
    private val apiKey: String,
    private val baseUrl: String = AppConstants.Network.BACKEND_BASE_URL,
) {
    suspend fun get(path: String): JSONObject = request(method = "GET", path = path)

    suspend fun post(path: String, body: JSONObject): JSONObject =
        request(method = "POST", path = path, body = body)

    private suspend fun request(method: String, path: String, body: JSONObject? = null): JSONObject =
        withContext(Dispatchers.IO) {
            if (apiKey.isBlank() || baseUrl.isBlank()) throw BackendApiException.InvalidConfiguration
            val endpoint = "${baseUrl.trimEnd('/')}/${path.trimStart('/')}"
            val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = AppConstants.Network.CONNECT_TIMEOUT_MS
                readTimeout = AppConstants.Network.READ_TIMEOUT_MS
                setRequestProperty("Authorization", "Bearer $apiKey")
                setRequestProperty("Accept", "application/json")
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                }
            }
            try {
                body?.let { payload ->
                    connection.outputStream.bufferedWriter().use { it.write(payload.toString()) }
                }
                val status = connection.responseCode
                val responseBody = (if (status in 200..299) connection.inputStream else connection.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (status !in 200..299) {
                    val error = runCatching { JSONObject(responseBody).getJSONObject("error") }.getOrNull()
                    throw BackendApiException.RequestFailed(
                        statusCode = status,
                        code = error?.optString("code")?.takeIf(String::isNotBlank),
                        apiMessage = error?.optString("message")?.takeIf(String::isNotBlank),
                    )
                }
                runCatching { JSONObject(responseBody) }
                    .getOrElse { throw BackendApiException.MalformedResponse(it) }
            } catch (error: BackendApiException) {
                throw error
            } catch (error: Exception) {
                throw BackendApiException.Network(error)
            } finally {
                connection.disconnect()
            }
        }
}

sealed class BackendApiException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    data object InvalidConfiguration : BackendApiException("Simmr's recipe service isn't configured correctly.")
    class Network(cause: Throwable) : BackendApiException(
        "Couldn't reach the recipe service. Check your connection and try again.",
        cause,
    )
    class RequestFailed(
        val statusCode: Int,
        val code: String?,
        apiMessage: String?,
    ) : BackendApiException(
        when {
            statusCode == 401 -> "Simmr couldn't authenticate with the recipe service."
            statusCode == 429 || statusCode == 503 || code == "service_busy" ->
                "The recipe service is busy. Please wait a moment and try again."
            else -> apiMessage ?: "Recipe request failed ($statusCode). Please try again."
        },
    )
    class MalformedResponse(cause: Throwable) : BackendApiException(
        "Couldn't read the recipe service response. Please try again.",
        cause,
    )
}
