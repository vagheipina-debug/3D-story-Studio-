package com.example.ui.components

import android.opengl.GLSurfaceView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.engine3d.EvaluatedSceneFrame
import com.example.engine3d.StudioGLRenderer
import com.example.model.CharacterProfile
import com.example.model.EnvironmentPreset
import com.example.model.PreviewQuality
import com.example.model.ResolutionPreset
import com.example.model.StyleRenderConfig
import com.example.model.SubtitleAlignment
import com.example.model.SubtitleFontChoice
import com.example.model.SubtitleStyle
import com.example.ui.theme.DevanagariFontFamily
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StudioAccentPrimary
import com.example.ui.theme.StudioAccentSecondary
import com.example.ui.theme.StudioBgPrimary
import com.example.ui.theme.StudioBgSecondary
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioBorderHighlight
import com.example.ui.theme.StudioBorderStrong
import com.example.ui.theme.StudioElevatedPanel
import com.example.ui.theme.StudioGlassDark
import com.example.ui.theme.StudioPanelBg
import com.example.ui.theme.StudioStageGlow
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioSurfaceTop
import com.example.ui.theme.StudioTextMuted
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import androidx.compose.ui.graphics.Path

@Composable
fun StudioPanel(
    modifier: Modifier = Modifier,
    containerColor: Color = StudioPanelBg,
    contentPadding: PaddingValues = PaddingValues(12.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val topSheen = if (containerColor == StudioPanelBg) StudioSurfaceTop else containerColor
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(listOf(StudioBorderStrong, StudioBorder))
        ),
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .background(Brush.verticalGradient(listOf(topSheen, containerColor)))
                .padding(contentPadding),
            content = content
        )
    }
}

@Composable
fun CollapsibleStudioSection(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    badge: String? = null,
    icon: ImageVector? = null,
    initiallyExpanded: Boolean = true,
    containerColor: Color = StudioPanelBg,
    content: @Composable ColumnScope.() -> Unit
) {
    var expanded by remember(title) { mutableStateOf(initiallyExpanded) }
    val topSheen = if (containerColor == StudioPanelBg) StudioSurfaceTop else containerColor
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(listOf(StudioBorderStrong, StudioBorder))
        ),
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(topSheen, containerColor)))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (icon != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = StudioAccentPrimary.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, StudioAccentPrimary.copy(alpha = 0.30f))
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = StudioAccentPrimary,
                            modifier = Modifier.padding(6.dp).size(16.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = StudioTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (subtitle != null) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (badge != null) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = StudioAccentPrimary.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, StudioAccentPrimary.copy(alpha = 0.50f))
                    ) {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = StudioTextPrimary,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = if (expanded) "Collapse $title" else "Expand $title",
                    tint = StudioTextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    content = content
                )
            }
        }
    }
}

@Composable
fun StudioSectionTitle(
    title: String,
    subtitle: String? = null,
    trailing: @Composable (() -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = StudioTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailing != null) trailing()
    }
}

@Composable
fun StudioSelectChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    accent: Color = StudioAccentPrimary
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) accent.copy(alpha = 0.22f) else StudioElevatedPanel,
        animationSpec = tween(160),
        label = "chip_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) accent.copy(alpha = 0.90f) else StudioBorder,
        animationSpec = tween(160),
        label = "chip_border"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) StudioTextPrimary else StudioTextSecondary,
        animationSpec = tween(160),
        label = "chip_text"
    )

    Surface(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
        border = BorderStroke(if (selected) 1.25.dp else 1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) accent else StudioTextSecondary,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = textColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
fun StudioSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    valueDisplay: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = StudioBgSecondary,
                border = BorderStroke(1.dp, StudioBorder)
            ) {
                Text(
                    text = valueDisplay,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontFeatureSettings = "tnum"
                    ),
                    color = StudioTextPrimary,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = StudioTextPrimary,
                activeTrackColor = StudioAccentPrimary,
                inactiveTrackColor = StudioElevatedPanel
            ),
            modifier = Modifier.height(32.dp)
        )
    }
}

@Composable
fun StudioColorSwatches(
    label: String,
    selectedHex: String,
    swatches: List<String>,
    onSelect: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(swatches) { hex ->
                val color = parseHexColor(hex)
                val isSelected = selectedHex.equals(hex, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(color)
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) Color.White else StudioBorderStrong,
                            shape = CircleShape
                        )
                        .clickable { onSelect(hex) }
                )
            }
        }
    }
}

@Composable
fun WaveformBars(
    peaks: List<Float>,
    color: Color,
    modifier: Modifier = Modifier,
    progressFraction: Float = 0f
) {
    Canvas(modifier = modifier) {
        if (peaks.isEmpty()) return@Canvas
        val barWidth = (size.width / peaks.size).coerceAtLeast(2f)
        val gap = (barWidth * 0.28f).coerceAtLeast(1f)
        val drawW = (barWidth - gap).coerceAtLeast(1.5f)
        val midY = size.height / 2f
        peaks.forEachIndexed { idx, peak ->
            val x = idx * barWidth
            val h = (peak.coerceIn(0.08f, 1f) * size.height * 0.9f)
            val isActive = progressFraction > 0f && (idx.toFloat() / peaks.size) <= progressFraction
            drawRect(
                color = if (isActive) Color.White else color.copy(alpha = 0.85f),
                topLeft = Offset(x, midY - h / 2f),
                size = Size(drawW, h)
            )
        }
    }
}

/**
 * Live Hardware-Accelerated OpenGL ES 2.0 3D Viewport framed in 9:16, 16:9, or 1:1
 * with interactive touch orbit/pinch zoom, safe-area guides, camera HUD, and live subtitles.
 */
@Composable
fun StudioViewport3D(
    frame: EvaluatedSceneFrame?,
    resolution: ResolutionPreset,
    previewQuality: PreviewQuality,
    subtitleStyle: SubtitleStyle,
    showSafeArea: Boolean,
    isPlaying: Boolean,
    onOrbitDrag: (Float, Float) -> Unit,
    onPinchZoom: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val renderer = remember { StudioGLRenderer(turntableMode = false) }
    val glView = remember {
        GLSurfaceView(context).apply {
            setEGLContextClientVersion(2)
            setRenderer(renderer)
            // Stop unnecessary GPU rendering when idle; re-render only on frame/state updates
            renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
        }
    }

    LaunchedEffect(frame, previewQuality) {
        if (frame != null) {
            renderer.updateFrame(frame)
            glView.requestRender()
        }
    }

    DisposableEffect(glView) {
        glView.onResume()
        glView.requestRender()
        onDispose { glView.onPause() }
    }

    BoxWithConstraints(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.radialGradient(
                    colors = listOf(StudioStageGlow, StudioBgPrimary, StudioBgPrimary)
                )
            )
            .border(1.dp, StudioBorder, RoundedCornerShape(14.dp))
            .padding(vertical = 4.dp, horizontal = 4.dp)
            .testTag("studio_3d_viewport"),
        contentAlignment = Alignment.Center
    ) {
        val ratio = resolution.aspectRatio
        val frameModifier = if (maxWidth / maxHeight.coerceAtLeast(1.dp) > ratio) {
            Modifier.fillMaxHeight().aspectRatio(ratio)
        } else {
            Modifier.fillMaxWidth().aspectRatio(ratio)
        }

        Box(
            modifier = frameModifier
                .clip(RoundedCornerShape(12.dp))
                .border(
                    width = 1.25.dp,
                    brush = Brush.verticalGradient(listOf(StudioBorderHighlight, StudioBorderStrong)),
                    shape = RoundedCornerShape(12.dp)
                )
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        if (zoom != 1f) onPinchZoom(zoom)
                        if (pan.x != 0f || pan.y != 0f) onOrbitDrag(pan.x, pan.y)
                    }
                }
        ) {
            AndroidView(
                factory = { glView },
                modifier = Modifier.fillMaxSize()
            )

            // Toggleable Safe-Area Overlay Guides scaled for active aspect ratio (9:16 or 16:9)
            if (showSafeArea) {
                if (resolution.aspectLabel == "9:16") {
                    ShortsSafeZoneOverlay()
                } else {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val insetX = size.width * 0.05f
                        val insetY = size.height * 0.08f
                        drawRect(
                            color = Color.White.copy(alpha = 0.26f),
                            topLeft = Offset(insetX, insetY),
                            size = Size(size.width - insetX * 2, size.height - insetY * 2),
                            style = Stroke(width = 1.5f)
                        )
                    }
                }
            }

            if (frame != null) {
                WeatherParticleOverlay(
                    weather = frame.lighting.weather,
                    lighting = frame.lighting.preset,
                    timeSec = frame.timeSec
                )
            }

            // Clean Cinematic HUD Overlay (Camera preset + single-line Aspect • Resolution badge)
            if (frame != null) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = StudioGlassDark,
                        border = BorderStroke(1.dp, StudioBorderStrong),
                        modifier = Modifier.weight(1f, fill = false).padding(end = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Videocam,
                                contentDescription = "Active camera",
                                tint = StudioAccentPrimary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = frame.camera.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = StudioTextPrimary,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    HudBadge(
                        text = "${resolution.aspectLabel} • ${resolution.qualityTier.shortBadge}",
                        dotColor = if (isPlaying) StudioSuccess else StudioAccentPrimary
                    )
                }
            }

            // Dynamic Speed Lines Camera Overlay ([VFX: SPEED_LINES] or fast sprint)
            if (frame != null && frame.speedLinesIntensity > 0.01f) {
                val intensity = frame.speedLinesIntensity.coerceIn(0f, 1f)
                val phase = frame.timeSec
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.5f
                    val maxRadius = hypot(cx, cy)
                    val lineCount = 28
                    for (i in 0 until lineCount) {
                        val baseAngle = (i.toFloat() / lineCount) * (2f * PI.toFloat())
                        val flicker = ((sin(phase * 19f + i * 2.3f) + 1f) * 0.5f)
                        val innerFrac = 0.44f + flicker * 0.22f
                        val startR = maxRadius * innerFrac
                        val endR = maxRadius * 1.06f
                        val dirX = cos(baseAngle)
                        val dirY = sin(baseAngle)
                        val alpha = (intensity * (0.28f + 0.52f * flicker)).coerceIn(0f, 0.85f)
                        drawLine(
                            color = Color.White.copy(alpha = alpha),
                            start = Offset(cx + dirX * startR, cy + dirY * startR),
                            end = Offset(cx + dirX * endR, cy + dirY * endR),
                            strokeWidth = (1.8f + flicker * 2.6f)
                        )
                    }
                }
            }

            // Live Multi-Language Subtitle Overlay (Hindi / Gujarati / English)
            val currentFrame = frame
            if (subtitleStyle.visible && currentFrame != null && !currentFrame.activeSubtitle.isNullOrBlank()) {
                val fontFam = when (subtitleStyle.font) {
                    SubtitleFontChoice.DEVANAGARI -> DevanagariFontFamily
                    SubtitleFontChoice.GUJARATI -> GujaratiFontFamily
                    SubtitleFontChoice.MONO -> JetBrainsMonoFontFamily
                    SubtitleFontChoice.INTER -> InterFontFamily
                }
                val textAlign = when (subtitleStyle.alignment) {
                    SubtitleAlignment.LEFT -> TextAlign.Start
                    SubtitleAlignment.CENTER -> TextAlign.Center
                    SubtitleAlignment.RIGHT -> TextAlign.End
                }
                val rawSub = currentFrame.activeSubtitle.orEmpty()
                val baseTextColor = parseHexColor(subtitleStyle.textColorHex, Color.White)
                val wStart = currentFrame.activeWordStart
                val wEnd = currentFrame.activeWordEnd
                val styledSubtitle = buildAnnotatedString {
                    append(rawSub)
                    if (wStart in rawSub.indices && wEnd in (wStart + 1)..rawSub.length) {
                        addStyle(
                            style = SpanStyle(
                                color = Color(0xFFFFD166),
                                background = Color(0x44FFD166),
                                fontWeight = FontWeight.ExtraBold
                            ),
                            start = wStart,
                            end = wEnd
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth(subtitleStyle.maxWidthFraction.coerceIn(0.6f, 0.96f))
                        .padding(bottom = (this@BoxWithConstraints.maxHeight * subtitleStyle.bottomMarginFraction.coerceIn(0.05f, 0.35f)).coerceAtMost(96.dp))
                        .clip(RoundedCornerShape(8.dp))
                        .background(parseHexColor(subtitleStyle.bgColorHex, Color(0xC20B0D12)))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = styledSubtitle,
                        fontFamily = fontFam,
                        fontSize = subtitleStyle.fontSizeSp.coerceIn(12f, 28f).sp,
                        fontWeight = FontWeight.Bold,
                        color = baseTextColor,
                        textAlign = textAlign,
                        lineHeight = (subtitleStyle.fontSizeSp * subtitleStyle.lineSpacing).sp,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
fun CharacterTurntable3D(
    character: CharacterProfile?,
    yawDeg: Float,
    zoom: Float,
    onDragYaw: (Float) -> Unit,
    modifier: Modifier = Modifier,
    styleConfig: StyleRenderConfig = StyleRenderConfig()
) {
    val context = LocalContext.current
    val renderer = remember { StudioGLRenderer(turntableMode = true) }
    val glView = remember {
        GLSurfaceView(context).apply {
            setEGLContextClientVersion(2)
            setRenderer(renderer)
            renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        }
    }

    LaunchedEffect(character, styleConfig, yawDeg, zoom) {
        renderer.updatePreviewCharacter(character, styleConfig)
        renderer.turntableYawDeg = yawDeg
        renderer.turntableZoom = zoom
    }

    DisposableEffect(glView) {
        glView.onResume()
        onDispose { glView.onPause() }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, StudioBorderStrong, RoundedCornerShape(12.dp))
            .pointerInput(Unit) {
                detectDragGestures { _, dragAmount ->
                    onDragYaw(dragAmount.x * 0.65f)
                }
            }
            .testTag("character_turntable_3d")
    ) {
        AndroidView(factory = { glView }, modifier = Modifier.fillMaxSize())
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(8.dp),
            shape = RoundedCornerShape(6.dp),
            color = Color(0xAA0B0D12)
        ) {
            Text(
                text = "Drag to rotate 360° · ${character?.defaultAnimation?.displayName ?: "Idle"}",
                style = MaterialTheme.typography.labelSmall,
                color = StudioTextSecondary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
fun HudBadge(text: String, dotColor: Color? = null) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = StudioGlassDark,
        border = BorderStroke(1.dp, StudioBorderStrong)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (dotColor != null) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Medium
                ),
                color = StudioTextPrimary,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

/**
 * Stylized vector-drawn environment preview card art (no external network assets required).
 */
@Composable
fun EnvironmentThumbnailCanvas(
    preset: EnvironmentPreset,
    modifier: Modifier = Modifier
) {
    val (skyTop, skyBot, ground, accent) = when (preset) {
        EnvironmentPreset.MODERN_CITY -> listOf(Color(0xFF1F6FEB), Color(0xFF8FD3FE), Color(0xFF394150), Color(0xFF56CCF2))
        EnvironmentPreset.TOWN_SQUARE -> listOf(Color(0xFF282047), Color(0xFFD67054), Color(0xFF4F5768), Color(0xFFFFD685))
        EnvironmentPreset.VILLAGE -> listOf(Color(0xFF3C8CE7), Color(0xFF9AD9FA), Color(0xFF52A447), Color(0xFFD98850))
        EnvironmentPreset.CITY_STREET -> listOf(Color(0xFF0A1024), Color(0xFF1F2B4D), Color(0xFF1C2029), Color(0xFF6485FF))
        EnvironmentPreset.SCHOOL -> listOf(Color(0xFF2F67B8), Color(0xFF8EC5F0), Color(0xFF42734A), Color(0xFFB55D4C))
        EnvironmentPreset.CLASSROOM -> listOf(Color(0xFF33415C), Color(0xFF5C677D), Color(0xFF8F6B4E), Color(0xFF2E6F4E))
        EnvironmentPreset.POLICE_STATION -> listOf(Color(0xFF1E3257), Color(0xFF4C6894), Color(0xFF3A4150), Color(0xFF6485FF))
        EnvironmentPreset.MANSION -> listOf(Color(0xFF2B1F3F), Color(0xFFC9785C), Color(0xFF2D593A), Color(0xFFE6D8C3))
        EnvironmentPreset.OFFICE -> listOf(Color(0xFF1A2233), Color(0xFF2B3952), Color(0xFF394254), Color(0xFF6485FF))
        EnvironmentPreset.HOUSE_INTERIOR -> listOf(Color(0xFF463F57), Color(0xFF7D6B7D), Color(0xFF8C6245), Color(0xFFE07A5F))
        EnvironmentPreset.INDOOR_ROOM -> listOf(Color(0xFF252A38), Color(0xFF383F52), Color(0xFF6D5440), Color(0xFFFFE29A))
        EnvironmentPreset.SHOP -> listOf(Color(0xFF222B3D), Color(0xFF34415A), Color(0xFF4C5566), Color(0xFF35C98A))
        EnvironmentPreset.PARK -> listOf(Color(0xFF3A7BD5), Color(0xFF9BD4F5), Color(0xFF3A7B4B), Color(0xFF3CA2DC))
        EnvironmentPreset.BASKETBALL_COURT -> listOf(Color(0xFF361F4D), Color(0xFFE07A5F), Color(0xFFC86D4B), Color(0xFF3D85C6))
        EnvironmentPreset.MOUNTAIN -> listOf(Color(0xFF1D4E89), Color(0xFFA2D2FF), Color(0xFF488B49), Color(0xFFEBF5FF))
        EnvironmentPreset.CUSTOM_EMPTY -> listOf(Color(0xFF121722), Color(0xFF1D2434), Color(0xFF242B3B), Color(0xFF9B78FF))
        EnvironmentPreset.TRAIN_STATION -> listOf(Color(0xFF1F2A44), Color(0xFF5A6D8C), Color(0xFF4B5260), Color(0xFFF59E0B))
        EnvironmentPreset.BUSY_BAZAAR -> listOf(Color(0xFF4B2840), Color(0xFFE07A5F), Color(0xFF8C6F54), Color(0xFFF4A261))
        EnvironmentPreset.HOSPITAL_WARD -> listOf(Color(0xFF94A3B8), Color(0xFFCBD5E1), Color(0xFFDCE7EE), Color(0xFF48A9A6))
        EnvironmentPreset.COURTROOM -> listOf(Color(0xFF2C1D16), Color(0xFF4A3222), Color(0xFF6E4D37), Color(0xFFD4AF37))
        EnvironmentPreset.BANK_VAULT -> listOf(Color(0xFF0F172A), Color(0xFF1E293B), Color(0xFF334155), Color(0xFFF59E0B))
        EnvironmentPreset.SHOPPING_MALL -> listOf(Color(0xFF94A3B8), Color(0xFFE2E8F0), Color(0xFFCBD5E1), Color(0xFF3B82F6))
        EnvironmentPreset.CAFE_BAKERY -> listOf(Color(0xFF3F2E26), Color(0xFF7C563C), Color(0xFF5C3D2E), Color(0xFFFFD166))
        EnvironmentPreset.TV_NEWS_STUDIO -> listOf(Color(0xFF0A1024), Color(0xFF1E3A8A), Color(0xFF111827), Color(0xFF38BDF8))
        EnvironmentPreset.SCIENCE_LAB -> listOf(Color(0xFF0B1120), Color(0xFF172554), Color(0xFF1E293B), Color(0xFF10B981))
        EnvironmentPreset.LIBRARY -> listOf(Color(0xFF2B1810), Color(0xFF5C3A21), Color(0xFF6B4423), Color(0xFF10B981))
        EnvironmentPreset.COZY_BEDROOM -> listOf(Color(0xFF1D3557), Color(0xFF463F57), Color(0xFFA67C52), Color(0xFFFFE08A))
        EnvironmentPreset.MODERN_KITCHEN -> listOf(Color(0xFFCBD5E1), Color(0xFFF8FAFC), Color(0xFFE2E8F0), Color(0xFF0EA5E9))
        EnvironmentPreset.PARK_FOUNTAIN -> listOf(Color(0xFF2F80ED), Color(0xFF9CD4FA), Color(0xFF459154), Color(0xFF38BDF8))
        EnvironmentPreset.FOREST_CAMPFIRE -> listOf(Color(0xFF0A1229), Color(0xFF1E3A2F), Color(0xFF264D34), Color(0xFFF97316))
        EnvironmentPreset.MOUNTAIN_WATERFALL -> listOf(Color(0xFF1D4E89), Color(0xFFA2D2FF), Color(0xFF3B7A4B), Color(0xFF7DD3FC))
        EnvironmentPreset.BEACH_PIER -> listOf(Color(0xFF2D1B4E), Color(0xFFF48C06), Color(0xFF0284C7), Color(0xFFF4D58D))
        EnvironmentPreset.DESERT_RUINS -> listOf(Color(0xFF3B82C4), Color(0xFFFBD38D), Color(0xFFD4A373), Color(0xFFE6CCB2))
        EnvironmentPreset.VILLAGE_FARM -> listOf(Color(0xFF3B82F6), Color(0xFFBFDBFE), Color(0xFF5FA052), Color(0xFFB91C1C))
        EnvironmentPreset.HIGHWAY_BRIDGE -> listOf(Color(0xFF2A1B3D), Color(0xFFE07A5F), Color(0xFF334155), Color(0xFFE11D48))
        EnvironmentPreset.CYBERPUNK_ALLEY -> listOf(Color(0xFF090D16), Color(0xFF1E1B4B), Color(0xFF111827), Color(0xFFEC4899))
        EnvironmentPreset.MEDIEVAL_CASTLE -> listOf(Color(0xFF1E293B), Color(0xFF64748B), Color(0xFF3F5E4D), Color(0xFFB91C1C))
        EnvironmentPreset.SPACESHIP_BRIDGE -> listOf(Color(0xFF020617), Color(0xFF0F172A), Color(0xFF1E293B), Color(0xFF22D3EE))
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val horizonY = h * 0.64f

        // 1. Atmospheric sky gradient
        drawRect(
            brush = Brush.verticalGradient(listOf(skyTop, skyBot, skyBot.copy(alpha = 0.92f))),
            size = Size(w, horizonY)
        )

        // 2. Soft celestial sun / moon halo
        val sunCenter = Offset(w * 0.74f, h * 0.25f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = 0.45f), accent.copy(alpha = 0.22f), Color.Transparent),
                center = sunCenter,
                radius = w * 0.28f
            ),
            radius = w * 0.28f,
            center = sunCenter
        )
        drawCircle(
            color = Color(0xFFFFF4D6).copy(alpha = 0.88f),
            radius = (w * 0.055f).coerceAtLeast(4f),
            center = sunCenter
        )

        // 3. Distant atmospheric mountain / skyline silhouette
        val hillPath = Path().apply {
            moveTo(0f, horizonY)
            lineTo(w * 0.18f, horizonY - h * 0.18f)
            lineTo(w * 0.40f, horizonY - h * 0.08f)
            lineTo(w * 0.64f, horizonY - h * 0.24f)
            lineTo(w * 0.86f, horizonY - h * 0.11f)
            lineTo(w, horizonY - h * 0.16f)
            lineTo(w, horizonY)
            close()
        }
        drawPath(hillPath, color = Color(0xFF0E1320).copy(alpha = 0.34f))

        // 4. Stylized 3D extruded buildings (lit front face + shaded side face)
        fun drawStyledBlock(xFrac: Float, topFrac: Float, widthFrac: Float, faceColor: Color, windows: Boolean) {
            val bx = w * xFrac
            val by = h * topFrac
            val bw = w * widthFrac
            val bh = horizonY - by
            val sideW = bw * 0.24f
            // Front lit face
            drawRect(
                brush = Brush.verticalGradient(listOf(faceColor, faceColor.copy(alpha = 0.72f))),
                topLeft = Offset(bx, by),
                size = Size(bw - sideW, bh)
            )
            // Shaded right depth face
            drawRect(
                color = Color(0xFF0B0E17).copy(alpha = 0.48f),
                topLeft = Offset(bx + bw - sideW, by),
                size = Size(sideW, bh)
            )
            // Top rim highlight
            drawLine(
                color = Color.White.copy(alpha = 0.35f),
                start = Offset(bx, by),
                end = Offset(bx + bw - sideW, by),
                strokeWidth = 1.4f
            )
            if (windows && bh > 12f) {
                val cols = 2
                val rows = 3
                val padX = (bw - sideW) * 0.18f
                val cellW = ((bw - sideW) - padX * 3f) / cols
                val cellH = (bh * 0.11f).coerceAtLeast(2.5f)
                for (r in 0 until rows) {
                    for (c in 0 until cols) {
                        val wx = bx + padX + c * (cellW + padX)
                        val wy = by + bh * (0.18f + r * 0.24f)
                        if (wy + cellH < horizonY - 3f) {
                            drawRect(
                                color = Color(0xFFFFE7A8).copy(alpha = if ((r + c) % 2 == 0) 0.9f else 0.45f),
                                topLeft = Offset(wx, wy),
                                size = Size(cellW, cellH)
                            )
                        }
                    }
                }
            }
        }

        if (preset == EnvironmentPreset.CUSTOM_EMPTY) {
            // Minimalist 3D stage wireframe plinth for Blank Project
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.35f), Color.Transparent),
                    center = Offset(w * 0.5f, horizonY),
                    radius = w * 0.42f
                ),
                radius = w * 0.42f,
                center = Offset(w * 0.5f, horizonY)
            )
        } else {
            drawStyledBlock(0.10f, 0.34f, 0.20f, accent.copy(alpha = 0.90f), windows = true)
            drawStyledBlock(0.36f, 0.21f, 0.25f, Color(0xFF243047), windows = true)
            drawStyledBlock(0.67f, 0.39f, 0.21f, accent.copy(alpha = 0.72f), windows = false)
        }

        // 5. Ground plane with depth gradient + subtle 3D perspective grid lines
        drawRect(
            brush = Brush.verticalGradient(listOf(ground, Color(0xFF0A0D14))),
            topLeft = Offset(0f, horizonY),
            size = Size(w, h - horizonY)
        )
        // Horizon glow line
        drawLine(
            color = accent.copy(alpha = 0.55f),
            start = Offset(0f, horizonY),
            end = Offset(w, horizonY),
            strokeWidth = 1.4f
        )
        // Perspective ground grid lines receding to center vanishing point
        val vanishX = w * 0.5f
        for (i in -3..3) {
            val bottomX = vanishX + i * (w * 0.22f)
            drawLine(
                color = Color.White.copy(alpha = 0.11f),
                start = Offset(vanishX + i * (w * 0.045f), horizonY),
                end = Offset(bottomX, h),
                strokeWidth = 1f
            )
        }
        drawLine(
            color = Color.White.copy(alpha = 0.10f),
            start = Offset(0f, horizonY + (h - horizonY) * 0.45f),
            end = Offset(w, horizonY + (h - horizonY) * 0.45f),
            strokeWidth = 1f
        )

        // 6. Subtle bottom cinema vignette for crisp foreground contrast
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.Transparent, Color(0x55080A10)),
                startY = h * 0.55f,
                endY = h
            ),
            size = size
        )
    }
}

fun parseHexColor(hex: String, fallback: Color = StudioAccentPrimary): Color {
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Exception) {
        fallback
    }
}

fun formatTimecode(seconds: Float): String {
    val totalMs = (seconds.coerceAtLeast(0f) * 1000).toInt()
    val mins = totalMs / 60000
    val secs = (totalMs % 60000) / 1000
    val tenths = (totalMs % 1000) / 100
    return "%02d:%02d.%d".format(mins, secs, tenths)
}
