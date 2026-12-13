package com.example.engine3d

import com.example.model.AnimationEasing
import com.example.model.AnimationState
import com.example.model.FacialExpression
import com.example.model.LightingPreset
import com.example.model.PoseSequencePreset
import com.example.model.PoseSequenceStep
import com.example.model.SceneColorPalette
import com.example.model.StoryProject

/**
 * Applies curated, high-contrast color palettes across environment, characters, props, and outlines,
 * and provides reusable non-AI multi-pose animation sequences.
 */
object ScenePaletteEngine {

    data class PaletteSpec(
        val skyTopHex: String,
        val backgroundHex: String,
        val groundHex: String,
        val lightingPreset: LightingPreset,
        val outlineHex: String,
        val propPalette: List<String>,
        val shirtPalette: List<String>,
        val pantsPalette: List<String>,
        val accentPalette: List<String>,
        val fogDensity: Float
    )

    fun specFor(palette: SceneColorPalette): PaletteSpec = when (palette) {
        SceneColorPalette.DEFAULT -> PaletteSpec(
            skyTopHex = "#24345C",
            backgroundHex = "#D67B5A",
            groundHex = "#5A6270",
            lightingPreset = LightingPreset.SUNSET,
            outlineHex = "#12151E",
            propPalette = listOf("#8B6443", "#3D995E", "#E05A6D", "#8D96A6"),
            shirtPalette = listOf("#B83B5E", "#3C6EF2", "#35C98A", "#9B78FF"),
            pantsPalette = listOf("#232A38", "#2B364A", "#1F2937", "#2F3545"),
            accentPalette = listOf("#F2B85B", "#FFD166", "#7BD5F5", "#FF8FA3"),
            fogDensity = 0.014f
        )
        SceneColorPalette.CARTOON_BRIGHT -> PaletteSpec(
            skyTopHex = "#2196F3",
            backgroundHex = "#8AD8FF",
            groundHex = "#4CC45C",
            lightingPreset = LightingPreset.DAY,
            outlineHex = "#111624",
            propPalette = listOf("#FF9F1C", "#2EC4B6", "#FF595E", "#FFCA3A"),
            shirtPalette = listOf("#FF595E", "#1982C4", "#FFCA3A", "#8AC926"),
            pantsPalette = listOf("#1D3557", "#2B2D42", "#264653", "#3D405B"),
            accentPalette = listOf("#FFCA3A", "#FFFFFF", "#FF924C", "#4CC9F0"),
            fogDensity = 0.006f
        )
        SceneColorPalette.PASTEL_STORYBOOK -> PaletteSpec(
            skyTopHex = "#8EC5FC",
            backgroundHex = "#FDE2E4",
            groundHex = "#95D5B2",
            lightingPreset = LightingPreset.DAY,
            outlineHex = "#3E3852",
            propPalette = listOf("#F4A261", "#A8DADC", "#E5989B", "#CDB4DB"),
            shirtPalette = listOf("#FF99C8", "#72B5F7", "#F7C59F", "#B8A9F9"),
            pantsPalette = listOf("#4A5770", "#5A5572", "#4E6E6A", "#6D597A"),
            accentPalette = listOf("#FFF3B0", "#FCF6BD", "#D0F4DE", "#FFD6E0"),
            fogDensity = 0.010f
        )
        SceneColorPalette.CINEMATIC_CONTRAST -> PaletteSpec(
            skyTopHex = "#0F202E",
            backgroundHex = "#2C4E63",
            groundHex = "#2B3540",
            lightingPreset = LightingPreset.SUNSET,
            outlineHex = "#090D14",
            propPalette = listOf("#E07A5F", "#3D5A80", "#C89F65", "#4A5568"),
            shirtPalette = listOf("#E07A5F", "#3D85A8", "#D9A05B", "#B5485D"),
            pantsPalette = listOf("#1B263B", "#222B38", "#2B2D42", "#1A222D"),
            accentPalette = listOf("#F2CC8F", "#64B5F6", "#F4A261", "#E9D8A6"),
            fogDensity = 0.018f
        )
        SceneColorPalette.NEON_NIGHT -> PaletteSpec(
            skyTopHex = "#07091A",
            backgroundHex = "#1E1442",
            groundHex = "#171D33",
            lightingPreset = LightingPreset.NIGHT,
            outlineHex = "#050712",
            propPalette = listOf("#00E5FF", "#FF2E93", "#9D4EDD", "#39FF14"),
            shirtPalette = listOf("#00D2FF", "#FF2E93", "#9D4EDD", "#00F5A0"),
            pantsPalette = listOf("#14182D", "#1B1536", "#101E30", "#1F1938"),
            accentPalette = listOf("#FFE600", "#00F5D4", "#FF70A6", "#72EFDD"),
            fogDensity = 0.020f
        )
        SceneColorPalette.WARM_SUNSET -> PaletteSpec(
            skyTopHex = "#3A1C4A",
            backgroundHex = "#FF865E",
            groundHex = "#7A5248",
            lightingPreset = LightingPreset.SUNSET,
            outlineHex = "#24131E",
            propPalette = listOf("#E76F51", "#F4A261", "#B56576", "#D4A373"),
            shirtPalette = listOf("#E63946", "#F4A261", "#6D597A", "#E9C46A"),
            pantsPalette = listOf("#3D2B3D", "#2B2D42", "#4A3238", "#352F44"),
            accentPalette = listOf("#FFE194", "#FFD166", "#FFAD87", "#FFF3D6"),
            fogDensity = 0.015f
        )
        SceneColorPalette.COOL_BLUE -> PaletteSpec(
            skyTopHex = "#122B4A",
            backgroundHex = "#5EA3D0",
            groundHex = "#3F5E78",
            lightingPreset = LightingPreset.OVERCAST,
            outlineHex = "#0D1B2A",
            propPalette = listOf("#48CAE4", "#5C7AEA", "#8ECAE6", "#4A6FA5"),
            shirtPalette = listOf("#219EBC", "#4361EE", "#64DFDF", "#5E60CE"),
            pantsPalette = listOf("#1B2A41", "#23395B", "#1D3557", "#2A3D58"),
            accentPalette = listOf("#CAF0F8", "#90E0EF", "#FFD166", "#E0FBFC"),
            fogDensity = 0.012f
        )
        SceneColorPalette.FANTASY_WORLD -> PaletteSpec(
            skyTopHex = "#2D1956",
            backgroundHex = "#9D65C9",
            groundHex = "#2D7D6E",
            lightingPreset = LightingPreset.SUNSET,
            outlineHex = "#1A0F30",
            propPalette = listOf("#C77DFF", "#FFD166", "#38B000", "#4CC9F0"),
            shirtPalette = listOf("#9D4EDD", "#00BBF9", "#F15BB5", "#00F5D4"),
            pantsPalette = listOf("#241840", "#1C2E4A", "#2C2147", "#1B3B36"),
            accentPalette = listOf("#FEE440", "#FF99C8", "#72EFDD", "#E0AAFF"),
            fogDensity = 0.015f
        )
    }

    fun applyPalette(project: StoryProject, palette: SceneColorPalette): StoryProject {
        val spec = specFor(palette)
        val baseLighting = SceneEvaluator.lightingPresetDefaults(spec.lightingPreset)
        val updatedLighting = if (palette == SceneColorPalette.DEFAULT) {
            SceneEvaluator.lightingPresetDefaults(project.activeEnvironment.defaultLighting).copy(
                skyTopColorHex = null,
                groundColorHex = null,
                backgroundColorHex = null
            )
        } else {
            baseLighting.copy(
                fogDensity = spec.fogDensity,
                skyColorHex = spec.skyTopHex,
                skyTopColorHex = spec.skyTopHex,
                backgroundColorHex = spec.backgroundHex,
                groundColorHex = spec.groundHex
            )
        }

        val updatedCharacters = project.characters.mapIndexed { idx, ch ->
            if (palette == SceneColorPalette.DEFAULT) ch else ch.copy(
                shirtColorHex = spec.shirtPalette[idx % spec.shirtPalette.size],
                pantsColorHex = spec.pantsPalette[idx % spec.pantsPalette.size],
                accentColorHex = spec.accentPalette[idx % spec.accentPalette.size],
                accessoryColorHex = spec.accentPalette[(idx + 1) % spec.accentPalette.size]
            )
        }

        val updatedProps = project.props.mapIndexed { idx, prop ->
            if (palette == SceneColorPalette.DEFAULT) prop else prop.copy(
                colorHex = spec.propPalette[idx % spec.propPalette.size]
            )
        }

        val updatedStyle = project.styleConfig.copy(
            outlineColorHex = spec.outlineHex
        )

        return project.copy(
            colorPalette = palette,
            lighting = updatedLighting,
            characters = updatedCharacters,
            props = updatedProps,
            styleConfig = updatedStyle
        )
    }

    /**
     * Reusable non-AI multi-pose animation sequences that can be stamped onto any character's timeline.
     */
    val BUILTIN_SEQUENCES: List<PoseSequencePreset> = listOf(
        PoseSequencePreset(
            id = "greet_and_talk",
            name = "Greet & Talk",
            description = "Wave → Talk → Happy smile",
            steps = listOf(
                PoseSequenceStep(AnimationState.WAVING, FacialExpression.HAPPY, 1.2f, AnimationEasing.SNAPPY_CARTOON, 1.15f),
                PoseSequenceStep(AnimationState.TALK, FacialExpression.CONFIDENT, 2.0f, AnimationEasing.EASE_IN_OUT, 1.0f),
                PoseSequenceStep(AnimationState.HAPPY, FacialExpression.HAPPY, 1.2f, AnimationEasing.SNAPPY_CARTOON, 1.1f)
            )
        ),
        PoseSequencePreset(
            id = "shock_to_celebrate",
            name = "Plot Twist",
            description = "Look Left → Surprised → Celebrate",
            steps = listOf(
                PoseSequenceStep(AnimationState.LOOK_LEFT, FacialExpression.NEUTRAL, 0.9f, AnimationEasing.SNAPPY_CARTOON, 1.0f),
                PoseSequenceStep(AnimationState.SHOCKED, FacialExpression.SHOCKED, 1.1f, AnimationEasing.SNAPPY_CARTOON, 1.25f),
                PoseSequenceStep(AnimationState.CELEBRATE, FacialExpression.HAPPY, 1.6f, AnimationEasing.SNAPPY_CARTOON, 1.2f)
            )
        ),
        PoseSequencePreset(
            id = "think_and_point",
            name = "Eureka Idea",
            description = "Thinking → Point → Talk",
            steps = listOf(
                PoseSequenceStep(AnimationState.THINKING, FacialExpression.CONFUSED, 1.4f, AnimationEasing.EASE_IN_OUT, 1.0f),
                PoseSequenceStep(AnimationState.POINTING, FacialExpression.CONFIDENT, 1.1f, AnimationEasing.SNAPPY_CARTOON, 1.15f),
                PoseSequenceStep(AnimationState.TALK, FacialExpression.HAPPY, 1.8f, AnimationEasing.EASE_IN_OUT, 1.0f)
            )
        ),
        PoseSequencePreset(
            id = "look_around_walk",
            name = "Curious Scout",
            description = "Look Left → Look Right → Walk",
            steps = listOf(
                PoseSequenceStep(AnimationState.LOOK_LEFT, FacialExpression.NEUTRAL, 0.85f, AnimationEasing.SNAPPY_CARTOON, 1.0f),
                PoseSequenceStep(AnimationState.LOOK_RIGHT, FacialExpression.NEUTRAL, 0.85f, AnimationEasing.SNAPPY_CARTOON, 1.0f),
                PoseSequenceStep(AnimationState.WALK, FacialExpression.CONFIDENT, 1.8f, AnimationEasing.EASE_IN_OUT, 1.0f)
            )
        )
    )
}
