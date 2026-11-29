package com.masalik.yemen.game

import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class HudVisibilityTest {
    @Test fun existingSavesKeepOriginalVisibility() {
        val legacy=Json.decodeFromString(HudCustomizationSettings.serializer(),"""{"showMinimap":false,"rearMirrorEnabled":true}""")
        assertFalse(legacy.shows(HudElementId.MINIMAP))
        assertTrue(legacy.shows(HudElementId.REAR_MIRROR))
        assertTrue(legacy.shows(HudElementId.GAS))
        assertTrue(legacy.shows(HudElementId.STEERING))
        assertTrue(legacy.hiddenHudElements.isEmpty())
    }
    @Test fun elementsCanBeHiddenIndependentlyAndRestored() {
        val hidden=HudCustomizationSettings().withElement(HudElementId.GAS,false)
            .withElement(HudElementId.FPS,false).withElement(HudElementId.HORN,false)
        assertFalse(hidden.shows(HudElementId.GAS))
        assertTrue(hidden.shows(HudElementId.BRAKE))
        assertTrue(hidden.shows(HudElementId.STEERING))
        assertTrue(hidden.shows(HudElementId.CLOCK))
        assertTrue(hidden.withElement(HudElementId.GAS,true).shows(HudElementId.GAS))
        assertFalse(hidden.withElement(HudElementId.GAS,true).shows(HudElementId.FPS))
    }
    @Test fun presetsRetainControlsAndCanRestoreEveryElement() {
        for (preset in listOf(HudVisibilityPreset.ESSENTIAL,HudVisibilityPreset.CINEMATIC)) {
            val settings=HudCustomizationSettings().withVisibilityPreset(preset)
            for (id in listOf(HudElementId.STEERING,HudElementId.GAS,HudElementId.BRAKE,
                HudElementId.SHIFTER,HudElementId.HANDBRAKE,HudElementId.AUTO_DRIVE,HudElementId.MISSION_ACTION)) {
                assertTrue("${preset.name} must retain ${id.name}",settings.shows(id))
            }
            assertFalse(settings.shows(HudElementId.FPS))
            assertFalse(settings.shows(HudElementId.MINIMAP))
            val restored=settings.withVisibilityPreset(HudVisibilityPreset.ALL)
            assertTrue(HudElementId.entries.all { restored.shows(it) })
        }
    }
    @Test fun visibleLayoutPersistsWithLegacyMirrorAndMapOptions() {
        val original=HudCustomizationSettings().withElement(HudElementId.BRAKE,false)
            .withElement(HudElementId.MISSION_INFO,false).withElement(HudElementId.REAR_MIRROR,false)
            .withElement(HudElementId.MINIMAP,false)
        val text=Json.encodeToString(HudCustomizationSettings.serializer(),original)
        val restored=Json.decodeFromString(HudCustomizationSettings.serializer(),text)
        assertEquals(original,restored)
        assertFalse(restored.shows(HudElementId.MINIMAP))
        assertFalse(restored.shows(HudElementId.REAR_MIRROR))
        assertTrue(restored.withElement(HudElementId.MINIMAP,true).shows(HudElementId.MINIMAP))
        assertTrue(restored.shows(HudElementId.MISSION_ACTION))
    }
}
