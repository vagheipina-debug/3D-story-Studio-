package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.audio.ProceduralSfxPreset
import com.example.model.AmbiencePreset
import com.example.model.BgmMoodPreset
import com.example.model.StoryAudioMixSettings
import com.example.model.VoiceActingStyle
import com.example.model.VoiceCastCatalog
import com.example.model.VoiceEngineMode
import com.example.ui.theme.StudioAccentPrimary
import com.example.ui.theme.StudioAccentSecondary
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioElevatedPanel
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary

/**
 * Storytelling Audio Mixer panel for the Audio Studio tab:
 * - Voice Engine (Gemini TTS via Firebase AI Logic with automatic offline fallback)
 * - Anti-metallic mastering (48 kHz · 6.5 kHz de-esser · 6% room warmth · 120ms pad)
 * - Language routing mode (Auto-Detect Devanagari/Gujarati + 9 languages)
 * - Mood BGM presets with Auto-Ducking (18% during speech, 60% in pauses, 150ms ramp)
 * - Scene Ambience layer
 * - Master Limiter for mobile speakers (-14dB threshold, 4:1 ratio)
 * - One-tap Spot SFX timeline triggers
 */
@Composable
fun StorytellingAudioMixerPanel(
    settings: StoryAudioMixSettings,
    onUpdate: (StoryAudioMixSettings) -> Unit,
    onAddSpotSfx: (ProceduralSfxPreset) -> Unit
) {
    StudioPanel {
        StudioSectionTitle(
            title = "Storytelling Audio Mixer",
            subtitle = "48 kHz · De-esser 6.5kHz · 6% room warmth · Auto-ducked BGM"
        )
        Spacer(Modifier.height(8.dp))

        // Voice Engine selector
        Text("Voice Synthesis Engine", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(VoiceEngineMode.entries) { mode ->
                StudioSelectChip(
                    label = mode.displayName,
                    selected = settings.voiceEngineMode == mode,
                    accent = StudioAccentPrimary,
                    onClick = { onUpdate(settings.copy(voiceEngineMode = mode)) }
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // Language routing selector
        Text("Default Script Language", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(VoiceCastCatalog.SUPPORTED_LANGUAGES) { lang ->
                StudioSelectChip(
                    label = lang.label,
                    selected = settings.scriptLanguageTag == lang.code,
                    accent = StudioAccentPrimary,
                    onClick = { onUpdate(settings.copy(scriptLanguageTag = lang.code)) }
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // Acting / Delivery style
        Text("Default Acting Style", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(VoiceActingStyle.entries) { style ->
                StudioSelectChip(
                    label = style.displayName,
                    selected = settings.defaultActingStyle == style,
                    accent = StudioAccentSecondary,
                    onClick = { onUpdate(settings.copy(defaultActingStyle = style)) }
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // BGM Mood presets
        Text("Mood BGM Preset", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(BgmMoodPreset.entries) { mood ->
                StudioSelectChip(
                    label = mood.displayName,
                    selected = settings.bgmMood == mood,
                    accent = StudioAccentPrimary,
                    onClick = { onUpdate(settings.copy(bgmMood = mood, bgmVolume = if (mood == BgmMoodPreset.NONE) 0f else mood.defaultGain)) }
                )
            }
        }
        StudioSliderRow(
            label = "BGM Level",
            value = settings.bgmVolume,
            valueRange = 0f..1f,
            onValueChange = { onUpdate(settings.copy(bgmVolume = it)) },
            valueDisplay = "${(settings.bgmVolume * 100).toInt()}%"
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Auto-Ducking During Speech", style = MaterialTheme.typography.bodySmall, color = StudioTextPrimary, fontWeight = FontWeight.Medium)
                Text("Ducks BGM to ${(settings.duckedBgmGain * 100).toInt()}% over ${settings.duckRampMs}ms while actors talk", style = MaterialTheme.typography.labelSmall, color = StudioTextSecondary)
            }
            Switch(
                checked = settings.autoDuckingEnabled,
                onCheckedChange = { onUpdate(settings.copy(autoDuckingEnabled = it)) },
                modifier = Modifier.testTag("bgm_auto_duck_switch"),
                colors = SwitchDefaults.colors(checkedThumbColor = StudioAccentPrimary)
            )
        }

        Spacer(Modifier.height(8.dp))

        // Scene Ambience
        Text("Scene Ambience Layer", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(AmbiencePreset.entries) { amb ->
                StudioSelectChip(
                    label = amb.displayName,
                    selected = settings.ambiencePreset == amb,
                    accent = StudioAccentSecondary,
                    onClick = { onUpdate(settings.copy(ambiencePreset = amb, ambienceVolume = amb.defaultGain)) }
                )
            }
        }
        StudioSliderRow(
            label = "Ambience Level",
            value = settings.ambienceVolume,
            valueRange = 0f..0.4f,
            onValueChange = { onUpdate(settings.copy(ambienceVolume = it)) },
            valueDisplay = "${(settings.ambienceVolume * 100).toInt()}%"
        )

        Spacer(Modifier.height(6.dp))

        // Master Limiter
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = StudioElevatedPanel,
            border = BorderStroke(1.dp, StudioBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Master Limiter (Mobile Speakers)", style = MaterialTheme.typography.bodySmall, color = StudioTextPrimary, fontWeight = FontWeight.Medium)
                    Text("Threshold ${settings.limiterThresholdDb.toInt()}dB · Ratio ${settings.limiterRatio.toInt()}:1", style = MaterialTheme.typography.labelSmall, color = StudioTextSecondary)
                }
                Switch(
                    checked = settings.masterLimiterEnabled,
                    onCheckedChange = { onUpdate(settings.copy(masterLimiterEnabled = it)) },
                    modifier = Modifier.testTag("master_limiter_switch"),
                    colors = SwitchDefaults.colors(checkedThumbColor = StudioAccentPrimary)
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Spot SFX quick-add triggers
        Text("Tap to Insert Spot SFX at Playhead", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(
                listOf(
                    ProceduralSfxPreset.WHOOSH,
                    ProceduralSfxPreset.BOOM,
                    ProceduralSfxPreset.FOOTSTEP_WALK,
                    ProceduralSfxPreset.BELL,
                    ProceduralSfxPreset.SIREN,
                    ProceduralSfxPreset.GASP,
                    ProceduralSfxPreset.POP,
                    ProceduralSfxPreset.THUD,
                    ProceduralSfxPreset.SPLASH,
                    ProceduralSfxPreset.WIND
                )
            ) { preset ->
                StudioSelectChip(
                    label = preset.displayName,
                    selected = false,
                    accent = StudioAccentPrimary,
                    onClick = { onAddSpotSfx(preset) }
                )
            }
        }
    }
}
