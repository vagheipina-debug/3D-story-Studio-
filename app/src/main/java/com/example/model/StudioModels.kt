package com.example.model

import java.util.UUID

enum class EnvironmentPreset(val displayName: String, val category: String, val defaultLighting: LightingPreset) {
    TOWN_SQUARE("Town Square", "Town", LightingPreset.SUNSET),
    CITY_STREET("City Street", "City", LightingPreset.NIGHT),
    SCHOOL("School", "School", LightingPreset.DAY),
    POLICE_STATION("Police Station", "Police", LightingPreset.DAY),
    MANSION("Mansion", "Mansion", LightingPreset.SUNSET),
    OFFICE("Office", "Office", LightingPreset.INDOOR),
    INDOOR_ROOM("Indoor Room", "Indoor", LightingPreset.INDOOR),
    SHOP("Shop", "Indoor", LightingPreset.INDOOR),
    PARK("Park", "Outdoor", LightingPreset.DAY),
    CUSTOM_EMPTY("Custom Empty", "Custom", LightingPreset.DAY);

    companion object {
        fun fromScriptName(raw: String): EnvironmentPreset? {
            val normalized = raw.trim().lowercase().replace("_", " ").replace("-", " ")
            return entries.firstOrNull {
                it.displayName.lowercase() == normalized || it.name.lowercase().replace("_", " ") == normalized
            }
        }
    }
}

enum class LightingPreset(val displayName: String) {
    DAY("Day"),
    SUNSET("Sunset"),
    NIGHT("Night"),
    OVERCAST("Overcast"),
    INDOOR("Indoor");

    companion object {
        fun fromScriptName(raw: String): LightingPreset? {
            val n = raw.trim().lowercase()
            return entries.firstOrNull { it.displayName.lowercase() == n || it.name.lowercase() == n }
        }
    }
}

enum class WeatherPreset(val displayName: String) {
    CLEAR("Clear"),
    OVERCAST("Overcast"),
    GOLDEN_HAZE("Golden Haze"),
    NIGHT_MIST("Night Mist")
}

data class LightingConfig(
    val preset: LightingPreset = LightingPreset.SUNSET,
    val ambientIntensity: Float = 0.55f,
    val directionalIntensity: Float = 0.92f,
    val shadowIntensity: Float = 0.45f,
    val fogDensity: Float = 0.015f,
    val weather: WeatherPreset = WeatherPreset.GOLDEN_HAZE,
    val skyColorHex: String = "#2A2444"
)

enum class PropType(val displayName: String) {
    BENCH("Park Bench"),
    LAMP_POST("Street Lamp"),
    TREE("Blocky Tree"),
    CRATE("Wood Crate"),
    TABLE("Cafe Table"),
    CHAIR("Chair"),
    SIGNPOST("Signpost"),
    BARREL("Barrel"),
    CAR_BLOCK("Voxel Car"),
    FOUNTAIN("Plaza Fountain")
}

data class SceneProp(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: PropType,
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f,
    val rotationY: Float = 0f,
    val scale: Float = 1f,
    val colorHex: String = "#8B6F47"
)

enum class CharacterPresetType(val displayName: String) {
    MALE("Male"),
    FEMALE("Female"),
    BUSINESS("Business"),
    STUDENT("Student"),
    POLICE("Police"),
    VILLAGER("Villager"),
    CUSTOM("Custom")
}

enum class AnimationState(val displayName: String, val scriptAliases: List<String>) {
    IDLE("Idle", listOf("idle", "stand", "wait")),
    WALK("Walk", listOf("walk", "walking")),
    RUN("Run", listOf("run", "running", "sprint")),
    TALK("Talk", listOf("talk", "talking", "speak", "speaking")),
    HAPPY("Happy", listOf("happy", "cheer", "celebrate", "smile")),
    ANGRY("Angry", listOf("angry", "mad", "furious", "rage")),
    SAD("Sad", listOf("sad", "cry", "depressed")),
    SHOCKED("Shocked", listOf("shocked", "surprised", "gasp", "scared")),
    CONFUSED("Confused", listOf("confused", "think", "thinking", "puzzled")),
    POINTING("Pointing", listOf("pointing", "point")),
    WAVING("Waving", listOf("waving", "wave", "greet")),
    SITTING("Sitting", listOf("sitting", "sit")),
    STANDING("Standing", listOf("standing")),
    CONFIDENT("Confident", listOf("confident", "boss", "proud", "heroic"));

    companion object {
        fun fromScriptName(raw: String): AnimationState? {
            val n = raw.trim().lowercase().replace("_", " ").replace("-", " ")
            return entries.firstOrNull { anim ->
                anim.displayName.lowercase() == n ||
                    anim.name.lowercase() == n ||
                    anim.scriptAliases.any { it == n }
            }
        }
    }
}

enum class FacialExpression(val displayName: String) {
    NEUTRAL("Neutral"),
    HAPPY("Happy"),
    ANGRY("Angry"),
    SAD("Sad"),
    SHOCKED("Shocked"),
    CONFUSED("Confused"),
    CONFIDENT("Confident");

    companion object {
        fun fromScriptName(raw: String): FacialExpression? {
            val n = raw.trim().lowercase()
            return entries.firstOrNull { it.displayName.lowercase() == n || it.name.lowercase() == n }
        }
    }
}

enum class HairStyle(val displayName: String) {
    SHORT("Short"),
    SPIKY("Spiky"),
    LONG("Long"),
    BOB("Bob"),
    CAP("Cap"),
    HELMET("Police Cap"),
    BALD("Bald")
}

enum class AccessoryType(val displayName: String) {
    NONE("None"),
    GLASSES("Glasses"),
    SUNGLASSES("Sunglasses"),
    CROWN("Crown"),
    BADGE("Badge"),
    BACKPACK("Backpack"),
    TIE("Necktie"),
    HAT("Fedora Hat")
}

data class CharacterProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val alias: String = "",
    val presetType: CharacterPresetType = CharacterPresetType.CUSTOM,
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f,
    val rotationY: Float = 0f,
    val scale: Float = 1f,
    val headScale: Float = 1f,
    val torsoWidth: Float = 1f,
    val limbLength: Float = 1f,
    val skinColorHex: String = "#E8B892",
    val hairColorHex: String = "#231F20",
    val eyeColorHex: String = "#1B2430",
    val shirtColorHex: String = "#3A5AFE",
    val pantsColorHex: String = "#253042",
    val shoesColorHex: String = "#171B24",
    val accessoryColorHex: String = "#F2B85B",
    val hairStyle: HairStyle = HairStyle.SHORT,
    val accessory: AccessoryType = AccessoryType.NONE,
    val defaultAnimation: AnimationState = AnimationState.IDLE,
    val animationSpeed: Float = 1f,
    val expression: FacialExpression = FacialExpression.NEUTRAL,
    val visible: Boolean = true
)

enum class CameraPreset(val displayName: String, val scriptAliases: List<String>) {
    EXTREME_WIDE("Extreme Wide", listOf("extreme wide", "ews")),
    WIDE("Wide", listOf("wide", "wide shot", "ws")),
    MEDIUM("Medium", listOf("medium", "medium shot", "ms")),
    MEDIUM_CLOSE_UP("Medium Close-up", listOf("medium close-up", "medium close up", "mcu")),
    CLOSE_UP("Close-up", listOf("close-up", "close up", "closeup", "cu")),
    EXTREME_CLOSE_UP("Extreme Close-up", listOf("extreme close-up", "extreme close up", "ecu")),
    OVER_THE_SHOULDER("Over-the-Shoulder", listOf("over-the-shoulder", "over the shoulder", "ots")),
    POV("Point of View", listOf("point of view", "pov")),
    TRACKING_SHOT("Tracking Shot", listOf("tracking", "tracking shot", "follow")),
    ESTABLISHING_SHOT("Establishing Shot", listOf("establishing", "establishing shot"));

    companion object {
        fun fromScriptName(raw: String): CameraPreset? {
            val n = raw.trim().lowercase().replace("_", " ")
            return entries.firstOrNull { preset ->
                preset.displayName.lowercase() == n ||
                    preset.name.lowercase().replace("_", " ") == n ||
                    preset.scriptAliases.any { it == n }
            }
        }
    }
}

enum class CameraMovement(val displayName: String) {
    STATIC("Static Camera"),
    ZOOM_IN("Zoom In"),
    ZOOM_OUT("Zoom Out"),
    PAN_LEFT("Pan Left"),
    PAN_RIGHT("Pan Right"),
    TILT_UP("Tilt Up"),
    TILT_DOWN("Tilt Down"),
    ORBIT("Orbit"),
    FOLLOW_CHARACTER("Follow Character"),
    DOLLY_IN("Dolly In"),
    DOLLY_OUT("Dolly Out");

    companion object {
        fun fromScriptName(raw: String): CameraMovement? {
            val n = raw.trim().lowercase().replace("_", " ").replace("-", " ")
            return entries.firstOrNull { it.displayName.lowercase() == n || it.name.lowercase().replace("_", " ") == n }
        }
    }
}

data class CameraConfig(
    val preset: CameraPreset = CameraPreset.WIDE,
    val movement: CameraMovement = CameraMovement.STATIC,
    val targetCharacterName: String? = null,
    val orbitYawDeg: Float = 0f,
    val orbitPitchDeg: Float = 14f,
    val distance: Float = 8.5f,
    val fov: Float = 48f
)

enum class TrackType(val displayName: String) {
    SCENE("Scene"),
    CAMERA("Camera"),
    CHARACTER("Character"),
    DIALOGUE("Dialogue"),
    SFX("SFX"),
    MUSIC("Music"),
    SUBTITLE("Subtitle"),
    TRANSITION("Transition")
}

enum class TransitionType(val displayName: String) {
    CUT("Cut"),
    FADE("Fade"),
    DIP_BLACK("Dip to Black")
}

data class TimelineEvent(
    val id: String = UUID.randomUUID().toString(),
    val trackType: TrackType,
    val label: String,
    val startTimeSec: Float,
    val durationSec: Float,
    val characterName: String? = null,
    val animation: AnimationState? = null,
    val expression: FacialExpression? = null,
    val targetX: Float? = null,
    val targetY: Float? = null,
    val targetZ: Float? = null,
    val environment: EnvironmentPreset? = null,
    val lighting: LightingPreset? = null,
    val cameraPreset: CameraPreset? = null,
    val cameraMovement: CameraMovement? = null,
    val cameraTarget: String? = null,
    val audioFileName: String? = null,
    val subtitleText: String? = null,
    val transitionType: TransitionType? = null,
    val volume: Float = 1f,
    val sourceLine: Int = 0
) {
    val endTimeSec: Float get() = startTimeSec + durationSec
}

enum class AudioCategory(val displayName: String) {
    VOICE("Voice"),
    SFX("SFX"),
    MUSIC("Music")
}

data class AudioAsset(
    val id: String = UUID.randomUUID().toString(),
    val fileName: String,
    val displayName: String,
    val category: AudioCategory,
    val localFilePath: String,
    val durationSec: Float = 2.5f,
    val volume: Float = 1.0f,
    val playbackSpeed: Float = 1.0f,
    val startOffsetSec: Float = 0f,
    val trimStartSec: Float = 0f,
    val trimEndSec: Float = 0f, // 0 means full length
    val fadeInSec: Float = 0.05f,
    val fadeOutSec: Float = 0.08f,
    val muted: Boolean = false,
    val solo: Boolean = false,
    val assignedCharacterId: String? = null,
    val waveformPeaks: List<Float> = emptyList(),
    val amplitudeEnvelope: List<Float> = emptyList() // 20 Hz RMS samples for lip-sync
) {
    val effectiveDurationSec: Float
        get() {
            val end = if (trimEndSec > trimStartSec && trimEndSec <= durationSec) trimEndSec else durationSec
            return ((end - trimStartSec) / playbackSpeed.coerceIn(0.5f, 2f)).coerceAtLeast(0.2f)
        }
}

data class LipSyncSettings(
    val enabled: Boolean = true,
    val sensitivity: Float = 1.35f,
    val silenceThreshold: Float = 0.08f
)

enum class SubtitleFontChoice(val displayName: String) {
    INTER("Inter / Sans"),
    DEVANAGARI("Noto Sans Devanagari (Hindi)"),
    GUJARATI("Noto Sans Gujarati"),
    MONO("JetBrains Mono")
}

enum class SubtitleAlignment(val displayName: String) {
    LEFT("Left"),
    CENTER("Center"),
    RIGHT("Right")
}

data class SubtitleStyle(
    val visible: Boolean = true,
    val font: SubtitleFontChoice = SubtitleFontChoice.DEVANAGARI,
    val fontSizeSp: Float = 18f,
    val textColorHex: String = "#FFFFFF",
    val bgColorHex: String = "#B80B0D12",
    val outlineEnabled: Boolean = true,
    val shadowEnabled: Boolean = true,
    val alignment: SubtitleAlignment = SubtitleAlignment.CENTER,
    val bottomMarginFraction: Float = 0.14f,
    val maxWidthFraction: Float = 0.88f,
    val lineSpacing: Float = 1.25f
)

data class LanguageVersion(
    val code: String,
    val displayName: String,
    val scriptText: String
)

enum class VideoQualityTier(
    val label: String,
    val shortBadge: String,
    val recommendedBitrateMbps: Float
) {
    HD_720P("HD 720p", "720p", 6f),
    FHD_1080P("Full HD 1080p", "1080p", 12f),
    QHD_2K("2K QHD", "2K", 22f),
    UHD_4K("4K UHD", "4K", 36f)
}

enum class ResolutionPreset(
    val displayName: String,
    val width: Int,
    val height: Int,
    val aspectLabel: String,
    val qualityTier: VideoQualityTier
) {
    HD_720_1280("720 × 1280 (9:16 Reels HD)", 720, 1280, "9:16", VideoQualityTier.HD_720P),
    FHD_1080_1920("1080 × 1920 (9:16 Reels FHD)", 1080, 1920, "9:16", VideoQualityTier.FHD_1080P),
    QHD_1440_2560("1440 × 2560 (9:16 Reels 2K)", 1440, 2560, "9:16", VideoQualityTier.QHD_2K),
    UHD_2160_3840("2160 × 3840 (9:16 Reels 4K)", 2160, 3840, "9:16", VideoQualityTier.UHD_4K),
    HD_1280_720("1280 × 720 (16:9 YouTube HD)", 1280, 720, "16:9", VideoQualityTier.HD_720P),
    FHD_1920_1080("1920 × 1080 (16:9 YouTube FHD)", 1920, 1080, "16:9", VideoQualityTier.FHD_1080P),
    QHD_2560_1440("2560 × 1440 (16:9 YouTube 2K)", 2560, 1440, "16:9", VideoQualityTier.QHD_2K),
    UHD_3840_2160("3840 × 2160 (16:9 YouTube 4K)", 3840, 2160, "16:9", VideoQualityTier.UHD_4K),
    SQ_1080_1080("1080 × 1080 (1:1 Square FHD)", 1080, 1080, "1:1", VideoQualityTier.FHD_1080P),
    SQ_2160_2160("2160 × 2160 (1:1 Square 4K)", 2160, 2160, "1:1", VideoQualityTier.UHD_4K);

    val aspectRatio: Float get() = width.toFloat() / height.toFloat()

    companion object {
        fun forAspectAndTier(aspectLabel: String, tier: VideoQualityTier): ResolutionPreset {
            return entries.firstOrNull { it.aspectLabel == aspectLabel && it.qualityTier == tier }
                ?: when (aspectLabel) {
                    "16:9" -> when (tier) {
                        VideoQualityTier.HD_720P -> HD_1280_720
                        VideoQualityTier.FHD_1080P -> FHD_1920_1080
                        VideoQualityTier.QHD_2K -> QHD_2560_1440
                        VideoQualityTier.UHD_4K -> UHD_3840_2160
                    }
                    "1:1" -> if (tier == VideoQualityTier.UHD_4K || tier == VideoQualityTier.QHD_2K) SQ_2160_2160 else SQ_1080_1080
                    else -> when (tier) {
                        VideoQualityTier.HD_720P -> HD_720_1280
                        VideoQualityTier.FHD_1080P -> FHD_1080_1920
                        VideoQualityTier.QHD_2K -> QHD_1440_2560
                        VideoQualityTier.UHD_4K -> UHD_2160_3840
                    }
                }
        }
    }
}

enum class PreviewQuality(val displayName: String, val renderScale: Float) {
    LOW("Low", 0.5f),
    MEDIUM("Medium", 0.75f),
    HIGH("High", 1.0f)
}

data class ExportSettings(
    val resolution: ResolutionPreset = ResolutionPreset.FHD_1080_1920,
    val fps: Int = 30,
    val videoBitrateMbps: Float = 12f,
    val audioBitrateKbps: Int = 128,
    val burnSubtitles: Boolean = true,
    val includeMusic: Boolean = true,
    val musicVolume: Float = 0.45f,
    val outputFileName: String = "story_reel_export"
)

enum class DiagnosticSeverity {
    ERROR,
    WARNING
}

data class ScriptDiagnostic(
    val lineNumber: Int,
    val severity: DiagnosticSeverity,
    val message: String,
    val snippet: String = ""
)

data class StoryProject(
    val schemaVersion: Int = 1,
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val description: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val activeEnvironment: EnvironmentPreset = EnvironmentPreset.TOWN_SQUARE,
    val lighting: LightingConfig = LightingConfig(),
    val props: List<SceneProp> = emptyList(),
    val characters: List<CharacterProfile> = emptyList(),
    val scriptText: String = "",
    val timelineEvents: List<TimelineEvent> = emptyList(),
    val audioAssets: List<AudioAsset> = emptyList(),
    val lipSyncSettings: LipSyncSettings = LipSyncSettings(),
    val subtitleStyle: SubtitleStyle = SubtitleStyle(),
    val activeLanguageCode: String = "hi",
    val languageVersions: List<LanguageVersion> = emptyList(),
    val cameraConfig: CameraConfig = CameraConfig(),
    val exportSettings: ExportSettings = ExportSettings(),
    val previewQuality: PreviewQuality = PreviewQuality.MEDIUM,
    val shadowsEnabled: Boolean = true
) {
    val totalDurationSec: Float
        get() = timelineEvents.maxOfOrNull { it.endTimeSec }?.coerceAtLeast(4f) ?: 6f
}
