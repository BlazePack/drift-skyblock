package dev.drift.util

import dev.drift.core.ModConstants
import org.slf4j.LoggerFactory
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

object HttpFetch {
    private val log = LoggerFactory.getLogger("${ModConstants.MOD_ID}-http")
    private val client = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(15))
        .build()

    data class Response(val statusCode: Int, val body: String)

    fun get(url: String, timeoutSeconds: Long = 30): String? =
        getResult(url, timeoutSeconds)?.takeIf { it.statusCode in 200..299 }?.body

    fun getResult(url: String, timeoutSeconds: Long = 30): Response? =
        requestResult("GET", url, null, emptyMap(), timeoutSeconds)

    fun post(
        url: String,
        body: String,
        headers: Map<String, String> = emptyMap(),
        timeoutSeconds: Long = 90,
    ): String? = postResult(url, body, headers, timeoutSeconds)?.takeIf { it.statusCode in 200..299 }?.body

    fun postResult(
        url: String,
        body: String,
        headers: Map<String, String> = emptyMap(),
        timeoutSeconds: Long = 90,
    ): Response? = requestResult("POST", url, body, headers, timeoutSeconds)

    private fun requestResult(
        method: String,
        url: String,
        body: String?,
        headers: Map<String, String>,
        timeoutSeconds: Long,
    ): Response? {
        return try {
            val builder = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .header("User-Agent", "${ModConstants.MOD_NAME}/${ModConstants.VERSION}")
                .header("Content-Type", "application/json")
            for ((k, v) in headers) builder.header(k, v)
            val request = when (method) {
                "POST" -> builder.POST(HttpRequest.BodyPublishers.ofString(body ?: "")).build()
                else -> builder.GET().build()
            }
            val response = client.send(request, HttpResponse.BodyHandlers.ofString())
            if (response.statusCode() !in 200..299) {
                val snippet = response.body()?.take(400).orEmpty()
                log.warn("HTTP {} for {} — {}", response.statusCode(), url, snippet)
            }
            Response(response.statusCode(), response.body().orEmpty())
        } catch (e: Exception) {
            log.warn("Failed to fetch {}", url, e)
            null
        }
    }
}
