package com.example

import com.example.data.ScenePackRegistry
import com.example.engine3d.WorldGeometry
import com.example.model.EnvironmentPreset
import com.example.model.LightingPreset
import com.example.model.SceneCategory
import com.example.model.SceneFilterMode
import com.example.model.ScenePackEntry
import com.example.model.WeatherPreset
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScenePackRegistryTest {

    @After
    fun tearDown() {
        ScenePackRegistry.clearCustomEntries()
    }

    @Test
    fun `builtin scene pack registry covers all 10 categories with 40 plus unique entries`() {
        val entries = ScenePackRegistry.BUILTIN_ENTRIES
        assertTrue("Expected at least 40 scene entries, found ${entries.size}", entries.size >= 40)

        val uniqueIds = entries.map { it.id }.toSet()
        assertEquals("Duplicate scene IDs detected", entries.size, uniqueIds.size)

        val coveredCategories = entries.map { it.category }.toSet()
        for (cat in SceneCategory.entries) {
            assertTrue("Category ${cat.displayName} has no scenes", cat in coveredCategories)
        }
    }

    @Test
    fun `every registered scene pack builds valid non-empty world geometry`() {
        for (entry in ScenePackRegistry.BUILTIN_ENTRIES) {
            val parts = WorldGeometry.buildEnvironment(entry.basePreset)
            assertTrue("Scene '${entry.id}' base preset produced empty geometry", parts.isNotEmpty())
        }
    }

    @Test
    fun `dynamic register supports expansion beyond 100 scenes`() {
        val initialCount = ScenePackRegistry.allEntries().size
        val needed = (105 - initialCount).coerceAtLeast(1)
        repeat(needed) { idx ->
            ScenePackRegistry.register(
                ScenePackEntry(
                    id = "custom_scene_$idx",
                    name = "Custom World $idx",
                    description = "Dynamically registered scene pack.",
                    category = SceneCategory.SPECIAL,
                    basePreset = EnvironmentPreset.CUSTOM_EMPTY,
                    defaultLighting = LightingPreset.DAY,
                    defaultWeather = WeatherPreset.CLEAR,
                    skyTopHex = "#1E3A8A",
                    horizonHex = "#60A5FA",
                    groundHex = "#334155",
                    accentHex = "#38BDF8",
                    isBuiltin = false
                )
            )
        }
        assertTrue(ScenePackRegistry.allEntries().size >= 105)
        assertNotNull(ScenePackRegistry.findById("custom_scene_0"))
    }

    @Test
    fun `search category favorites and recent filters work accurately`() {
        val cricket = ScenePackRegistry.filter(
            query = "cricket",
            selectedCategory = null,
            filterMode = SceneFilterMode.ALL,
            favoriteIds = emptySet(),
            recentIds = emptyList()
        )
        assertTrue(cricket.any { it.id == "cricket_stadium" })

        val favs = ScenePackRegistry.filter(
            query = "",
            selectedCategory = null,
            filterMode = SceneFilterMode.FAVORITES,
            favoriteIds = setOf("indian_village", "spaceship_bridge"),
            recentIds = emptyList()
        )
        assertEquals(2, favs.size)

        val recent = ScenePackRegistry.filter(
            query = "",
            selectedCategory = SceneCategory.TRANSPORTATION,
            filterMode = SceneFilterMode.RECENT,
            favoriteIds = emptySet(),
            recentIds = listOf("metro_station", "indian_village")
        )
        assertEquals(listOf("metro_station"), recent.map { it.id })
    }

    @Test
    fun `all required weather presets are available`() {
        val names = WeatherPreset.entries.toSet()
        assertTrue(WeatherPreset.CLEAR in names)
        assertTrue(WeatherPreset.CLOUDY in names)
        assertTrue(WeatherPreset.RAIN in names)
        assertTrue(WeatherPreset.SNOW in names)
        assertTrue(WeatherPreset.FOG in names)
    }
}
