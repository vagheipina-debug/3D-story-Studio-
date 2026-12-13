package com.example.data

import com.example.model.AccessoryType
import com.example.model.AnimationState
import com.example.model.AudioAsset
import com.example.model.CameraConfig
import com.example.model.CameraPreset
import com.example.model.CharacterPresetType
import com.example.model.CharacterProfile
import com.example.model.EnvironmentPreset
import com.example.model.ExportSettings
import com.example.model.FacialExpression
import com.example.model.HairStyle
import com.example.model.LanguageVersion
import com.example.model.LightingConfig
import com.example.model.LightingPreset
import com.example.model.PropType
import com.example.model.ResolutionPreset
import com.example.model.SceneProp
import com.example.model.StoryProject
import com.example.model.SubtitleFontChoice
import com.example.model.SubtitleStyle
import com.example.model.WeatherPreset
import java.util.UUID

object SampleProjectFactory {

    val FLAGSHIP_HINDI_SCRIPT = """
[SCENE: Town Square, Sunset]
[MUSIC: bgm_town.wav]
[CAM: Wide]
[SHERU, confident, position=(-1.2,0,0.4)]
[RAJU, idle, position=(1.2,0,0.4)]
[WAIT: 0.8s]
[CAM: Medium, target=SHERU]
[SHERU, confident | audio: sheru_01.wav]: "इस शहर का असली बॉस कौन है?"
[CAM: Medium, target=RAJU]
[RAJU, shocked | audio: raju_01.wav]: "आप ही हैं शेरू भाई!"
[SFX: gasp.wav]
[CAM: Close-up, target=SHERU]
[SHERU, angry | audio: sheru_02.wav]: "यह बात हमेशा याद रखना!"
[CAM: Medium, target=RAJU]
[RAJU, waving | audio: raju_02.wav]: "Always remembered, Boss — Town Square belongs to you!"
[TRANSITION: Fade, duration=0.8s]
[SCENE: City Street, Night]
[CAM: Establishing Shot]
[SHERU, walk, position=(0.0,0,1.2), duration=2.2s]
    """.trimIndent()

    val FLAGSHIP_ENGLISH_SCRIPT = """
[SCENE: Town Square, Sunset]
[MUSIC: bgm_town.wav]
[CAM: Wide]
[SHERU, confident, position=(-1.2,0,0.4)]
[RAJU, idle, position=(1.2,0,0.4)]
[WAIT: 0.8s]
[CAM: Medium, target=SHERU]
[SHERU, confident | audio: sheru_01.wav]: "Who is the real boss of this town?"
[CAM: Medium, target=RAJU]
[RAJU, shocked | audio: raju_01.wav]: "It's you, Sheru Bhai!"
[SFX: gasp.wav]
[CAM: Close-up, target=SHERU]
[SHERU, angry | audio: sheru_02.wav]: "Never forget that!"
[CAM: Medium, target=RAJU]
[RAJU, waving | audio: raju_02.wav]: "Always remembered, Boss — Town Square belongs to you!"
[TRANSITION: Fade, duration=0.8s]
[SCENE: City Street, Night]
[CAM: Establishing Shot]
[SHERU, walk, position=(0.0,0,1.2), duration=2.2s]
    """.trimIndent()

    val FLAGSHIP_HINGLISH_SCRIPT = """
[SCENE: Town Square, Sunset]
[MUSIC: bgm_town.wav]
[CAM: Wide]
[SHERU, confident, position=(-1.2,0,0.4)]
[RAJU, idle, position=(1.2,0,0.4)]
[WAIT: 0.8s]
[CAM: Medium, target=SHERU]
[SHERU, confident | audio: sheru_01.wav]: "Is shehar ka asli boss kaun hai?"
[CAM: Medium, target=RAJU]
[RAJU, shocked | audio: raju_01.wav]: "Aap hi hain Sheru Bhai!"
[SFX: gasp.wav]
[CAM: Close-up, target=SHERU]
[SHERU, angry | audio: sheru_02.wav]: "Yeh baat hamesha yaad rakhna!"
[CAM: Medium, target=RAJU]
[RAJU, waving | audio: raju_02.wav]: "Hamesha yaad rahega, Boss!"
[TRANSITION: Fade, duration=0.8s]
[SCENE: City Street, Night]
[CAM: Establishing Shot]
[SHERU, walk, position=(0.0,0,1.2), duration=2.2s]
    """.trimIndent()

    fun createCharacterFromPreset(
        preset: CharacterPresetType,
        name: String,
        x: Float = 0f,
        z: Float = 0f,
        rotY: Float = 0f
    ): CharacterProfile {
        return when (preset) {
            CharacterPresetType.MALE -> CharacterProfile(
                name = name,
                presetType = preset,
                x = x, z = z, rotationY = rotY,
                skinColorHex = "#E5B48A",
                hairColorHex = "#1E1B18",
                shirtColorHex = "#4E6BFF",
                pantsColorHex = "#242F44",
                shoesColorHex = "#181C24",
                hairStyle = HairStyle.SHORT,
                accessory = AccessoryType.NONE
            )
            CharacterPresetType.FEMALE -> CharacterProfile(
                name = name,
                presetType = preset,
                x = x, z = z, rotationY = rotY,
                torsoWidth = 0.92f,
                skinColorHex = "#EBC19B",
                hairColorHex = "#3D241C",
                shirtColorHex = "#9B78FF",
                pantsColorHex = "#2A3248",
                shoesColorHex = "#202430",
                hairStyle = HairStyle.LONG,
                accessory = AccessoryType.GLASSES
            )
            CharacterPresetType.BUSINESS -> CharacterProfile(
                name = name,
                presetType = preset,
                x = x, z = z, rotationY = rotY,
                skinColorHex = "#DFAC82",
                hairColorHex = "#25262B",
                shirtColorHex = "#2B3548",
                pantsColorHex = "#1E2534",
                shoesColorHex = "#11141B",
                accessoryColorHex = "#E04F5F",
                hairStyle = HairStyle.SHORT,
                accessory = AccessoryType.TIE
            )
            CharacterPresetType.STUDENT -> CharacterProfile(
                name = name,
                presetType = preset,
                x = x, z = z, rotationY = rotY,
                scale = 0.94f,
                skinColorHex = "#EBBF94",
                hairColorHex = "#291E18",
                shirtColorHex = "#35C98A",
                pantsColorHex = "#2C3B54",
                shoesColorHex = "#F5F7FC",
                accessoryColorHex = "#F2B85B",
                hairStyle = HairStyle.SPIKY,
                accessory = AccessoryType.BACKPACK
            )
            CharacterPresetType.POLICE -> CharacterProfile(
                name = name,
                presetType = preset,
                x = x, z = z, rotationY = rotY,
                torsoWidth = 1.08f,
                skinColorHex = "#DDA67B",
                hairColorHex = "#1D1E22",
                shirtColorHex = "#284B8C",
                pantsColorHex = "#1B2E52",
                shoesColorHex = "#14161D",
                accessoryColorHex = "#F2C94C",
                hairStyle = HairStyle.HELMET,
                accessory = AccessoryType.BADGE
            )
            CharacterPresetType.VILLAGER -> CharacterProfile(
                name = name,
                presetType = preset,
                x = x, z = z, rotationY = rotY,
                skinColorHex = "#D99F72",
                hairColorHex = "#3B2B22",
                shirtColorHex = "#C97B4B",
                pantsColorHex = "#4B3B2B",
                shoesColorHex = "#2A2018",
                hairStyle = HairStyle.CAP,
                accessory = AccessoryType.NONE
            )
            CharacterPresetType.ANIMAL -> CharacterCatalog.ALL_ENTRIES
                .first { it.species == com.example.model.CharacterSpecies.DOG }
                .toCharacterProfile(name, x = x, z = z, rotationY = rotY)
            CharacterPresetType.CUSTOM -> CharacterProfile(
                name = name,
                presetType = preset,
                x = x, z = z, rotationY = rotY,
                skinColorHex = "#E5B48A",
                hairColorHex = "#231F20",
                shirtColorHex = "#6485FF",
                pantsColorHex = "#253042",
                shoesColorHex = "#151821",
                hairStyle = HairStyle.SHORT,
                accessory = AccessoryType.SUNGLASSES
            )
        }
    }

    fun createTownSquareShowdown(demoAudioAssets: List<AudioAsset>): StoryProject {
        val sheru = CharacterProfile(
            id = "char_sheru",
            name = "SHERU",
            alias = "Boss",
            presetType = CharacterPresetType.CUSTOM,
            x = -1.2f,
            y = 0f,
            z = 0.4f,
            rotationY = 32f,
            scale = 1.05f,
            torsoWidth = 1.08f,
            skinColorHex = "#D89E72",
            hairColorHex = "#1B191C",
            eyeColorHex = "#1A1F29",
            shirtColorHex = "#B83B5E",
            pantsColorHex = "#1F2636",
            shoesColorHex = "#141821",
            accessoryColorHex = "#F2B85B",
            hairStyle = HairStyle.SPIKY,
            accessory = AccessoryType.SUNGLASSES,
            defaultAnimation = AnimationState.CONFIDENT,
            expression = FacialExpression.CONFIDENT
        )
        val raju = CharacterProfile(
            id = "char_raju",
            name = "RAJU",
            alias = "Sidekick",
            presetType = CharacterPresetType.STUDENT,
            x = 1.2f,
            y = 0f,
            z = 0.4f,
            rotationY = -32f,
            scale = 0.96f,
            skinColorHex = "#E6B68D",
            hairColorHex = "#2B211B",
            eyeColorHex = "#1D2430",
            shirtColorHex = "#3C6EF2",
            pantsColorHex = "#2B374C",
            shoesColorHex = "#EAEFF7",
            accessoryColorHex = "#35C98A",
            hairStyle = HairStyle.CAP,
            accessory = AccessoryType.BACKPACK,
            defaultAnimation = AnimationState.IDLE,
            expression = FacialExpression.NEUTRAL
        )
        val assignedAudio = demoAudioAssets.map { asset ->
            when {
                asset.fileName.startsWith("sheru") -> asset.copy(assignedCharacterId = sheru.id)
                asset.fileName.startsWith("raju") -> asset.copy(assignedCharacterId = raju.id)
                else -> asset
            }
        }
        return StoryProject(
            id = "sample_town_square_showdown",
            name = "Town Square Showdown",
            description = "Hindi & English vertical 3D dialogue reel featuring Sheru and Raju at sunset.",
            activeEnvironment = EnvironmentPreset.TOWN_SQUARE,
            lighting = LightingConfig(
                preset = LightingPreset.SUNSET,
                ambientIntensity = 0.56f,
                directionalIntensity = 0.95f,
                shadowIntensity = 0.45f,
                fogDensity = 0.014f,
                weather = WeatherPreset.GOLDEN_HAZE,
                skyColorHex = "#2C2245"
            ),
            props = listOf(
                SceneProp(name = "Plaza Bench", type = PropType.BENCH, x = -3.4f, z = -2.2f, rotationY = 25f, colorHex = "#7E5A3B"),
                SceneProp(name = "Town Signpost", type = PropType.SIGNPOST, x = 3.2f, z = -1.8f, rotationY = -20f, colorHex = "#5D697A"),
                SceneProp(name = "Supply Crate", type = PropType.CRATE, x = -2.8f, z = 1.8f, rotationY = 12f, colorHex = "#996E41")
            ),
            characters = listOf(sheru, raju),
            scriptText = FLAGSHIP_HINDI_SCRIPT,
            audioAssets = assignedAudio,
            subtitleStyle = SubtitleStyle(
                visible = true,
                font = SubtitleFontChoice.DEVANAGARI,
                fontSizeSp = 19f
            ),
            activeLanguageCode = "hi",
            languageVersions = listOf(
                LanguageVersion("hi", "Hindi (हिन्दी)", FLAGSHIP_HINDI_SCRIPT),
                LanguageVersion("en", "English", FLAGSHIP_ENGLISH_SCRIPT),
                LanguageVersion("hi-en", "Hinglish", FLAGSHIP_HINGLISH_SCRIPT)
            ),
            cameraConfig = CameraConfig(
                preset = CameraPreset.WIDE,
                orbitYawDeg = 0f,
                orbitPitchDeg = 13f,
                distance = 7.6f,
                fov = 48f
            ),
            exportSettings = ExportSettings(
                resolution = ResolutionPreset.HD_720_1280,
                fps = 30,
                outputFileName = "town_square_showdown"
            )
        )
    }

    fun createSchoolStory(demoAudioAssets: List<AudioAsset>): StoryProject {
        val aryan = createCharacterFromPreset(CharacterPresetType.STUDENT, "ARYAN", x = -1.1f, z = 0.3f, rotY = 28f)
        val meera = createCharacterFromPreset(CharacterPresetType.FEMALE, "MEERA", x = 1.1f, z = 0.3f, rotY = -28f)
        val script = """
[SCENE: School, Day]
[CAM: Wide]
[ARYAN, waving]
[MEERA, happy]
[CAM: Medium, target=ARYAN]
[ARYAN, happy | audio: sheru_01.wav]: "Did you finish the science project for today?"
[CAM: Medium, target=MEERA]
[MEERA, confident | audio: raju_01.wav]: "Of course! Wait till you see the 3D rocket model."
[CAM: Close-up, target=ARYAN]
[ARYAN, shocked | audio: raju_02.wav]: "Wait — it actually launches?!"
        """.trimIndent()
        return StoryProject(
            id = UUID.randomUUID().toString(),
            name = "Campus Science Surprise",
            description = "Schoolyard conversation reel with two student characters.",
            activeEnvironment = EnvironmentPreset.SCHOOL,
            lighting = LightingConfig(preset = LightingPreset.DAY, skyColorHex = "#3E6FB8", weather = WeatherPreset.CLEAR),
            characters = listOf(aryan, meera),
            scriptText = script,
            audioAssets = demoAudioAssets,
            activeLanguageCode = "en",
            languageVersions = listOf(LanguageVersion("en", "English", script)),
            subtitleStyle = SubtitleStyle(font = SubtitleFontChoice.INTER),
            exportSettings = ExportSettings(outputFileName = "campus_science_surprise")
        )
    }

    fun createPoliceStationStory(demoAudioAssets: List<AudioAsset>): StoryProject {
        val inspector = createCharacterFromPreset(CharacterPresetType.POLICE, "INSPECTOR", x = -1.1f, z = 0.2f, rotY = 30f)
        val witness = createCharacterFromPreset(CharacterPresetType.BUSINESS, "VIKRAM", x = 1.1f, z = 0.2f, rotY = -30f)
        val script = """
[SCENE: Police Station, Day]
[CAM: Establishing Shot]
[INSPECTOR, pointing]
[VIKRAM, confused]
[CAM: Medium, target=INSPECTOR]
[INSPECTOR, angry | audio: sheru_01.wav]: "Where were you at midnight near the clock tower?"
[SFX: gasp.wav]
[CAM: Close-up, target=VIKRAM]
[VIKRAM, shocked | audio: raju_01.wav]: "Inspector, I was locked inside my office the whole time!"
        """.trimIndent()
        return StoryProject(
            id = UUID.randomUUID().toString(),
            name = "Midnight Alibi",
            description = "Police station interrogation drama with dramatic close-ups.",
            activeEnvironment = EnvironmentPreset.POLICE_STATION,
            lighting = LightingConfig(preset = LightingPreset.DAY, skyColorHex = "#2A3D5E", weather = WeatherPreset.OVERCAST),
            characters = listOf(inspector, witness),
            scriptText = script,
            audioAssets = demoAudioAssets,
            activeLanguageCode = "en",
            languageVersions = listOf(LanguageVersion("en", "English", script)),
            subtitleStyle = SubtitleStyle(font = SubtitleFontChoice.INTER),
            exportSettings = ExportSettings(outputFileName = "midnight_alibi")
        )
    }

    fun createBlankProject(name: String = "Untitled Story"): StoryProject {
        val hero = createCharacterFromPreset(CharacterPresetType.MALE, "HERO", x = -0.9f, z = 0f, rotY = 25f)
        val friend = createCharacterFromPreset(CharacterPresetType.FEMALE, "ALEX", x = 0.9f, z = 0f, rotY = -25f)
        val script = """
[SCENE: Town Square, Day]
[CAM: Wide]
[HERO, idle]
[ALEX, waving]
[CAM: Medium, target=HERO]
[HERO, talk]: "Welcome to my new 3D story!"
        """.trimIndent()
        return StoryProject(
            id = UUID.randomUUID().toString(),
            name = name,
            description = "Custom 3D vertical storytelling project.",
            activeEnvironment = EnvironmentPreset.TOWN_SQUARE,
            lighting = LightingConfig(preset = LightingPreset.DAY, skyColorHex = "#4B7FD1", weather = WeatherPreset.CLEAR),
            characters = listOf(hero, friend),
            scriptText = script,
            activeLanguageCode = "en",
            languageVersions = listOf(LanguageVersion("en", "English", script)),
            subtitleStyle = SubtitleStyle(font = SubtitleFontChoice.INTER),
            exportSettings = ExportSettings(outputFileName = name.lowercase().replace(" ", "_"))
        )
    }
}
