package com.nendo.argosy.data.moonlight

import android.content.Context
import androidx.core.content.edit
import com.nendo.argosy.data.model.moonlight.HomeAssistantConnection
import com.nendo.argosy.data.model.moonlight.MoonlightHost
import com.nendo.argosy.data.model.moonlight.MoonlightHostList
import com.squareup.moshi.Moshi
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The remembered PCs, their game shortcuts and the Home Assistant connection that wakes them, kept
 * per device and never in settings backups, since the connection holds an access token.
 */
@Singleton
class MoonlightHostStore @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val adapter by lazy { Moshi.Builder().build().adapter(MoonlightHostList::class.java) }

    suspend fun read(): List<MoonlightHost> = withContext(Dispatchers.IO) {
        val stored = preferences().getString(KEY_HOSTS, null) ?: return@withContext emptyList()
        runCatching { adapter.fromJson(stored)?.hosts }.getOrNull().orEmpty()
    }

    suspend fun write(hosts: List<MoonlightHost>) = withContext(Dispatchers.IO) {
        preferences().edit(commit = true) { putString(KEY_HOSTS, adapter.toJson(MoonlightHostList(hosts))) }
    }

    suspend fun readHomeAssistant(): HomeAssistantConnection? = withContext(Dispatchers.IO) {
        val prefs = preferences()
        val url = prefs.getString(KEY_HA_URL, null)
        val token = prefs.getString(KEY_HA_TOKEN, null)
        if (url.isNullOrBlank() || token.isNullOrBlank()) null else HomeAssistantConnection(url, token)
    }

    suspend fun writeHomeAssistant(connection: HomeAssistantConnection) = withContext(Dispatchers.IO) {
        preferences().edit(commit = true) {
            putString(KEY_HA_URL, connection.url)
            putString(KEY_HA_TOKEN, connection.token)
        }
    }

    private fun preferences() = context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    private companion object {
        const val FILE_NAME = "moonlight_hosts"
        const val KEY_HOSTS = "hosts"
        const val KEY_HA_URL = "home_assistant_url"
        const val KEY_HA_TOKEN = "home_assistant_token"
    }
}
