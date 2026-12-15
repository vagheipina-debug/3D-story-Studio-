package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.LightingPreset
import com.example.model.ScenePackEntry
import com.example.model.WeatherPreset
import com.example.ui.theme.StudioAccentPrimary
import com.example.ui.theme.StudioAccentSecondary
import com.example.ui.theme.StudioBgPrimary
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioElevatedPanel
import com.example.ui.theme.StudioPanelBg
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary

/**
 * Stylized vector thumbnail for any ScenePackEntry using its custom sky, horizon, ground, and accent colors.
 */
@Composable
fun ScenePackThumbnailCanvas(
    entry: ScenePackEntry,
    modifier: Modifier = Modifier
) {
    val skyTop = parseHexColor(entry.skyTopHex, Color(0xFF1F2A44))
    val horizon = parseHexColor(entry.horizonHex, Color(0xFF5A6D8C))
    val ground = parseHexColor(entry.groundHex, Color(0xFF394150))
    val accent = parseHexColor(entry.accentHex, StudioAccentPrimary)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawRect(Brush.verticalGradient(listOf(skyTop, horizon)), size = Size(w, h * 0.64f))
        drawRect(ground, topLeft = Offset(0f, h * 0.64f), size = Size(w, h * 0.36f))

        // Stylized low-poly skyline / silhouette blocks scaled to canvas size
        drawRect(accent.copy(alpha = 0.85f), topLeft = Offset(w * 0.10f, h * 0.34f), size = Size(w * 0.18f, h * 0.30f))
        drawRect(Color(0xFF161C28).copy(alpha = 0.82f), topLeft = Offset(w * 0.36f, h * 0.20f), size = Size(w * 0.24f, h * 0.44f))
        drawRect(accent.copy(alpha = 0.68f), topLeft = Offset(w * 0.68f, h * 0.36f), size = Size(w * 0.20f, h * 0.28f))

        // Warm lit accent windows
        drawRect(Color(0xFFFFE4A3).copy(alpha = 0.9f), topLeft = Offset(w * 0.42f, h * 0.29f), size = Size(w * 0.045f, h * 0.08f))
        drawRect(Color(0xFFFFE4A3).copy(alpha = 0.9f), topLeft = Offset(w * 0.50f, h * 0.29f), size = Size(w * 0.045f, h * 0.08f))

        // Subtle horizon highlight line
        drawRect(Color.White.copy(alpha = 0.16f), topLeft = Offset(0f, h * 0.635f), size = Size(w, 2f))
    }
}

/**
 * Preview & customize modal shown before applying a Scene Pack entry.
 */
@Composable
fun ScenePreviewDialog(
    entry: ScenePackEntry,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onDismiss: () -> Unit,
    onApply: (LightingPreset, WeatherPreset) -> Unit
) {
    var selectedLighting by remember(entry.id) { mutableStateOf(entry.defaultLighting) }
    var selectedWeather by remember(entry.id) { mutableStateOf(entry.defaultWeather) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .clip(RoundedCornerShape(18.dp)),
            color = StudioBgPrimary,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, StudioBorder)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(entry.name, style = MaterialTheme.typography.titleMedium, color = StudioTextPrimary, fontWeight = FontWeight.Bold)
                        Text(
                            "${entry.category.displayName} · ${entry.complexity.displayName} detail",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioAccentSecondary
                        )
                    }
                    IconButton(onClick = onToggleFavorite, modifier = Modifier.size(48.dp)) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = if (isFavorite) "Remove favorite" else "Add favorite",
                            tint = if (isFavorite) Color(0xFFFBBF24) else StudioTextSecondary
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = "Close preview", tint = StudioTextSecondary)
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(148.dp)
                        .clip(RoundedCornerShape(12.dp))
                ) {
                    ScenePackThumbnailCanvas(entry, Modifier.matchParentSize())
                    Surface(
                        color = StudioPanelBg.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = "${entry.defaultProps.size} modular prop(s) · Base: ${entry.basePreset.displayName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioTextPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Text(entry.description, style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Lighting Preset", style = MaterialTheme.typography.labelMedium, color = StudioTextPrimary)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(LightingPreset.entries) { lp ->
                            StudioSelectChip(
                                label = lp.displayName,
                                selected = selectedLighting == lp,
                                accent = StudioAccentPrimary,
                                onClick = { selectedLighting = lp }
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Weather", style = MaterialTheme.typography.labelMedium, color = StudioTextPrimary)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf(WeatherPreset.CLEAR, WeatherPreset.CLOUDY, WeatherPreset.RAIN, WeatherPreset.SNOW, WeatherPreset.FOG)) { wp ->
                            StudioSelectChip(
                                label = wp.displayName,
                                selected = selectedWeather == wp,
                                accent = StudioAccentSecondary,
                                onClick = { selectedWeather = wp }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = StudioTextSecondary)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onApply(selectedLighting, selectedWeather) },
                        modifier = Modifier.testTag("apply_scene_pack_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = StudioAccentPrimary)
                    ) {
                        Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Apply Scene")
                    }
                }
            }
        }
    }
}
