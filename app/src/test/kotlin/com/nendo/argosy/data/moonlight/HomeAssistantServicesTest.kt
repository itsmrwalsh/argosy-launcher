package com.nendo.argosy.data.moonlight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeAssistantServicesTest {

    @Test
    fun `a bare host gets http and the default port`() {
        assertEquals("http://homeassistant.local:8123", HomeAssistantServices.normaliseUrl("homeassistant.local"))
        assertEquals("http://192.168.1.50:8123", HomeAssistantServices.normaliseUrl(" 192.168.1.50/ "))
    }

    @Test
    fun `an address with a port or scheme keeps them`() {
        assertEquals("http://umbrel.local:8124", HomeAssistantServices.normaliseUrl("umbrel.local:8124"))
        assertEquals("https://ha.example.com", HomeAssistantServices.normaliseUrl("https://ha.example.com/"))
    }

    @Test
    fun `an empty or broken address is refused`() {
        assertNull(HomeAssistantServices.normaliseUrl("  "))
        assertNull(HomeAssistantServices.normaliseUrl("http://"))
    }

    @Test
    fun `buttons are pressed, automations triggered, the rest turned on`() {
        assertEquals("press", HomeAssistantServices.serviceFor("button"))
        assertEquals("press", HomeAssistantServices.serviceFor("input_button"))
        assertEquals("trigger", HomeAssistantServices.serviceFor("automation"))
        assertEquals("turn_on", HomeAssistantServices.serviceFor("switch"))
        assertEquals("turn_on", HomeAssistantServices.serviceFor("script"))
    }

    @Test
    fun `the service url follows the entity's domain`() {
        assertEquals(
            "http://homeassistant.local:8123/api/services/button/press",
            HomeAssistantServices.serviceUrl("homeassistant.local", "button.pc_wake").toString()
        )
        assertEquals(
            "http://10.0.0.2:8123/api/services/switch/turn_on",
            HomeAssistantServices.serviceUrl("10.0.0.2:8123", " switch.home_pc ").toString()
        )
    }

    @Test
    fun `only domain dot object ids are entities`() {
        assertTrue(HomeAssistantServices.isEntityId("button.pc_wake"))
        assertFalse(HomeAssistantServices.isEntityId("pc_wake"))
        assertFalse(HomeAssistantServices.isEntityId("button.PC Wake"))
        assertNull(HomeAssistantServices.serviceUrl("homeassistant.local", "nonsense"))
    }
}
