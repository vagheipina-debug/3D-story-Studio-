package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.engine3d.ProceduralSurfaceGenerator
import com.example.model.GeometryPresetLibrary
import com.example.model.ProceduralMaterialPreset
import com.example.model.ProceduralObject
import com.example.model.SurfaceMode
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StudioAccentPrimary
import com.example.ui.theme.StudioAccentSecondary
import com.example.ui.theme.StudioBgPrimary
import com.example.ui.theme.StudioBgSecondary
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioPanelBg
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import kotlinx.coroutines.delay
import java.util.UUID
import kotlin.math.cos
import kotlin.math.sin

private enum class LabTab(val label: String) {
    PRESETS("Library (12)"),
    FORMULA("Formula"),
    MATERIAL("Material")
}

/**
 * Interactive mobile-friendly Procedural 3D Lab modal:
 * - 12 built-in math presets
 * - Safe expression Formula Editor (Cartesian, Polar, Spherical, Parametric)
 * - Real-time animated 3D preview with drag-to-orbit
 * - 8 Material presets & wireframe/opacity/speed/resolution controls
 * - One-tap Add to Scene
 */
@Composable
fun ProceduralLabDialog(
    initialObject: ProceduralObject = GeometryPresetLibrary.ALL_PRESETS.first(),
    onDismiss: () -> Unit,
    onAddToScene: (ProceduralObject) -> Unit
) {
    var editing by remember { mutableStateOf(initialObject.copy(id = UUID.randomUUID().toString())) }
    var activeTab by remember { mutableStateOf(LabTab.PRESETS) }
    var isPlaying by remember { mutableStateOf(true) }
    var timeSec by remember { mutableFloatStateOf(0f) }
    var yawDeg by remember { mutableFloatStateOf(32f) }
    var pitchDeg by remember { mutableFloatStateOf(24f) }

    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            delay(33L)
            timeSec += 0.033f
        }
    }

    val mesh = remember(editing, (timeSec * 30f).toInt()) {
        ProceduralSurfaceGenerator.generate(editing, timeSec)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .widthIn(max = 680.dp)
                .fillMaxHeight(0.92f),
            shape = RoundedCornerShape(16.dp),
            color = StudioPanelBg,
            border = BorderStroke(1.dp, StudioBorder)
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = StudioAccentSecondary)
                        Column {
                            Text(
                                text = "Procedural 3D Lab",
                                style = MaterialTheme.typography.titleMedium,
                                color = StudioTextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${editing.name} · ${editing.mode.shortLabel} · Res ${editing.resolution}",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioTextSecondary
                            )
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = "Close Procedural 3D Lab", tint = StudioTextSecondary)
                    }
                }

                // Interactive 3D Canvas Preview
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF0A0F1A))
                        .pointerInput(Unit) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                yawDeg = (yawDeg + dragAmount.x * 0.45f) % 360f
                                pitchDeg = (pitchDeg + dragAmount.y * 0.35f).coerceIn(-75f, 75f)
                            }
                        }
                ) {
                    val baseCol = parseHexColor(editing.baseColorHex)
                    val gradCol = parseHexColor(editing.gradientColorHex)
                    val yawRad = Math.toRadians(yawDeg.toDouble())
                    val pitchRad = Math.toRadians(pitchDeg.toDouble())
                    val cy = cos(yawRad).toFloat()
                    val sy = sin(yawRad).toFloat()
                    val cp = cos(pitchRad).toFloat()
                    val sp = sin(pitchRad).toFloat()

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cx = size.width * 0.5f
                        val cyScreen = size.height * 0.5f
                        val focal = minOf(size.width, size.height) * 0.85f

                        fun project(x: Float, y: Float, z: Float): Pair<Offset, Float> {
                            val rx = x * cy - z * sy
                            val rz1 = x * sy + z * cy
                            val ry = y * cp - rz1 * sp
                            val rz = y * sp + rz1 * cp + 4.4f
                            val inv = if (rz > 0.4f) focal / rz else focal / 0.4f
                            return Offset(cx + rx * inv, cyScreen - ry * inv) to rz
                        }

                        val projectedQuads = mesh.quads.map { q ->
                            val (s0, z0) = project(q.p0.x, q.p0.y, q.p0.z)
                            val (s1, z1) = project(q.p1.x, q.p1.y, q.p1.z)
                            val (s2, z2) = project(q.p2.x, q.p2.y, q.p2.z)
                            val (s3, z3) = project(q.p3.x, q.p3.y, q.p3.z)
                            Pair(arrayOf(s0, s1, s2, s3), (z0 + z1 + z2 + z3) * 0.25f) to q.heightNormalized
                        }.sortedByDescending { it.first.second }

                        for ((pair, h) in projectedQuads) {
                            val pts = pair.first
                            val path = Path().apply {
                                moveTo(pts[0].x, pts[0].y)
                                lineTo(pts[1].x, pts[1].y)
                                lineTo(pts[2].x, pts[2].y)
                                lineTo(pts[3].x, pts[3].y)
                                close()
                            }
                            val fillColor = lerp(baseCol, gradCol, h).copy(alpha = editing.opacity.coerceIn(0.25f, 1f))
                            if (!editing.wireframe) {
                                drawPath(path, fillColor)
                                drawPath(path, Color(0x33000000), style = Stroke(width = 0.8f))
                            } else {
                                drawPath(path, fillColor, style = Stroke(width = 1.4f))
                            }
                        }
                    }

                    // Playback overlay bar
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(Color(0xAA0A0F1A))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { isPlaying = !isPlaying }, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = StudioAccentPrimary
                                )
                            }
                            IconButton(onClick = { timeSec = 0f }, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Outlined.RestartAlt, contentDescription = "Reset animation", tint = StudioTextSecondary)
                            }
                            Text(
                                text = "t=${"%.1f".format(timeSec)}s",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = StudioTextSecondary
                            )
                        }
                        Text(
                            text = if (mesh.error != null) "Formula Error" else "${mesh.quads.size} quads · Drag to orbit",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (mesh.error != null) StudioError else StudioSuccess
                        )
                    }
                }

                // Tabs
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LabTab.entries.forEach { tab ->
                        StudioSelectChip(
                            label = tab.label,
                            selected = activeTab == tab,
                            onClick = { activeTab = tab }
                        )
                    }
                }

                HorizontalDivider(color = StudioBorder)

                // Body
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    when (activeTab) {
                        LabTab.PRESETS -> {
                            items(GeometryPresetLibrary.ALL_PRESETS, key = { it.id }) { preset ->
                                val selected = editing.name == preset.name
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) StudioAccentPrimary.copy(alpha = 0.14f) else StudioBgSecondary,
                                    border = BorderStroke(1.dp, if (selected) StudioAccentPrimary else StudioBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .testTag("lab_preset_${preset.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(preset.name, style = MaterialTheme.typography.titleSmall, color = StudioTextPrimary)
                                            Text(
                                                "${preset.mode.shortLabel} · ${preset.materialPreset.displayName}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = StudioTextSecondary
                                            )
                                        }
                                        TextButton(onClick = {
                                            editing = preset.copy(id = UUID.randomUUID().toString())
                                            timeSec = 0f
                                        }) {
                                            Text(if (selected) "Active" else "Load", color = StudioAccentPrimary)
                                        }
                                    }
                                }
                            }
                        }

                        LabTab.FORMULA -> {
                            item {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(SurfaceMode.entries) { m ->
                                        StudioSelectChip(
                                            label = m.shortLabel,
                                            selected = editing.mode == m,
                                            onClick = { editing = editing.copy(mode = m) }
                                        )
                                    }
                                }
                            }
                            if (editing.mode == SurfaceMode.PARAMETRIC) {
                                item {
                                    FormulaField("x(u, v, t) =", editing.formulaX) { editing = editing.copy(formulaX = it) }
                                }
                                item {
                                    FormulaField("y(u, v, t) =", editing.formulaY) { editing = editing.copy(formulaY = it) }
                                }
                            }
                            item {
                                val label = when (editing.mode) {
                                    SurfaceMode.CARTESIAN -> "z(x, y, t) ="
                                    SurfaceMode.POLAR -> "z(r, phi, t) ="
                                    SurfaceMode.SPHERICAL -> "r(theta, phi, t) ="
                                    SurfaceMode.PARAMETRIC -> "z(u, v, t) ="
                                }
                                FormulaField(label, editing.formulaZ) { editing = editing.copy(formulaZ = it) }
                                mesh.error?.let { err ->
                                    Spacer(Modifier.height(4.dp))
                                    Text(err, style = MaterialTheme.typography.labelSmall, color = StudioError)
                                }
                            }
                            item {
                                StudioSliderRow(
                                    label = "Resolution",
                                    value = editing.resolution.toFloat(),
                                    valueRange = 8f..28f,
                                    onValueChange = { editing = editing.copy(resolution = it.toInt()) },
                                    valueDisplay = "${editing.resolution}×${editing.resolution}"
                                )
                            }
                            item {
                                StudioSliderRow(
                                    label = "Anim Speed",
                                    value = editing.animationSpeed,
                                    valueRange = 0f..3f,
                                    onValueChange = { editing = editing.copy(animationSpeed = it) },
                                    valueDisplay = "${"%.1f".format(editing.animationSpeed)}×"
                                )
                            }
                        }

                        LabTab.MATERIAL -> {
                            item {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(ProceduralMaterialPreset.entries) { mat ->
                                        StudioSelectChip(
                                            label = mat.displayName,
                                            selected = editing.materialPreset == mat,
                                            onClick = {
                                                editing = editing.copy(
                                                    materialPreset = mat,
                                                    baseColorHex = mat.baseHex,
                                                    gradientColorHex = mat.gradientHex,
                                                    opacity = mat.opacity,
                                                    emissiveIntensity = mat.emissive,
                                                    wireframe = mat.wireframe
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Wireframe Mode", style = MaterialTheme.typography.bodySmall, color = StudioTextPrimary)
                                    Switch(
                                        checked = editing.wireframe,
                                        onCheckedChange = { editing = editing.copy(wireframe = it) },
                                        colors = SwitchDefaults.colors(checkedThumbColor = StudioBgPrimary, checkedTrackColor = StudioAccentPrimary)
                                    )
                                }
                            }
                            item {
                                StudioSliderRow(
                                    label = "Opacity",
                                    value = editing.opacity,
                                    valueRange = 0.25f..1f,
                                    onValueChange = { editing = editing.copy(opacity = it) },
                                    valueDisplay = "${(editing.opacity * 100).toInt()}%"
                                )
                            }
                            item {
                                StudioSliderRow(
                                    label = "Scale",
                                    value = editing.scale,
                                    valueRange = 0.3f..2.2f,
                                    onValueChange = { editing = editing.copy(scale = it) },
                                    valueDisplay = "${"%.2f".format(editing.scale)}×"
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = StudioBorder)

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
                        onClick = { onAddToScene(editing) },
                        enabled = mesh.error == null,
                        colors = ButtonDefaults.buttonColors(containerColor = StudioAccentPrimary),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(44.dp).testTag("lab_add_to_scene_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, tint = StudioBgPrimary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add to Scene", color = StudioBgPrimary, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun FormulaField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodySmall.copy(
            fontFamily = JetBrainsMonoFontFamily,
            color = StudioTextPrimary
        ),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = StudioBgSecondary,
            unfocusedContainerColor = StudioBgSecondary,
            focusedBorderColor = StudioAccentPrimary,
            unfocusedBorderColor = StudioBorder
        ),
        modifier = Modifier.fillMaxWidth()
    )
}
