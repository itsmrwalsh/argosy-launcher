package com.nendo.argosy.ui.screens.moonlight

import com.nendo.argosy.data.model.moonlight.MoonlightHost
import com.nendo.argosy.data.model.moonlight.MoonlightHostStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MoonlightWakeMenuTest {

    private val plain = MoonlightHost("a", "Office", "10.0.0.3", 47989, games = listOf("Steam"))
    private val wakeable = MoonlightHost("b", "Home PC", "10.0.0.2", 47989, wakeEntity = "button.pc_wake")

    @Test
    fun `entries carry whether their PC can be woken`() {
        val entries = moonlightEntries(listOf(plain, wakeable), mapOf("b" to MoonlightHostStatus.OFFLINE))
        assertEquals(listOf(false, false, true), entries.map { it.canWake })
    }

    @Test
    fun `wake shows only for a PC with a wake entity, set up wake for every PC`() {
        val entries = moonlightEntries(listOf(plain, wakeable), emptyMap())
        val plainMenu = MoonlightUiState(entries = entries, focusedIndex = 0).menuItems
        val wakeMenu = MoonlightUiState(entries = entries, focusedIndex = 2).menuItems
        assertFalse(MoonlightMenuItem.WAKE in plainMenu)
        assertTrue(MoonlightMenuItem.SET_UP_WAKE in plainMenu)
        assertTrue(MoonlightMenuItem.WAKE in wakeMenu)
    }

    @Test
    fun `a game shortcut menu stays play and remove`() {
        val entries = moonlightEntries(listOf(plain), emptyMap())
        assertEquals(
            listOf(MoonlightMenuItem.OPEN, MoonlightMenuItem.REMOVE),
            MoonlightUiState(entries = entries, focusedIndex = 1).menuItems
        )
    }
}
