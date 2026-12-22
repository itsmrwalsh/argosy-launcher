package com.nendo.argosy.data.preferences

import com.nendo.argosy.data.local.dao.PlatformLibretroSettingsDao
import com.nendo.argosy.data.local.entity.PlatformLibretroSettingsEntity
import com.nendo.argosy.libretro.frame.FrameRegistry
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EffectiveLibretroSettingsResolverTest {

    private val preferences: BuiltinEmulatorPreferencesRepository = mockk()
    private val dao: PlatformLibretroSettingsDao = mockk()
    private val frameRegistry: FrameRegistry = mockk(relaxed = true)
    private val resolver = EffectiveLibretroSettingsResolver(preferences, dao, frameRegistry)

    private fun platformFrame(frame: String?) {
        coEvery { dao.getByPlatformId(7L) } returns PlatformLibretroSettingsEntity(platformId = 7L, frame = frame)
    }

    @Test
    fun `a supplied global is used without reading the settings store`() = runTest {
        coEvery { dao.getByPlatformId(7L) } returns null
        val global = BuiltinEmulatorSettings(shader = "Sharp", framesEnabled = false)

        val settings = resolver.getEffectiveSettings(7L, "snes", global)

        assertEquals("Sharp", settings.shader)
        verify(exactly = 0) { preferences.getBuiltinEmulatorSettings() }
    }

    @Test
    fun `without a global the store is read once and gives the same result`() = runTest {
        coEvery { dao.getByPlatformId(7L) } returns null
        val global = BuiltinEmulatorSettings(shader = "Sharp", framesEnabled = false)
        every { preferences.getBuiltinEmulatorSettings() } returns flowOf(global)

        assertEquals(
            resolver.getEffectiveSettings(7L, "snes", global),
            resolver.getEffectiveSettings(7L, "snes")
        )
        verify(exactly = 1) { preferences.getBuiltinEmulatorSettings() }
    }

    @Test
    fun `a frame picked for the platform shows even with the global frame switch off`() = runTest {
        platformFrame("custom_Lights Out Neo Geo")

        val settings = resolver.getEffectiveSettings(7L, "neogeomvs", BuiltinEmulatorSettings(framesEnabled = false))

        assertEquals("custom_Lights Out Neo Geo", settings.frame)
    }

    @Test
    fun `a platform set to no frame shows none with the global frame switch on`() = runTest {
        platformFrame(FrameRegistry.NO_FRAME_ID)

        val settings = resolver.getEffectiveSettings(7L, "neogeomvs", BuiltinEmulatorSettings(framesEnabled = true))

        assertNull(settings.frame)
    }

    @Test
    fun `the global frame switch still decides the automatic frame of an unset platform`() = runTest {
        platformFrame(null)
        every { frameRegistry.getFramesForPlatform("snes") } returns listOf(
            FrameRegistry.FrameEntry("snes_default", "SNES", setOf("snes"), "")
        )

        assertNull(resolver.getEffectiveSettings(7L, "snes", BuiltinEmulatorSettings(framesEnabled = false)).frame)
        assertEquals(
            "snes_default",
            resolver.getEffectiveSettings(7L, "snes", BuiltinEmulatorSettings(framesEnabled = true)).frame
        )
    }
}
