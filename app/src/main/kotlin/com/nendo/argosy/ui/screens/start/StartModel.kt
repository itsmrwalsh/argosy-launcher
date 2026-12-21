package com.nendo.argosy.ui.screens.start

enum class StartDestination { RETRO_GAMES, STREAMING, ANDROID_GAMES }

sealed class StartTile {
    data class Destination(val destination: StartDestination) : StartTile()
    data class App(val packageName: String, val label: String) : StartTile()
    data object AddApp : StartTile()
    data object Store : StartTile()
}

data class StartFocus(val row: Int, val column: Int)

data class StartPickerApp(val packageName: String, val label: String)

data class StartPicker(val apps: List<StartPickerApp>, val focusIndex: Int = 0)

data class StartUiState(
    val apps: List<StartTile.App> = emptyList(),
    val hasStore: Boolean = false,
    val focus: StartFocus = StartFocus(0, 0),
    val picker: StartPicker? = null,
    val menuFocusIndex: Int? = null
) {
    val rows: List<List<StartTile>>
        get() = startRows(apps, hasStore)

    val focusedTile: StartTile?
        get() = rows.getOrNull(focus.row)?.getOrNull(focus.column)

    val focusedApp: StartTile.App?
        get() = focusedTile as? StartTile.App
}

enum class StartAppMenuItem { OPEN, MOVE_LEFT, MOVE_RIGHT, REMOVE }

object StartApps {

    /**
     * What a fresh start screen pins: the media and browsing apps a living-room device is usually
     * set up with, in the order they are shown. Only the ones installed appear.
     */
    val SUGGESTED: List<String> = listOf(
        "org.jellyfin.androidtv",
        "org.jellyfin.mobile",
        "com.plexapp.android",
        "com.netflix.mediaclient",
        "com.google.android.youtube",
        "com.google.android.youtube.tv",
        "org.schabi.newpipe",
        "tv.twitch.android.app",
        "com.spotify.music",
        "org.videolan.vlc",
        "com.phlox.tvwebbrowser"
    )

    const val STORE_PACKAGE = "com.android.vending"

    /**
     * The pinned packages to show. A player who has never edited the row gets the installed
     * [SUGGESTED] apps; after that their own list stands, minus anything since uninstalled.
     */
    fun resolve(stored: List<String>?, installed: Set<String>): List<String> =
        (stored ?: SUGGESTED).filter { it in installed }.distinct()

    fun pickable(installed: List<StartPickerApp>, pinned: List<String>, ownPackage: String): List<StartPickerApp> =
        installed
            .filter { it.packageName !in pinned && it.packageName != ownPackage }
            .sortedBy { it.label.lowercase() }

    fun move(pinned: List<String>, packageName: String, delta: Int): List<String> {
        val from = pinned.indexOf(packageName)
        if (from < 0) return pinned
        val to = (from + delta).coerceIn(0, pinned.lastIndex)
        if (to == from) return pinned
        return pinned.toMutableList().apply { add(to, removeAt(from)) }
    }
}

internal fun startRows(apps: List<StartTile.App>, hasStore: Boolean): List<List<StartTile>> = listOf(
    StartDestination.entries.map { StartTile.Destination(it) },
    apps + StartTile.AddApp + listOfNotNull(StartTile.Store.takeIf { hasStore })
)

internal fun startFocusStep(rows: List<List<StartTile>>, focus: StartFocus, rowDelta: Int, columnDelta: Int): StartFocus? {
    val row = focus.row + rowDelta
    val tiles = rows.getOrNull(row)?.takeIf { it.isNotEmpty() } ?: return null
    val column = if (rowDelta == 0) focus.column + columnDelta else focus.column.coerceAtMost(tiles.lastIndex)
    if (column !in tiles.indices) return null
    return StartFocus(row, column)
}

internal fun clampFocus(rows: List<List<StartTile>>, focus: StartFocus): StartFocus {
    val row = focus.row.coerceIn(0, rows.lastIndex)
    return StartFocus(row, focus.column.coerceIn(0, rows[row].lastIndex.coerceAtLeast(0)))
}
