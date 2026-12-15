package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.AccessoryType
import com.example.model.CharacterProfile
import com.example.model.HeldPropType
import com.example.model.OutfitBottomStyle
import com.example.model.OutfitPreset
import com.example.model.OutfitTopStyle
import com.example.model.SavedActorTemplate
import com.example.model.ShoeStyle
import com.example.ui.theme.StudioAccentPrimary
import com.example.ui.theme.StudioAccentSecondary
import com.example.ui.theme.StudioTextSecondary

/**
 * 100% Free Offline 3D Wardrobe & Fashion customization panel for the Actors screen:
 * - 7 one-tap Outfit Presets
 * - Top, Bottom, Footwear, and Held Prop selectors
 * - Multi-Accessory toggles (wear Sunglasses + Cap + Backpack + Headphones together!)
 * - Save/Load from Reusable Local Actor Library
 */
@Composable
fun WardrobeAndFashionPanel(
    character: CharacterProfile,
    savedActors: List<SavedActorTemplate>,
    onUpdateCharacter: (CharacterProfile) -> Unit,
    onSaveToLibrary: (CharacterProfile) -> Unit,
    onApplySavedActor: (SavedActorTemplate) -> Unit
) {
    val activeAccessories = character.resolvedAccessories.toSet()

    Column(modifier = Modifier.fillMaxWidth()) {
        StudioSectionTitle(
            title = "Wardrobe & Fashion (Free 3D)",
            subtitle = "Outfits · Multi-Accessories · Held Props · Local Actor Library"
        )
        Spacer(Modifier.height(8.dp))

        Text("Quick Outfit Presets", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(OutfitPreset.entries) { preset ->
                StudioSelectChip(
                    label = preset.displayName,
                    selected = character.outfitTop == preset.top && character.outfitBottom == preset.bottom,
                    accent = StudioAccentPrimary,
                    onClick = { onUpdateCharacter(preset.applyTo(character)) }
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        Text("Outfit Top", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(OutfitTopStyle.entries) { top ->
                StudioSelectChip(
                    label = top.displayName,
                    selected = character.outfitTop == top,
                    accent = StudioAccentPrimary,
                    onClick = { onUpdateCharacter(character.copy(outfitTop = top)) }
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        Text("Bottoms", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(OutfitBottomStyle.entries) { bottom ->
                StudioSelectChip(
                    label = bottom.displayName,
                    selected = character.outfitBottom == bottom,
                    accent = StudioAccentSecondary,
                    onClick = { onUpdateCharacter(character.copy(outfitBottom = bottom)) }
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        Text("Footwear", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(ShoeStyle.entries) { shoe ->
                StudioSelectChip(
                    label = shoe.displayName,
                    selected = character.shoeStyle == shoe,
                    accent = StudioAccentPrimary,
                    onClick = { onUpdateCharacter(character.copy(shoeStyle = shoe)) }
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        Text("Multi-Accessories (Pick Any Combination)", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(AccessoryType.entries.filter { it != AccessoryType.NONE }) { acc ->
                val worn = acc in activeAccessories
                StudioSelectChip(
                    label = acc.displayName,
                    selected = worn,
                    accent = StudioAccentSecondary,
                    onClick = {
                        val next = activeAccessories.toMutableList()
                        if (worn) next.remove(acc) else next.add(acc)
                        onUpdateCharacter(
                            character.copy(
                                accessory = next.firstOrNull() ?: AccessoryType.NONE,
                                accessories = next
                            )
                        )
                    }
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        Text("Held Prop (Right Hand)", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(HeldPropType.entries) { prop ->
                StudioSelectChip(
                    label = prop.displayName,
                    selected = character.heldProp == prop,
                    accent = StudioAccentPrimary,
                    onClick = { onUpdateCharacter(character.copy(heldProp = prop)) }
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { onSaveToLibrary(character) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("save_actor_library_button"),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = StudioAccentPrimary)
            ) {
                Text("Save Look to Actor Library", maxLines = 1)
            }
        }

        if (savedActors.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text("Load Saved Look", style = MaterialTheme.typography.labelMedium, color = StudioTextSecondary)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(savedActors) { tpl ->
                    StudioSelectChip(
                        label = tpl.displayName,
                        selected = false,
                        accent = StudioAccentSecondary,
                        onClick = { onApplySavedActor(tpl) }
                    )
                }
            }
        }
    }
}
