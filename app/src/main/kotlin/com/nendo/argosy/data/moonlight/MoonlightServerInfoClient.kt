package com.nendo.argosy.data.moonlight

import com.nendo.argosy.data.model.moonlight.MoonlightEndpoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MoonlightServerInfoClient @Inject constructor() {
    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
    }

    suspend fun fetch(endpoint: MoonlightEndpoint): MoonlightServerInfo? = withContext(Dispatchers.IO) {
        try {
            val url = HttpUrl.Builder()
                .scheme("http")
                .host(endpoint.address)
                .port(endpoint.port)
                .addPathSegment("serverinfo")
                .addQueryParameter("uniqueid", CLIENT_ID)
                .build()
            client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                if (!response.isSuccessful) return@use null
                MoonlightServerInfoParser.parse(response.peekBody(MAX_REPLY_BYTES).string())
            }
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private companion object {
        const val CONNECT_TIMEOUT_SECONDS = 2L
        const val CALL_TIMEOUT_SECONDS = 4L
        const val MAX_REPLY_BYTES = 65_536L
        const val CLIENT_ID = "0123456789ABCDEF"
    }
}
