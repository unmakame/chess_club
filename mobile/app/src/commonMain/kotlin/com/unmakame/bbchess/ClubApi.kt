package com.unmakame.bbchess

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.request.forms.FormDataContent
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.Parameters
import io.ktor.http.encodeURLParameter
import kotlinx.serialization.json.*

internal fun encode(value: String) = value.encodeURLParameter()
internal fun JsonObject.string(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull.orEmpty()
internal fun JsonObject.getInt(key: String) = getValue(key).jsonPrimitive.int
internal fun JsonObject.flag(key: String) = getValue(key).jsonPrimitive.boolean
internal fun JsonObject.rows(key: String) = (get(key) as? JsonArray).orEmpty().map { it.jsonObject }
internal fun JsonObject.strings(key: String) = (get(key) as? JsonArray).orEmpty().map { it.jsonPrimitive.content }

internal class ClubApi(private val server: String) {
    private val client = HttpClient {
        followRedirects = false
        install(HttpCookies)
        install(HttpTimeout) {
            connectTimeoutMillis = 8_000
            requestTimeoutMillis = 18_000
        }
    }
    private var csrf = ""

    suspend fun request(path: String, fields: Map<String, String>? = null): JsonObject {
        val response = client.request(server + path) {
            header(HttpHeaders.Accept, "application/vnd.bbchess.mobile+json")
            if (fields != null) {
                method = HttpMethod.Post
                setBody(FormDataContent(Parameters.build {
                    for ((key, value) in fields + ("csrf" to csrf)) append(key, value)
                }))
            }
        }
        val raw = response.bodyAsText()
        val body = runCatching { Json.parseToJsonElement(raw).jsonObject }.getOrNull()
        body?.string("csrf")?.takeIf { it.isNotEmpty() }?.let { csrf = it }
        val status = response.status.value
        if (status !in 200..299 || body == null) {
            error(body?.string("error")?.takeIf { it.isNotBlank() } ?: "Сервер клуба не ответил (HTTP $status).")
        }
        return body
    }

    fun close() = client.close()
}
