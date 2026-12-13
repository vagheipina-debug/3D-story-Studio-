package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Pets
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.CharacterCatalog
import com.example.data.CharacterCatalogCategory
import com.example.data.CharacterCatalogEntry
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StudioAccentPrimary
import com.example.ui.theme.StudioAccentSecondary
import com.example.ui.theme.StudioAccentTertiary
import com.example.ui.theme.StudioBgPrimary
import com.example.ui.theme.StudioBgSecondary
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioElevatedPanel
import com.example.ui.theme.StudioPanelBg
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioTextMuted
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary

@Composable
fun CharacterLibraryDialog(
    onDismiss: () -> Unit,
    onSelectEntry: (CharacterCatalogEntry) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(CharacterCatalogCategory.ALL) }

    val allEntries = remember { CharacterCatalog.ALL_ENTRIES }
    val categoryCounts = remember(allEntries) {
        CharacterCatalogCategory.entries.associateWith { cat ->
            if (cat == CharacterCatalogCategory.ALL) allEntries.size
            else allEntries.count { it.category == cat }
        }
    }

    val filteredEntries = remember(allEntries, searchQuery, selectedCategory) {
        val q = searchQuery.trim().lowercase()
        allEntries.filter { entry ->
            val matchesCat = selectedCategory == CharacterCatalogCategory.ALL || entry.category == selectedCategory
            val matchesQuery = q.isEmpty() ||
                entry.displayName.lowercase().contains(q) ||
                entry.scriptName.lowercase().contains(q) ||
                entry.subtitle.lowercase().contains(q) ||
                entry.species.displayName.lowercase().contains(q) ||
                entry.category.displayName.lowercase().contains(q)
            matchesCat && matchesQuery
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 640.dp)
                .fillMaxHeight(0.86f),
            shape = RoundedCornerShape(16.dp),
            color = StudioPanelBg,
            border = BorderStroke(1.dp, StudioBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Character & Animal Library",
                            style = MaterialTheme.typography.titleMedium,
                            color = StudioTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${filteredEntries.size} of ${allEntries.size} ready-made 3D actors & basic animals",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioTextSecondary
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("close_character_library_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close character library",
                            tint = StudioTextSecondary
                        )
                    }
                }

                // Search Bar
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            "Search 100+ characters & animals (Lion, Dog, Doctor, Wizard…)",
                            style = MaterialTheme.typography.bodySmall,
                            color = StudioTextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            tint = StudioAccentPrimary
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Clear search",
                                    tint = StudioTextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = StudioBgSecondary,
                        unfocusedContainerColor = StudioBgSecondary,
                        focusedBorderColor = StudioAccentPrimary,
                        unfocusedBorderColor = StudioBorder,
                        focusedTextColor = StudioTextPrimary,
                        unfocusedTextColor = StudioTextPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("character_library_search_input")
                )

                // Category Chips
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(CharacterCatalogCategory.entries) { cat ->
                        val count = categoryCounts[cat] ?: 0
                        StudioSelectChip(
                            label = "${cat.displayName} ($count)",
                            selected = selectedCategory == cat,
                            accent = if (cat == CharacterCatalogCategory.ANIMALS) StudioSuccess else StudioAccentPrimary,
                            onClick = { selectedCategory = cat },
                            modifier = Modifier.testTag("library_cat_${cat.name.lowercase()}")
                        )
                    }
                }

                HorizontalDivider(color = StudioBorder)

                // Grid of Characters & Animals
                if (filteredEntries.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No matching characters or animals found.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = StudioTextSecondary
                        )
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 152.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 8.dp)
                    ) {
                        items(filteredEntries, key = { it.id }) { entry ->
                            CharacterCatalogCard(
                                entry = entry,
                                onClick = { onSelectEntry(entry) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CharacterCatalogCard(
    entry: CharacterCatalogEntry,
    onClick: () -> Unit
) {
    val isAnimal = entry.species.isAnimal
    val primaryCol = parseHexColor(entry.primaryColorHex)
    val secondaryCol = parseHexColor(entry.secondaryColorHex)
    val accentCol = parseHexColor(entry.accentColorHex)

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = StudioElevatedPanel,
        border = BorderStroke(
            1.dp,
            if (isAnimal) StudioSuccess.copy(alpha = 0.45f) else StudioBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 104.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("catalog_entry_${entry.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Stylized Color Avatar Badge
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(primaryCol),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(12.dp)
                            .background(secondaryCol)
                    )
                    Icon(
                        imageVector = if (isAnimal) Icons.Outlined.Pets else Icons.Outlined.Person,
                        contentDescription = null,
                        tint = StudioBgPrimary.copy(alpha = 0.85f),
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Species / Add badge
                Column(horizontalAlignment = Alignment.End) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (isAnimal) StudioSuccess.copy(alpha = 0.18f) else StudioAccentSecondary.copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = if (isAnimal) "3D ANIMAL" else entry.category.displayName.substringBefore(" ").uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isAnimal) StudioSuccess else StudioAccentSecondary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Box(Modifier.size(7.dp).clip(CircleShape).background(primaryCol))
                        Box(Modifier.size(7.dp).clip(CircleShape).background(secondaryCol))
                        Box(Modifier.size(7.dp).clip(CircleShape).background(accentCol))
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = entry.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = StudioTextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = entry.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "[${entry.scriptName}]",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = StudioAccentTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        tint = StudioAccentPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Add",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioAccentPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
