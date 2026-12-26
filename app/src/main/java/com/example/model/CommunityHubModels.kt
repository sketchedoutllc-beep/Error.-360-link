package com.example.model

enum class CommunitySortOption(val label: String) {
    MOST_DOWNLOADED("Most Imported"),
    NEWEST("Newest"),
    MOST_REMAPS("Most Remaps")
}

enum class CommunityOwnershipFilter(val label: String) {
    ALL("All Public"),
    OTHER_PLAYERS("By Other Users"),
    MINE("My Shared")
}

data class CommunityFilterState(
    val query: String = "",
    val genre: String = "All",
    val sortBy: CommunitySortOption = CommunitySortOption.MOST_DOWNLOADED,
    val ownership: CommunityOwnershipFilter = CommunityOwnershipFilter.ALL
)

data class PresetRemapEntry(
    val sourceLabel: String,
    val targetLabel: String,
    val isCustomKeyCode: Boolean
)

object CommunityHubFilterEngine {

    val Genres = listOf(
        "All",
        "Shooter",
        "Racing",
        "Fighting",
        "Retro / Emulation",
        "Accessibility",
        "Custom Game"
    )

    fun filterAndSort(
        presets: List<CommunityPreset>,
        filter: CommunityFilterState,
        currentUserId: String?
    ): List<CommunityPreset> {
        val trimmedQuery = filter.query.trim()
        return presets
            .asSequence()
            .filter { preset ->
                when (filter.ownership) {
                    CommunityOwnershipFilter.ALL -> true
                    CommunityOwnershipFilter.OTHER_PLAYERS ->
                        currentUserId == null || preset.authorUid != currentUserId
                    CommunityOwnershipFilter.MINE ->
                        currentUserId != null && preset.authorUid == currentUserId
                }
            }
            .filter { preset ->
                filter.genre == "All" || preset.gameGenre.equals(filter.genre, ignoreCase = true)
            }
            .filter { preset ->
                if (trimmedQuery.isEmpty()) {
                    true
                } else {
                    preset.name.contains(trimmedQuery, ignoreCase = true) ||
                        preset.authorName.contains(trimmedQuery, ignoreCase = true) ||
                        preset.gameGenre.contains(trimmedQuery, ignoreCase = true) ||
                        preset.description.contains(trimmedQuery, ignoreCase = true) ||
                        preset.curve.contains(trimmedQuery, ignoreCase = true) ||
                        preset.buttonRemap.any { (k, v) ->
                            k.contains(trimmedQuery, ignoreCase = true) ||
                                v.contains(trimmedQuery, ignoreCase = true)
                        } ||
                        preset.customKeyRemap.any { (k, code) ->
                            k.contains(trimmedQuery, ignoreCase = true) ||
                                ControllerProfile.keyLabelForCode(code.toInt())
                                    .contains(trimmedQuery, ignoreCase = true)
                        }
                }
            }
            .sortedWith(
                when (filter.sortBy) {
                    CommunitySortOption.MOST_DOWNLOADED ->
                        compareByDescending<CommunityPreset> { it.downloads }
                            .thenByDescending { it.updatedAt?.toDate()?.time ?: it.createdAt?.toDate()?.time ?: 0L }
                    CommunitySortOption.NEWEST ->
                        compareByDescending<CommunityPreset> {
                            it.updatedAt?.toDate()?.time ?: it.createdAt?.toDate()?.time ?: 0L
                        }.thenByDescending { it.downloads }
                    CommunitySortOption.MOST_REMAPS ->
                        compareByDescending<CommunityPreset> {
                            it.buttonRemap.size + it.customKeyRemap.size + it.turboButtons.size
                        }.thenByDescending { it.downloads }
                }
            )
            .toList()
    }

    fun extractRemapEntries(preset: CommunityPreset): List<PresetRemapEntry> {
        val profile = preset.toControllerProfile()
        val entries = mutableListOf<PresetRemapEntry>()
        profile.buttonRemap.forEach { (src, dst) ->
            entries += PresetRemapEntry(
                sourceLabel = src.shortLabel,
                targetLabel = dst.shortLabel,
                isCustomKeyCode = false
            )
        }
        profile.customKeyRemap.forEach { (src, keyCode) ->
            entries += PresetRemapEntry(
                sourceLabel = src.shortLabel,
                targetLabel = ControllerProfile.keyLabelForCode(keyCode).substringBefore(" ("),
                isCustomKeyCode = true
            )
        }
        return entries
    }

    fun isAlreadyImported(preset: CommunityPreset, savedPresets: List<ControllerProfile>): Boolean {
        val expectedId = "community_${CloudControllerProfile.sanitizeId(preset.id)}"
        return savedPresets.any { it.id == expectedId }
    }
}
