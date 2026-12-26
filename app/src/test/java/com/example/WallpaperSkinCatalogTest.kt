package com.example

import com.example.model.WallpaperSkinCatalog
import com.example.model.WallpaperSkinType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperSkinCatalogTest {

    @Test
    fun catalog_containsDefaultDrawableLiveAndCustomSkins() {
        val skins = WallpaperSkinCatalog.BuiltInSkins
        assertEquals(6, skins.size)
        assertEquals(WallpaperSkinCatalog.DEFAULT_SKIN_ID, skins.first().id)
        assertTrue(skins.any { it.type == WallpaperSkinType.DRAWABLE && it.drawableResName == "img_skin_emerald_matrix" })
        assertTrue(skins.any { it.type == WallpaperSkinType.DRAWABLE && it.drawableResName == "img_skin_cyber_telemetry" })
        assertTrue(skins.any { it.type == WallpaperSkinType.DRAWABLE && it.drawableResName == "img_skin_forged_carbon" })
        assertTrue(skins.any { it.type == WallpaperSkinType.LIVE_RING_OF_LIGHT })
        assertTrue(skins.any { it.id == WallpaperSkinCatalog.CUSTOM_PHOTO_SKIN_ID && it.type == WallpaperSkinType.CUSTOM_PHOTO })
    }

    @Test
    fun findById_returnsMatchingOrFallsBackToDefault() {
        val emerald = WallpaperSkinCatalog.findById("emerald_nexus")
        assertNotNull(emerald)
        assertEquals("Emerald Nexus", emerald.name)

        val unknown = WallpaperSkinCatalog.findById("non_existent_skin")
        assertEquals(WallpaperSkinCatalog.DEFAULT_SKIN_ID, unknown.id)
    }
}
