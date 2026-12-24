package com.headsup.app.source

import com.headsup.app.data.Secrets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Site addresses. Only the debug build can change them, to point at a test server. */
data class Endpoints(val ubLearns: HttpUrl, val topHat: HttpUrl) {
    companion object {
        val LIVE = Endpoints("https://ublearns.buffalo.edu/".toHttpUrl(), "https://app.tophat.com/".toHttpUrl())
    }
}

class SignInNeededException : Exception()
class FormatException(message: String, cause: Throwable? = null) : Exception(message, cause)
class ServerException(val code: Int) : Exception("HTTP $code")

/** Keeps one site's session as "name=value" pairs and records any refreshed values. */
class SessionJar(private val secrets: Secrets, private val name: String, private val host: String) : CookieJar {
    private var pairs: Map<String, String> = decode(secrets.get(name).orEmpty())

    @Synchronized override fun loadForRequest(url: HttpUrl): List<Cookie> {
        if (url.host != host) return emptyList()
        return pairs.map { (k, v) -> Cookie.Builder().name(k).value(v).hostOnlyDomain(host).build() }
    }

    @Synchronized override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        // Signing out clears the stored value; a late reply must not bring it back.
        if (url.host != host || pairs.isEmpty() || secrets.get(name) == null) return
        val now = System.currentTimeMillis()
        val next = pairs.toMutableMap()
        for (c in cookies) if (c.expiresAt <= now || c.value.isEmpty()) next.remove(c.name) else next[c.name] = c.value
        if (next != pairs) {
            pairs = next
            secrets.set(name, encode(next))
        }
    }

    val isEmpty @Synchronized get() = pairs.isEmpty()

    companion object {
        fun decode(header: String): Map<String, String> = header.split(";").mapNotNull {
            val eq = it.indexOf('=')
            if (eq <= 0) null else it.substring(0, eq).trim() to it.substring(eq + 1).trim()
        }.filter { (k, v) -> k.isNotEmpty() && (k + v).all { c -> c in ' '..'~' && c != ';' } }.toMap()

        fun encode(pairs: Map<String, String>) = pairs.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }
}

class Http(private val userAgent: String, jar: CookieJar = CookieJar.NO_COOKIES) {
    // Redirects are not followed: on both sites they mean "sign in", and cookies must not travel elsewhere.
    private val client = OkHttpClient.Builder()
        .cookieJar(jar).followRedirects(false).followSslRedirects(false)
        .connectTimeout(20, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).callTimeout(60, TimeUnit.SECONDS)
        .build()

    data class Reply(val code: Int, val body: String)

    suspend fun get(url: HttpUrl): Reply = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).header("User-Agent", userAgent).header("Accept", "application/json, text/calendar, */*").build()
        client.newCall(request).execute().use { response ->
            // A cap, so a broken page cannot exhaust memory.
            val source = response.body.source()
            if (source.request(MAX_BYTES + 1)) throw FormatException("Response too large")
            Reply(response.code, source.readUtf8())
        }
    }

    /** Parsed JSON, or null if the site refuses this one resource. */
    suspend fun json(url: HttpUrl, optional: Boolean = false): JsonElement? {
        val reply = get(url)
        return when (reply.code) {
            200 -> try {
                Json.parseToJsonElement(reply.body)
            } catch (e: Exception) {
                if (reply.body.trimStart().startsWith("<")) throw SignInNeededException()
                throw FormatException("Not valid JSON", e)
            }
            in 300..399, 401 -> throw SignInNeededException()
            403, 404 -> if (optional) null else if (reply.code == 403) throw SignInNeededException() else throw FormatException("Page not found")
            else -> throw ServerException(reply.code)
        }
    }

    private companion object { const val MAX_BYTES = 20L * 1024 * 1024 }
}

// Small, forgiving JSON readers: a missing optional field is null, a missing structure is an error.
internal fun JsonElement?.obj(): JsonObject = this as? JsonObject ?: throw FormatException("Expected an object")
internal fun JsonElement?.arr(): JsonArray = this as? JsonArray ?: throw FormatException("Expected a list")
internal operator fun JsonElement?.get(key: String): JsonElement? = (this as? JsonObject)?.get(key)?.takeIf { it !is JsonNull }
internal fun JsonElement?.str(): String? = (this as? JsonPrimitive)?.contentOrNull
internal fun JsonElement?.bool(): Boolean? = (this as? JsonPrimitive)?.booleanOrNull
internal fun JsonElement?.needStr(what: String): String = str()?.takeIf { it.isNotBlank() } ?: throw FormatException("Missing $what")
internal fun JsonElement?.time(): Long? = str()?.let { s ->
    runCatching { java.time.OffsetDateTime.parse(s).toInstant().toEpochMilli() }.getOrElse { throw FormatException("Unreadable date", it) }
}

internal fun isNetworkProblem(e: Throwable) = e is IOException
