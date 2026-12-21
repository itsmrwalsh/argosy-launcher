package com.nendo.argosy.data.moonlight

import com.nendo.argosy.data.model.moonlight.MoonlightEndpoint
import com.nendo.argosy.data.model.moonlight.MoonlightHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoonlightHostsTest {

    private val desktop = MoonlightHost("uuid-1", "Desktop", "192.168.1.10", 47989, listOf("Hades"))

    @Test
    fun `a server info reply gives the id Moonlight stores the PC under`() {
        val info = MoonlightServerInfoParser.parse(
            "<root status_code=\"200\"><hostname>Tom &amp; Jo</hostname><uniqueid>uuid-1</uniqueid>" +
                "<state>SUNSHINE_SERVER_BUSY</state></root>"
        )

        assertEquals(MoonlightServerInfo("uuid-1", "Tom & Jo", isStreaming = true), info)
    }

    @Test
    fun `an idle host is not streaming and a reply without an id is refused`() {
        val idle = MoonlightServerInfoParser.parse("<uniqueid>a</uniqueid><state>SUNSHINE_SERVER_FREE</state>")

        assertFalse(idle!!.isStreaming)
        assertNull(MoonlightServerInfoParser.parse("<html>Router login</html>"))
    }

    @Test
    fun `typed addresses accept names ports and IPv6`() {
        assertEquals(MoonlightEndpoint("pc.local", 47989), MoonlightAddress.parse(" pc.local "))
        assertEquals(MoonlightEndpoint("192.168.1.10", 48000), MoonlightAddress.parse("http://192.168.1.10:48000/"))
        assertEquals(MoonlightEndpoint("fd00::5", 47989), MoonlightAddress.parse("fd00::5"))
        assertEquals(MoonlightEndpoint("fd00::5", 48000), MoonlightAddress.parse("[fd00::5]:48000"))
    }

    @Test
    fun `unusable addresses are refused`() {
        listOf("", "pc:0", "pc:99999", "pc:abc", "my pc", "host/path", "[]").forEach {
            assertNull(it, MoonlightAddress.parse(it))
        }
    }

    @Test
    fun `a PC that changed address keeps its place and its shortcuts`() {
        val other = desktop.copy(uuid = "uuid-2", games = emptyList())
        val merged = MoonlightHosts.merge(
            listOf(desktop, other),
            MoonlightServerInfo("uuid-1", "Desktop", isStreaming = false),
            MoonlightEndpoint("192.168.1.77", 47989)
        )

        assertEquals(listOf(desktop.copy(address = "192.168.1.77"), other), merged)
    }

    @Test
    fun `a shortcut is added once per PC`() {
        val hosts = MoonlightHosts.addGame(listOf(desktop), "uuid-1", " hades ")

        assertEquals(listOf(desktop), hosts)
        assertTrue("Celeste" in MoonlightHosts.addGame(hosts, "uuid-1", "Celeste").single().games)
    }
}
