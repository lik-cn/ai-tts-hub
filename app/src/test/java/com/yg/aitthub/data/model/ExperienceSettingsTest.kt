package com.yg.aitthub.data.model

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ExperienceSettingsTest {
    @Test
    fun legacyThemeMapsWithoutMutatingPersistedState() {
        val legacy = AppState(themeStyle = AppThemeStyle.APPLE)

        assertEquals(VisualStyle.NEUMORPHISM, legacy.effectiveExperience().visualStyle)
        assertEquals(Appearance.LIGHT, legacy.effectiveExperience().appearance)
        assertNull(legacy.experience)
        assertEquals(AppThemeStyle.APPLE, legacy.themeStyle)
    }

    @Test
    fun appearanceAndVisualStyleAreIndependent() {
        val combinations = VisualStyle.entries.flatMap { style ->
            Appearance.entries.map { appearance -> ExperienceSettings(style, appearance) }
        }

        assertEquals(6, combinations.size)
        assertEquals(6, combinations.toSet().size)
        assertEquals(VisualStyle.GLASS, ExperienceSettings(VisualStyle.GLASS, Appearance.DARK).visualStyle)
        assertEquals(Appearance.DARK, ExperienceSettings(VisualStyle.NEUMORPHISM, Appearance.DARK).appearance)
    }

    @Test
    fun systemAppearanceFollowsProvidedSystemState() {
        val system = ExperienceSettings(appearance = Appearance.SYSTEM)

        assertFalse(system.isDark(systemDark = false))
        assertEquals(true, system.isDark(systemDark = true))
        assertFalse(ExperienceSettings(appearance = Appearance.LIGHT).isDark(systemDark = true))
        assertEquals(true, ExperienceSettings(appearance = Appearance.DARK).isDark(systemDark = false))
    }

    @Test
    fun allLayoutAndCoverCombinationsRemainSelectable() {
        val combinations = PlayerLayout.entries.flatMap { layout ->
            CoverMode.entries.map { cover -> PlayerExperience(layout = layout, coverMode = cover) }
        }

        assertEquals(16, combinations.size)
        assertEquals(16, combinations.toSet().size)
    }

    @Test
    fun oldStateJsonLoadsWithNewExperienceDefaults() {
        val legacyJson = """{"themeStyle":"DARK","version":2}"""
        val decoded = Json { ignoreUnknownKeys = true }.decodeFromString(AppState.serializer(), legacyJson)

        assertNull(decoded.experience)
        assertEquals(AppThemeStyle.DARK, decoded.themeStyle)
        assertEquals(VisualStyle.NEUMORPHISM, decoded.effectiveExperience().visualStyle)
        assertEquals(Appearance.DARK, decoded.effectiveExperience().appearance)
        assertNotNull(decoded.playerExperience)
    }
}
