package com.example

import com.example.model.AccessoryType
import com.example.model.CameraTransitionType
import com.example.model.CharacterProfile
import com.example.model.EpisodeSeries
import com.example.model.HairStyle
import com.example.model.HeldPropType
import com.example.model.LocalCreatorLibraryStore
import com.example.model.OutfitBottomStyle
import com.example.model.OutfitPreset
import com.example.model.OutfitTopStyle
import com.example.model.ReactionBubbleType
import com.example.model.SavedActorTemplate
import com.example.model.StoryProject
import com.example.model.SubtitleStylePreset
import com.example.model.TimelineEvent
import com.example.model.TrackType
import com.example.script.MultiShotDirector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class FullUpgradePackTest {

    @Test
    fun outfitPresetsAndMultiAccessoriesApplyCleanly() {
        val base = CharacterProfile(name = "Aarav", accessory = AccessoryType.GLASSES)
        val streetwear = OutfitPreset.CASUAL_STREETWEAR.applyTo(base)
        assertEquals(OutfitTopStyle.HOODIE, streetwear.outfitTop)
        assertEquals(OutfitBottomStyle.CARGO_PANTS, streetwear.outfitBottom)
        assertEquals(HeldPropType.PHONE, streetwear.heldProp)
        assertTrue(streetwear.resolvedAccessories.contains(AccessoryType.HEADPHONES))
        assertTrue(streetwear.resolvedAccessories.contains(AccessoryType.SUNGLASSES))

        // Verify legacy single accessory still merges with new list
        val merged = base.copy(accessories = listOf(AccessoryType.BACKPACK, AccessoryType.WATCH))
        assertEquals(3, merged.resolvedAccessories.size)
        assertEquals(14, HairStyle.entries.size)
        assertEquals(16, AccessoryType.entries.size)
        assertEquals(10, ReactionBubbleType.entries.size)
        assertEquals(3, SubtitleStylePreset.entries.size)
    }

    @Test
    fun multiShotDirectorBuildsSpeakerTrackingAndReactionCutaways() {
        val project = StoryProject(
            name = "Test Chase",
            characters = listOf(CharacterProfile(name = "Aarav"), CharacterProfile(name = "Maya")),
            timelineEvents = listOf(
                TimelineEvent(
                    trackType = TrackType.DIALOGUE,
                    label = "Line 1",
                    startTimeSec = 0.5f,
                    durationSec = 4.0f,
                    characterName = "Aarav"
                ),
                TimelineEvent(
                    trackType = TrackType.DIALOGUE,
                    label = "Line 2",
                    startTimeSec = 4.5f,
                    durationSec = 2.0f,
                    characterName = "Maya"
                )
            )
        )
        val cues = MultiShotDirector.generateCameraPlan(
            project = project,
            preferredTransition = CameraTransitionType.WHIP_PAN,
            includeReactionCutaways = true
        )
        assertTrue(cues.any { it.label.contains("Establishing") })
        assertTrue(cues.any { it.isReactionCutaway && it.targetCharacterName == "Maya" })
        assertTrue(cues.any { it.transition == CameraTransitionType.WHIP_PAN })

        assertEquals(1f, MultiShotDirector.transitionAlpha(CameraTransitionType.CUT, 0f), 0.001f)
        assertTrue(MultiShotDirector.transitionAlpha(CameraTransitionType.CROSS_FADE, 0.14f) in 0.4f..0.6f)
    }

    @Test
    fun localCreatorLibraryPersistsActorsAndSeriesOffline() {
        val tmpDir = File(System.getProperty("java.io.tmpdir"), "creator_lib_test_${System.nanoTime()}")
        try {
            val store = LocalCreatorLibraryStore(tmpDir)
            val hero = OutfitPreset.FESTIVE_TRADITIONAL.applyTo(
                CharacterProfile(name = "Rohan", hairStyle = HairStyle.TURBAN)
            )
            store.saveActor(SavedActorTemplate(displayName = "Rohan Festive", profile = hero))
            val loadedActors = store.loadSavedActors()
            assertEquals(1, loadedActors.size)
            assertEquals(OutfitTopStyle.KURTA, loadedActors.first().profile.outfitTop)
            assertEquals(HairStyle.TURBAN, loadedActors.first().profile.hairStyle)

            store.saveSeries(
                EpisodeSeries(
                    title = "Morning Bazaar Adventures",
                    introTemplate = "Welcome back!",
                    outroTemplate = "Subscribe for Episode 2!",
                    sharedActorIds = listOf(hero.id),
                    episodeProjectIds = listOf("ep1", "ep2")
                )
            )
            val loadedSeries = store.loadSeries()
            assertEquals(1, loadedSeries.size)
            assertEquals(2, loadedSeries.first().episodeProjectIds.size)
        } finally {
            tmpDir.deleteRecursively()
        }
    }
}
