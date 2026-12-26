package com.example

import com.example.model.CommunityFilterState
import com.example.model.CommunityHubFilterEngine
import com.example.model.CommunityOwnershipFilter
import com.example.model.CommunityPreset
import com.example.model.CommunitySortOption
import com.example.model.ResponseCurve
import com.google.firebase.Timestamp
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommunityHubFilterEngineTest {

    private val samplePresets = listOf(
        CommunityPreset(
            id = "preset_halo",
            authorUid = "uid_other_1",
            authorName = "SpartanPro",
            name = "Halo Bumper Jumper",
            gameGenre = "Shooter",
            description = "Zero drift sniper setup with LB jump",
            deadzone = 0.05,
            curve = ResponseCurve.PRECISION.name,
            buttonRemap = mapOf("LB" to "A", "A" to "LB"),
            downloads = 140L,
            updatedAt = Timestamp(Date(2_000L))
        ),
        CommunityPreset(
            id = "preset_retro",
            authorUid = "uid_me",
            authorName = "LocalHero",
            name = "RetroArch Arcade",
            gameGenre = "Retro / Emulation",
            description = "Keyboard SPACE & ENTER bindings",
            deadzone = 0.12,
            curve = ResponseCurve.LINEAR.name,
            customKeyRemap = mapOf("A" to 62L, "START" to 66L, "B" to 67L),
            turboButtons = listOf("X"),
            downloads = 25L,
            updatedAt = Timestamp(Date(9_000L))
        ),
        CommunityPreset(
            id = "preset_drift",
            authorUid = "uid_other_2",
            authorName = "ApexDrifter",
            name = "Forza Precision",
            gameGenre = "Racing",
            description = "Linear steering curve with gentle deadzone",
            deadzone = 0.04,
            curve = ResponseCurve.AGGRESSIVE.name,
            buttonRemap = mapOf("RB" to "X"),
            downloads = 310L,
            updatedAt = Timestamp(Date(5_000L))
        )
    )

    @Test
    fun ownershipFilter_separatesOtherPlayersAndMine() {
        val otherOnly = CommunityHubFilterEngine.filterAndSort(
            presets = samplePresets,
            filter = CommunityFilterState(ownership = CommunityOwnershipFilter.OTHER_PLAYERS),
            currentUserId = "uid_me"
        )
        assertEquals(listOf("preset_drift", "preset_halo"), otherOnly.map { it.id })

        val mineOnly = CommunityHubFilterEngine.filterAndSort(
            presets = samplePresets,
            filter = CommunityFilterState(ownership = CommunityOwnershipFilter.MINE),
            currentUserId = "uid_me"
        )
        assertEquals(listOf("preset_retro"), mineOnly.map { it.id })
    }

    @Test
    fun genreAndSearchQuery_matchButtonRemapAndCustomKeycodeLabels() {
        val shooterOnly = CommunityHubFilterEngine.filterAndSort(
            presets = samplePresets,
            filter = CommunityFilterState(genre = "Shooter"),
            currentUserId = "uid_me"
        )
        assertEquals(listOf("preset_halo"), shooterOnly.map { it.id })

        val searchByCustomKey = CommunityHubFilterEngine.filterAndSort(
            presets = samplePresets,
            filter = CommunityFilterState(query = "ENTER"),
            currentUserId = "uid_me"
        )
        assertEquals(listOf("preset_retro"), searchByCustomKey.map { it.id })

        val searchByCurve = CommunityHubFilterEngine.filterAndSort(
            presets = samplePresets,
            filter = CommunityFilterState(query = "AGGRESSIVE"),
            currentUserId = "uid_me"
        )
        assertEquals(listOf("preset_drift"), searchByCurve.map { it.id })
    }

    @Test
    fun sortOptions_orderByDownloadsNewestAndMostRemaps() {
        val byDownloads = CommunityHubFilterEngine.filterAndSort(
            presets = samplePresets,
            filter = CommunityFilterState(sortBy = CommunitySortOption.MOST_DOWNLOADED),
            currentUserId = "uid_me"
        )
        assertEquals(listOf("preset_drift", "preset_halo", "preset_retro"), byDownloads.map { it.id })

        val byNewest = CommunityHubFilterEngine.filterAndSort(
            presets = samplePresets,
            filter = CommunityFilterState(sortBy = CommunitySortOption.NEWEST),
            currentUserId = "uid_me"
        )
        assertEquals(listOf("preset_retro", "preset_drift", "preset_halo"), byNewest.map { it.id })

        val byMostRemaps = CommunityHubFilterEngine.filterAndSort(
            presets = samplePresets,
            filter = CommunityFilterState(sortBy = CommunitySortOption.MOST_REMAPS),
            currentUserId = "uid_me"
        )
        assertEquals(listOf("preset_retro", "preset_halo", "preset_drift"), byMostRemaps.map { it.id })
    }

    @Test
    fun extractRemapEntries_andAlreadyImported_workAsExpected() {
        val entries = CommunityHubFilterEngine.extractRemapEntries(samplePresets[1])
        assertEquals(3, entries.size)
        assertTrue(entries.all { it.isCustomKeyCode })
        assertTrue(entries.any { it.sourceLabel == "A" && it.targetLabel == "SPACE" })

        val importedProfile = samplePresets[0].toControllerProfile()
        assertTrue(CommunityHubFilterEngine.isAlreadyImported(samplePresets[0], listOf(importedProfile)))
        assertFalse(CommunityHubFilterEngine.isAlreadyImported(samplePresets[2], listOf(importedProfile)))
    }
}
