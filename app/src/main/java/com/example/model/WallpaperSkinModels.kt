package com.example.model

enum class WallpaperSkinType {
    GRADIENT,
    DRAWABLE,
    LIVE_RING_OF_LIGHT,
    CUSTOM_PHOTO
}

data class WallpaperSkin(
    val id: String,
    val name: String,
    val subtitle: String,
    val type: WallpaperSkinType,
    val drawableResName: String? = null,
    val accentHex: Long,
    val defaultDim: Float = 0.40f
)

data class WallpaperSkinSettings(
    val skinId: String = WallpaperSkinCatalog.DEFAULT_SKIN_ID,
    val customPhotoPath: String? = null,
    val customPhotoUpdatedAtMs: Long = 0L,
    val wallpaperDim: Float = 0.40f,
    val chassisOpacity: Float = 0.72f,
    val applyAppWide: Boolean = false
)

object WallpaperSkinCatalog {
    const val DEFAULT_SKIN_ID = "obsidian_classic"
    const val CUSTOM_PHOTO_SKIN_ID = "custom_photo"

    val BuiltInSkins: List<WallpaperSkin> = listOf(
        WallpaperSkin(
            id = DEFAULT_SKIN_ID,
            name = "Obsidian Carbon",
            subtitle = "Default matte 360 S finish",
            type = WallpaperSkinType.GRADIENT,
            accentHex = 0xFF9EF01A,
            defaultDim = 0.25f
        ),
        WallpaperSkin(
            id = "emerald_nexus",
            name = "Emerald Nexus",
            subtitle = "Isometric acid-lime circuit board",
            type = WallpaperSkinType.DRAWABLE,
            drawableResName = "img_skin_emerald_matrix",
            accentHex = 0xFF9EF01A,
            defaultDim = 0.42f
        ),
        WallpaperSkin(
            id = "cyber_telemetry",
            name = "Cyber Telemetry",
            subtitle = "Electric cyan holographic HUD mesh",
            type = WallpaperSkinType.DRAWABLE,
            drawableResName = "img_skin_cyber_telemetry",
            accentHex = 0xFF38D4FF,
            defaultDim = 0.42f
        ),
        WallpaperSkin(
            id = "forged_carbon",
            name = "Forged Ember",
            subtitle = "Carbon fiber with warm amber rim",
            type = WallpaperSkinType.DRAWABLE,
            drawableResName = "img_skin_forged_carbon",
            accentHex = 0xFFF5A623,
            defaultDim = 0.40f
        ),
        WallpaperSkin(
            id = "ring_of_light",
            name = "Ring of Light",
            subtitle = "Animated 360 emerald aura glow",
            type = WallpaperSkinType.LIVE_RING_OF_LIGHT,
            accentHex = 0xFF107C10,
            defaultDim = 0.25f
        ),
        WallpaperSkin(
            id = CUSTOM_PHOTO_SKIN_ID,
            name = "Custom Photo",
            subtitle = "Pick any image from device gallery",
            type = WallpaperSkinType.CUSTOM_PHOTO,
            accentHex = 0xFF38D4FF,
            defaultDim = 0.48f
        )
    )

    fun findById(id: String): WallpaperSkin {
        return BuiltInSkins.firstOrNull { it.id == id } ?: BuiltInSkins.first()
    }
}
