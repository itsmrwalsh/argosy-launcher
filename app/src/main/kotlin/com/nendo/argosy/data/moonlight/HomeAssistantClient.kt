package com.nendo.argosy.data.moonlight

import com.nendo.argosy.data.model.moonlight.HomeAssistantConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Asks Home Assistant to run the service that switches an entity on.
 */
@Singleton
class HomeAssistantClient @Inject constructor() {
    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Presses, triggers or turns on [entityId]. False when Home Assistant cannot be reached or refuses.
     */
    suspend fun activate(connection: HomeAssistantConnection, entityId: String): Boolean =
        withContext(Dispatchers.IO) {
            val url = HomeAssistantServices.serviceUrl(connection.url, entityId) ?: return@withContext false
            val body = JSONObject().put("entity_id", entityId.trim()).toString()
                .toRequestBody(JSON_MEDIA_TYPE.toMediaType())
            val request = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer ${connection.token.trim()}")
                .post(body)
                .build()
            try {
                client.newCall(request).execute().use { it.isSuccessful }
            } catch (_: IOException) {
                false
            }
        }

    private companion object {
        const val CONNECT_TIMEOUT_SECONDS = 4L
        const val CALL_TIMEOUT_SECONDS = 10L
        const val JSON_MEDIA_TYPE = "application/json"
    }
}

object HomeAssistantServices {
    private val ENTITY_ID = Regex("^[a-z_]+\\.[a-z0-9_]+$")
    private val EXPLICIT_PORT = Regex("^[^/]+:\\d+")

    /**
     * The service that switches on an entity of [domain]: press for buttons, trigger for
     * automations, turn_on for everything else.
     */
    fun serviceFor(domain: String): String = when (domain) {
        "button", "input_button" -> "press"
        "automation" -> "trigger"
        else -> "turn_on"
    }

    /**
     * Home Assistant's address with a scheme and no trailing slash, or null when [raw] is not one.
     * A bare host or IP gets http and port 8123, Home Assistant's default.
     */
    fun normaliseUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val hasScheme = "://" in trimmed
        val parsed = (if (hasScheme) trimmed else "http://$trimmed").toHttpUrlOrNull() ?: return null
        val keepsPort = hasScheme || EXPLICIT_PORT.containsMatchIn(trimmed)
        return parsed.newBuilder()
            .port(if (keepsPort) parsed.port else DEFAULT_PORT)
            .query(null)
            .fragment(null)
            .build()
            .toString()
            .trimEnd('/')
    }

    fun isEntityId(raw: String): Boolean = ENTITY_ID.matches(raw.trim())

    fun serviceUrl(baseUrl: String, entityId: String): HttpUrl? {
        val entity = entityId.trim()
        if (!isEntityId(entity)) return null
        val domain = entity.substringBefore('.')
        val base = normaliseUrl(baseUrl)?.toHttpUrlOrNull() ?: return null
        return base.newBuilder()
            .addPathSegment("api")
            .addPathSegment("services")
            .addPathSegment(domain)
            .addPathSegment(serviceFor(domain))
            .build()
    }

    private const val DEFAULT_PORT = 8123
}
