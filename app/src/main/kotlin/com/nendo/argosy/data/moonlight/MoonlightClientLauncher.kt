package com.nendo.argosy.data.moonlight

import android.content.Context
import android.content.Intent
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Opens an installed Moonlight build, Argosy Stream first. Every build keeps upstream's class
 * names, so any of them takes the same shortcut extras.
 */
@Singleton
class MoonlightClientLauncher @Inject constructor(
    @ApplicationContext private val context: Context
) {
    suspend fun installedClient(): String? = withContext(Dispatchers.IO) {
        CLIENT_PACKAGES.firstOrNull { context.packageManager.getLaunchIntentForPackage(it) != null }
    }

    /**
     * The intent that opens the PC [uuid], or starts [game] on it when one is named.
     */
    fun hostIntent(clientPackage: String, uuid: String, game: String? = null): Intent =
        Intent(Intent.ACTION_MAIN)
            .setClassName(clientPackage, SHORTCUT_ACTIVITY)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(EXTRA_HOST_UUID, uuid)
            .apply { if (game != null) putExtra(EXTRA_APP_NAME, game) }

    fun clientIntent(clientPackage: String): Intent? =
        context.packageManager.getLaunchIntentForPackage(clientPackage)

    private companion object {
        val CLIENT_PACKAGES = listOf(
            "com.nendo.argosy.stream",
            "com.limelight.noir",
            "com.limelight.perf",
            "com.limelight",
            "com.limelight.root"
        )
        const val SHORTCUT_ACTIVITY = "com.limelight.ShortcutTrampoline"
        const val EXTRA_HOST_UUID = "UUID"
        const val EXTRA_APP_NAME = "AppName"
    }
}
