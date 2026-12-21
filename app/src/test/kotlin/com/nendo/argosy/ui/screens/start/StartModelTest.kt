package com.nendo.argosy.ui.screens.start

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StartModelTest {

    private val youtube = "com.google.android.youtube"
    private val browser = "com.phlox.tvwebbrowser"
    private val netflix = "com.netflix.mediaclient"

    private fun app(pkg: String) = StartTile.App(pkg, pkg)

    @Test
    fun `an untouched row pins the installed suggestions in suggestion order`() {
        val installed = setOf(browser, youtube, "com.example.game")

        assertEquals(listOf(youtube, browser), StartApps.resolve(null, installed))
    }

    @Test
    fun `a saved row is kept as the player left it, minus uninstalled apps`() {
        val installed = setOf(browser, youtube)

        assertEquals(listOf(browser, youtube), StartApps.resolve(listOf(browser, netflix, youtube), installed))
    }

    @Test
    fun `a row the player emptied stays empty`() {
        assertEquals(emptyList<String>(), StartApps.resolve(emptyList(), setOf(youtube)))
    }

    @Test
    fun `the picker leaves out pinned apps and the launcher itself, sorted by name`() {
        val installed = listOf(
            StartPickerApp("b.pkg", "banana"),
            StartPickerApp(youtube, "YouTube"),
            StartPickerApp("self", "Argosy"),
            StartPickerApp("a.pkg", "Apple")
        )

        assertEquals(
            listOf("a.pkg", "b.pkg"),
            StartApps.pickable(installed, pinned = listOf(youtube), ownPackage = "self").map { it.packageName }
        )
    }

    @Test
    fun `moving an app stops at the ends of the row`() {
        val row = listOf("a", "b", "c")

        assertEquals(listOf("b", "a", "c"), StartApps.move(row, "b", -1))
        assertEquals(row, StartApps.move(row, "a", -1))
        assertEquals(row, StartApps.move(row, "c", 1))
        assertEquals(row, StartApps.move(row, "missing", 1))
    }

    @Test
    fun `the app row ends with add and, when installed, the store`() {
        assertEquals(listOf(app(youtube), StartTile.AddApp, StartTile.Store), startRows(listOf(app(youtube)), true)[1])
        assertEquals(listOf(StartTile.AddApp), startRows(emptyList(), false)[1])
    }

    @Test
    fun `focus does not wrap sideways`() {
        val rows = startRows(listOf(app(youtube)), false)

        assertNull(startFocusStep(rows, StartFocus(0, 0), 0, -1))
        assertNull(startFocusStep(rows, StartFocus(0, 2), 0, 1))
        assertEquals(StartFocus(0, 1), startFocusStep(rows, StartFocus(0, 0), 0, 1))
    }

    @Test
    fun `moving down to a shorter row lands on its last tile`() {
        val rows = startRows(listOf(app(youtube)), false)

        assertEquals(StartFocus(1, 1), startFocusStep(rows, StartFocus(0, 2), 1, 0))
        assertEquals(StartFocus(0, 0), startFocusStep(rows, StartFocus(1, 0), -1, 0))
        assertNull(startFocusStep(rows, StartFocus(1, 0), 1, 0))
    }

    @Test
    fun `focus is pulled back in when the row shrinks`() {
        val rows = startRows(emptyList(), false)

        assertEquals(StartFocus(1, 0), clampFocus(rows, StartFocus(1, 4)))
    }
}
