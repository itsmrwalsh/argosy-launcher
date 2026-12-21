package com.nendo.argosy.data.moonlight

import android.content.Context
import androidx.core.content.edit
import com.nendo.argosy.data.model.moonlight.MoonlightHost
import com.nendo.argosy.data.model.moonlight.MoonlightHostList
import com.squareup.moshi.Moshi
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The remembered PCs and their game shortcuts, kept per device.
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

    private fun preferences() = context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    private companion object {
        const val FILE_NAME = "moonlight_hosts"
        const val KEY_HOSTS = "hosts"
    }
}
