package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.AccessoryType
import com.example.model.AnimationState
import com.example.model.BodyProportionPreset
import com.example.model.CharacterProfile
import com.example.model.CharacterSpecies
import com.example.model.EyeStyle
import com.example.model.FacialExpression
import com.example.model.HairStyle
import com.example.model.HeadProportionPreset
import com.example.model.MouthStyle
import com.example.model.AiImportFocus
import com.example.model.OutfitColorPreset
import com.example.ui.components.AiImportDialog
import com.example.ui.components.CharacterLibraryDialog
import com.example.ui.components.CharacterTurntable3D
import com.example.ui.components.CharacterVoiceInspectorContent
import com.example.ui.components.StudioColorSwatches
import com.example.ui.components.StudioPanel
import com.example.ui.components.StudioSelectChip
import com.example.ui.components.StudioSliderRow
import com.example.ui.theme.StudioAccentPrimary
import com.example.ui.theme.StudioAccentSecondary
import com.example.ui.theme.StudioBgPrimary
import com.example.ui.theme.StudioBgSecondary
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioElevatedPanel
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import com.example.viewmodel.StudioUiState
import com.example.viewmodel.StudioViewModel

private enum class CharCategory(val label: String) {
    STYLE("Face & Gear"),
    COLORS("Outfits & Colors"),
    BODY("Proportions"),
    ANIMATE("Pose & Face"),
    VOICE("Voice")
}

private val SKIN_SWATCHES = listOf("#F5D3B3", "#E8B892", "#D89E72", "#B87A52", "#8C5435", "#5C3522")
private val HAIR_SWATCHES = listOf("#1B191C", "#3B281E", "#6B4423", "#B98B48", "#D9D9E0", "#9B78FF", "#B83B5E", "#00D2FF")
private val OUTFIT_SWATCHES = listOf("#B83B5E", "#3C6EF2", "#35C98A", "#9B78FF", "#F2B85B", "#2B3548", "#1F2636", "#EAEFF7", "#C97B4B", "#FF595E", "#00B8D9")

@Composable
fun CharacterCreatorScreen(
    state: StudioUiState,
    viewModel: StudioViewModel,
    onUploadCharacterVoice: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val project = state.activeProject ?: return
    val selectedChar = project.characters.firstOrNull { it.id == state.selectedCharacterId }
        ?: project.characters.firstOrNull()

    var turntableYaw by remember { mutableFloatStateOf(24f) }
    var turntableZoom by remember { mutableFloatStateOf(3.5f) }
    var activeCategory by remember { mutableStateOf(CharCategory.STYLE) }
    var showAddPresetDialog by remember { mutableStateOf(false) }
    var showAiCharImportDialog by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = modifier.fillMaxSize().background(StudioBgPrimary)) {
        val isWide = maxWidth >= 760.dp

        if (isWide) {
            Row(
                modifier = Modifier.fillMaxSize().padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(0.45f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CharacterRosterBar(project.characters, selectedChar, viewModel, { showAddPresetDialog = true }, { showAiCharImportDialog = true })
                    CharacterTurntable3D(
                        character = selectedChar,
                        yawDeg = turntableYaw,
                        zoom = turntableZoom,
                        onDragYaw = { turntableYaw = (turntableYaw + it) % 360f },
                        styleConfig = project.styleConfig,
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                    TurntableViewControls(
                        onFront = { turntableYaw = 0f },
                        onSide = { turntableYaw = 82f },
                        onBack = { turntableYaw = 180f },
                        zoom = turntableZoom,
                        onZoomChange = { turntableZoom = it }
                    )
                }
                StudioPanel(modifier = Modifier.weight(0.55f).fillMaxHeight()) {
                    if (selectedChar != null) {
                        CharacterInspectorPanel(selectedChar, state, activeCategory, { activeCategory = it }, viewModel, onUploadCharacterVoice)
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CharacterRosterBar(project.characters, selectedChar, viewModel, { showAddPresetDialog = true }, { showAiCharImportDialog = true })
                CharacterTurntable3D(
                    character = selectedChar,
                    yawDeg = turntableYaw,
                    zoom = turntableZoom,
                    onDragYaw = { turntableYaw = (turntableYaw + it) % 360f },
                    styleConfig = project.styleConfig,
                    modifier = Modifier.fillMaxWidth().height(235.dp)
                )
                TurntableViewControls(
                    onFront = { turntableYaw = 0f },
                    onSide = { turntableYaw = 82f },
                    onBack = { turntableYaw = 180f },
                    zoom = turntableZoom,
                    onZoomChange = { turntableZoom = it }
                )
                StudioPanel(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (selectedChar != null) {
                        CharacterInspectorPanel(selectedChar, state, activeCategory, { activeCategory = it }, viewModel, onUploadCharacterVoice)
                    } else {
                        Text("Tap + Add to create your first 3D character.", color = StudioTextSecondary)
                    }
                }
            }
        }
    }

    if (showAddPresetDialog) {
        CharacterLibraryDialog(
            onDismiss = { showAddPresetDialog = false },
            onSelectEntry = { entry ->
                viewModel.addCharacterFromCatalog(entry)
                showAddPresetDialog = false
            }
        )
    }

    if (showAiCharImportDialog) {
        AiImportDialog(
            existingCharacters = project.characters,
            initialFocus = AiImportFocus.CHARACTER_ONLY,
            onDismiss = { showAiCharImportDialog = false },
            onNotify = { viewModel.showToast(it) },
            onConfirmImport = { preview, _, createNewIds ->
                viewModel.importAiBundle(preview, replaceExisting = false, createNewIds = createNewIds)
                showAiCharImportDialog = false
            }
        )
    }
}

@Composable
private fun CharacterRosterBar(
    characters: List<CharacterProfile>,
    selectedChar: CharacterProfile?,
    viewModel: StudioViewModel,
    onAddClick: () -> Unit,
    onPasteAiCharClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LazyRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(characters, key = { it.id }) { ch ->
                StudioSelectChip(
                    label = ch.name,
                    selected = ch.id == selectedChar?.id,
                    onClick = { viewModel.selectCharacter(ch.id) }
                )
            }
            item {
                StudioSelectChip(
                    label = "Library (100+)",
                    selected = true,
                    icon = Icons.Filled.Add,
                    accent = StudioAccentSecondary,
                    onClick = onAddClick,
                    modifier = Modifier.testTag("add_character_button")
                )
            }
            item {
                StudioSelectChip(
                    label = "Paste AI",
                    selected = false,
                    icon = Icons.Outlined.AutoAwesome,
                    accent = StudioAccentPrimary,
                    onClick = onPasteAiCharClick,
                    modifier = Modifier.testTag("paste_ai_character_button")
                )
            }
        }
        if (selectedChar != null) {
            IconButton(onClick = { viewModel.duplicateCharacter(selectedChar) }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Outlined.ContentCopy, contentDescription = "Duplicate character", tint = StudioTextSecondary, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = { viewModel.resetCharacterAppearance(selectedChar) }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Outlined.RestartAlt, contentDescription = "Reset appearance", tint = StudioTextSecondary, modifier = Modifier.size(18.dp))
            }
            if (characters.size > 1) {
                IconButton(onClick = { viewModel.deleteCharacter(selectedChar.id) }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Outlined.Delete, contentDescription = "Delete character", tint = StudioError, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun TurntableViewControls(
    onFront: () -> Unit,
    onSide: () -> Unit,
    onBack: () -> Unit,
    zoom: Float,
    onZoomChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        StudioSelectChip(label = "Front", selected = false, onClick = onFront)
        StudioSelectChip(label = "Side", selected = false, onClick = onSide)
        StudioSelectChip(label = "Back", selected = false, onClick = onBack)
        Spacer(Modifier.width(4.dp))
        StudioSliderRow(
            label = "Zoom",
            value = zoom,
            valueRange = 2.2f..5.2f,
            onValueChange = onZoomChange,
            valueDisplay = "${"%.1f".format(zoom)}m",
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun CharacterInspectorPanel(
    char: CharacterProfile,
    state: StudioUiState,
    category: CharCategory,
    onSelectCategory: (CharCategory) -> Unit,
    viewModel: StudioViewModel,
    onUploadCharacterVoice: (String) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Name & Alias input
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = char.name,
                onValueChange = { viewModel.updateCharacter(char.copy(name = it.uppercase().take(18)), recordUndo = false) },
                label = { Text("Script Name") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = StudioBgSecondary,
                    unfocusedContainerColor = StudioBgSecondary,
                    focusedBorderColor = StudioAccentPrimary,
                    unfocusedBorderColor = StudioBorder,
                    focusedTextColor = StudioTextPrimary,
                    unfocusedTextColor = StudioTextPrimary
                ),
                modifier = Modifier.weight(1f).testTag("character_name_input")
            )
            OutlinedTextField(
                value = char.alias,
                onValueChange = { viewModel.updateCharacter(char.copy(alias = it.take(16)), recordUndo = false) },
                label = { Text("Alias") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = StudioBgSecondary,
                    unfocusedContainerColor = StudioBgSecondary,
                    focusedBorderColor = StudioAccentPrimary,
                    unfocusedBorderColor = StudioBorder,
                    focusedTextColor = StudioTextPrimary,
                    unfocusedTextColor = StudioTextPrimary
                ),
                modifier = Modifier.weight(0.8f)
            )
        }

        // Category tabs
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(CharCategory.entries) { cat ->
                StudioSelectChip(
                    label = cat.label,
                    selected = category == cat,
                    onClick = { onSelectCategory(cat) }
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 12.dp)
        ) {
            when (category) {
                CharCategory.STYLE -> {
                    item {
                        Text("Species / 3D Animal Form (${CharacterSpecies.entries.size - 1} Animals + Human)", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
                        Spacer(Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(CharacterSpecies.entries) { sp ->
                                StudioSelectChip(
                                    label = sp.displayName,
                                    selected = char.species == sp,
                                    accent = if (sp.isAnimal) StudioAccentSecondary else StudioAccentPrimary,
                                    onClick = { viewModel.setCharacterSpecies(char, sp) },
                                    modifier = Modifier.testTag("species_chip_${sp.name.lowercase()}")
                                )
                            }
                        }
                    }
                    item {
                        Text("Eye Style", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
                        Spacer(Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(EyeStyle.entries) { eye ->
                                StudioSelectChip(
                                    label = eye.displayName,
                                    selected = char.eyeStyle == eye,
                                    onClick = { viewModel.updateCharacter(char.copy(eyeStyle = eye)) }
                                )
                            }
                        }
                    }
                    item {
                        Text("Mouth Style", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
                        Spacer(Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(MouthStyle.entries) { mouth ->
                                StudioSelectChip(
                                    label = mouth.displayName,
                                    selected = char.mouthStyle == mouth,
                                    accent = StudioAccentSecondary,
                                    onClick = { viewModel.updateCharacter(char.copy(mouthStyle = mouth)) }
                                )
                            }
                        }
                    }
                    item {
                        Text("Hair & Headgear", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
                        Spacer(Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(HairStyle.entries) { hair ->
                                StudioSelectChip(
                                    label = hair.displayName,
                                    selected = char.hairStyle == hair,
                                    onClick = { viewModel.updateCharacter(char.copy(hairStyle = hair)) }
                                )
                            }
                        }
                    }
                    item {
                        Text("Accessories", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
                        Spacer(Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(AccessoryType.entries) { acc ->
                                StudioSelectChip(
                                    label = acc.displayName,
                                    selected = char.accessory == acc,
                                    accent = StudioAccentSecondary,
                                    onClick = { viewModel.updateCharacter(char.copy(accessory = acc)) }
                                )
                            }
                        }
                    }
                    item {
                        val ctx = androidx.compose.ui.platform.LocalContext.current
                        val libraryStore = remember(ctx) { com.example.model.LocalCreatorLibraryStore(ctx) }
                        var savedActors by remember { mutableStateOf(libraryStore.loadSavedActors()) }
                        Spacer(Modifier.height(8.dp))
                        com.example.ui.components.WardrobeAndFashionPanel(
                            character = char,
                            savedActors = savedActors,
                            onUpdateCharacter = { viewModel.updateCharacter(it) },
                            onSaveToLibrary = { toSave ->
                                libraryStore.saveActor(
                                    com.example.model.SavedActorTemplate(
                                        displayName = toSave.name.ifBlank { "Actor" },
                                        profile = toSave
                                    )
                                )
                                savedActors = libraryStore.loadSavedActors()
                            },
                            onApplySavedActor = { tpl ->
                                viewModel.updateCharacter(
                                    char.copy(
                                        skinColorHex = tpl.profile.skinColorHex,
                                        hairColorHex = tpl.profile.hairColorHex,
                                        eyeColorHex = tpl.profile.eyeColorHex,
                                        shirtColorHex = tpl.profile.shirtColorHex,
                                        pantsColorHex = tpl.profile.pantsColorHex,
                                        shoesColorHex = tpl.profile.shoesColorHex,
                                        accentColorHex = tpl.profile.accentColorHex,
                                        hairStyle = tpl.profile.hairStyle,
                                        accessory = tpl.profile.accessory,
                                        accessories = tpl.profile.accessories,
                                        outfitTop = tpl.profile.outfitTop,
                                        outfitBottom = tpl.profile.outfitBottom,
                                        shoeStyle = tpl.profile.shoeStyle,
                                        heldProp = tpl.profile.heldProp
                                    )
                                )
                            }
                        )
                    }
                }

                CharCategory.COLORS -> {
                    item {
                        Text("Outfit Color Presets", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
                        Spacer(Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(OutfitColorPreset.entries) { preset ->
                                val isMatch = char.shirtColorHex.equals(preset.shirtHex, ignoreCase = true)
                                StudioSelectChip(
                                    label = preset.displayName,
                                    selected = isMatch,
                                    accent = StudioAccentSecondary,
                                    onClick = { viewModel.applyOutfitPreset(char, preset) }
                                )
                            }
                        }
                    }
                    item {
                        StudioColorSwatches("Skin Tone", char.skinColorHex, SKIN_SWATCHES) {
                            viewModel.updateCharacter(char.copy(skinColorHex = it))
                        }
                    }
                    item {
                        StudioColorSwatches("Hair Color", char.hairColorHex, HAIR_SWATCHES) {
                            viewModel.updateCharacter(char.copy(hairColorHex = it))
                        }
                    }
                    item {
                        StudioColorSwatches("Shirt / Jacket", char.shirtColorHex, OUTFIT_SWATCHES) {
                            viewModel.updateCharacter(char.copy(shirtColorHex = it))
                        }
                    }
                    item {
                        StudioColorSwatches("Collar & Trim Accent", char.accentColorHex, OUTFIT_SWATCHES) {
                            viewModel.updateCharacter(char.copy(accentColorHex = it))
                        }
                    }
                    item {
                        StudioColorSwatches("Pants / Trousers", char.pantsColorHex, OUTFIT_SWATCHES) {
                            viewModel.updateCharacter(char.copy(pantsColorHex = it))
                        }
                    }
                    item {
                        StudioColorSwatches("Shoes", char.shoesColorHex, OUTFIT_SWATCHES) {
                            viewModel.updateCharacter(char.copy(shoesColorHex = it))
                        }
                    }
                    item {
                        StudioColorSwatches("Accessory / Cap Color", char.accessoryColorHex, OUTFIT_SWATCHES) {
                            viewModel.updateCharacter(char.copy(accessoryColorHex = it))
                        }
                    }
                }

                CharCategory.BODY -> {
                    item {
                        Text("Head Proportion Presets", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
                        Spacer(Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(HeadProportionPreset.entries) { hp ->
                                StudioSelectChip(
                                    label = hp.displayName,
                                    selected = kotlin.math.abs(char.headScale - hp.headScale) < 0.03f,
                                    onClick = { viewModel.applyHeadPreset(char, hp) }
                                )
                            }
                        }
                    }
                    item {
                        Text("Body Proportion Presets", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
                        Spacer(Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(BodyProportionPreset.entries) { bp ->
                                StudioSelectChip(
                                    label = bp.displayName,
                                    selected = kotlin.math.abs(char.torsoWidth - bp.torsoWidth) < 0.04f &&
                                        kotlin.math.abs(char.limbLength - bp.limbLength) < 0.04f,
                                    accent = StudioAccentSecondary,
                                    onClick = { viewModel.applyBodyPreset(char, bp) }
                                )
                            }
                        }
                    }
                    item {
                        StudioSliderRow(
                            label = "Overall Height Scale",
                            value = char.scale,
                            valueRange = 0.72f..1.40f,
                            onValueChange = { viewModel.updateCharacter(char.copy(scale = it), recordUndo = false) },
                            valueDisplay = "${"%.2f".format(char.scale)}x"
                        )
                        StudioSliderRow(
                            label = "Head Scale",
                            value = char.headScale,
                            valueRange = 0.82f..1.35f,
                            onValueChange = { viewModel.updateCharacter(char.copy(headScale = it), recordUndo = false) },
                            valueDisplay = "${"%.2f".format(char.headScale)}x"
                        )
                        StudioSliderRow(
                            label = "Torso Build Width",
                            value = char.torsoWidth,
                            valueRange = 0.80f..1.30f,
                            onValueChange = { viewModel.updateCharacter(char.copy(torsoWidth = it), recordUndo = false) },
                            valueDisplay = "${"%.2f".format(char.torsoWidth)}x"
                        )
                        StudioSliderRow(
                            label = "Limb Length",
                            value = char.limbLength,
                            valueRange = 0.82f..1.25f,
                            onValueChange = { viewModel.updateCharacter(char.copy(limbLength = it), recordUndo = false) },
                            valueDisplay = "${"%.2f".format(char.limbLength)}x"
                        )
                    }
                }

                CharCategory.ANIMATE -> {
                    item {
                        Text("Preview Animation", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
                        Spacer(Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(AnimationState.entries) { anim ->
                                StudioSelectChip(
                                    label = anim.displayName,
                                    selected = char.defaultAnimation == anim,
                                    onClick = { viewModel.updateCharacter(char.copy(defaultAnimation = anim)) }
                                )
                            }
                        }
                    }
                    item {
                        Text("Facial Expression", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
                        Spacer(Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(FacialExpression.entries) { expr ->
                                StudioSelectChip(
                                    label = expr.displayName,
                                    selected = char.expression == expr,
                                    accent = StudioAccentSecondary,
                                    onClick = { viewModel.updateCharacter(char.copy(expression = expr)) }
                                )
                            }
                        }
                    }
                    item {
                        StudioSliderRow(
                            label = "Animation Speed",
                            value = char.animationSpeed,
                            valueRange = 0.4f..2.0f,
                            onValueChange = { viewModel.updateCharacter(char.copy(animationSpeed = it), recordUndo = false) },
                            valueDisplay = "${"%.1f".format(char.animationSpeed)}x"
                        )
                    }
                }

                CharCategory.VOICE -> {
                    item {
                        CharacterVoiceInspectorContent(
                            char = char,
                            state = state,
                            viewModel = viewModel,
                            onUploadCharacterVoice = onUploadCharacterVoice
                        )
                    }
                }
            }
        }
    }
}
