package com.nuvio.tv.finder.api

import java.util.Optional
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.CacheControl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * The Finder origin and the device bearer the pairing (#1814) keeps in secure storage. Bound by
 * the pairing; without it the TV plays with no Casa debrid and confirms nothing.
 */
interface FinderDeviceSession {
    val origin: String
    fun deviceToken(): String?
}

/** The Casa's debrid service (`real-debrid`, `torbox`, `alldebrid`, `premiumize`) and key. */
class FinderDebridCredential(val service: String, val key: String) {
    override fun equals(other: Any?) =
        other is FinderDebridCredential && other.service == service && other.key == key
    override fun hashCode() = 31 * service.hashCode() + key.hashCode()
    /** The key never goes into a log line or a crash report. */
    override fun toString() = "FinderDebridCredential(service=$service, key=***)"
}

private val json = Json { ignoreUnknownKeys = true }

/** Reads `GET /api/tv/debrid`: `{debrid: {service, key}}`, or `{debrid: null}` without one. */
fun parseFinderDebrid(body: String): FinderDebridCredential? {
    val debrid = json.parseToJsonElement(body).jsonObject["debrid"] as? JsonObject ?: return null
    val service = debrid["service"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
    val key = debrid["key"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
    return FinderDebridCredential(service, key)
}

/** The few Finder TV API calls playback needs (filmes ADR 0014). */
@Singleton
class FinderTvApi @Inject constructor(
    // No disk cache and no logging: the debrid reply carries the key.
    @Named("directDebrid") private val http: OkHttpClient,
    private val session: Optional<FinderDeviceSession>
) {
    val isPaired: Boolean
        get() = session.isPresent && !session.get().deviceToken().isNullOrBlank()

    /** The Casa's debrid credential, or null without one, unpaired or unreachable. */
    suspend fun debrid(): FinderDebridCredential? =
        call(request("debrid")?.get()?.build())?.let(::parseFinderDebrid)

    /** Marks [film] as the Sessão's Hoje é este; false when the server refused it. */
    suspend fun confirmTonight(sessionId: String, film: String): Boolean {
        val body = buildJsonObject { put("session", sessionId); put("film", film) }.toString()
        return call(request("hoje")?.post(body.toRequestBody(JSON))?.build()) != null
    }

    private fun request(action: String): Request.Builder? {
        val device = session.orElse(null) ?: return null
        val token = device.deviceToken()?.takeIf { it.isNotBlank() } ?: return null
        return Request.Builder()
            .url("${device.origin.trimEnd('/')}/api/tv/$action")
            .header("Authorization", "Bearer $token")
            .cacheControl(CacheControl.FORCE_NETWORK)
    }

    private suspend fun call(request: Request?): String? {
        request ?: return null
        return withContext(Dispatchers.IO) {
            runCatching {
                http.newCall(request).execute().use { response ->
                    if (response.isSuccessful) response.body?.string() else null
                }
            }.getOrNull()
        }
    }

    private companion object {
        val JSON = "application/json".toMediaType()
    }
}
