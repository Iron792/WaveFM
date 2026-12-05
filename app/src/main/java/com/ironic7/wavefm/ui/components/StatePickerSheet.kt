package com.ironic7.wavefm.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ironic7.wavefm.R
import com.ironic7.wavefm.data.IndianStates
import com.ironic7.wavefm.model.ImmutableMap
import com.ironic7.wavefm.ui.icons.WaveFmIcons
import com.ironic7.wavefm.ui.theme.FrequencyMonoLabelStyle

/**
 * Compact contextual state selector bar displayed beneath category chips
 * when the Regional filter is active in the Radio Directory.
 */
@Composable
fun StateSelectorBar(
    selectedState: String,
    stationCount: Int,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isSpecificState = selectedState != IndianStates.ALL_STATES
    val onAccentColor = if (accentColor.luminance() > 0.42f) Color(0xFF101216) else Color.White

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 4.dp)
            .heightIn(min = 48.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("state_selector_bar"),
        shape = MaterialTheme.shapes.medium,
        color = if (isSpecificState) {
            accentColor.copy(alpha = 0.14f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (isSpecificState) {
                accentColor.copy(alpha = 0.65f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = WaveFmIcons.LocationPin,
                    contentDescription = stringResource(R.string.cd_select_state),
                    tint = accentColor,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.state_selector_label, selectedState),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (isSpecificState) {
                        accentColor
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                ) {
                    Text(
                        text = stationCount.toString(),
                        style = FrequencyMonoLabelStyle,
                        color = if (isSpecificState) {
                            onAccentColor
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
                Icon(
                    imageVector = WaveFmIcons.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/**
 * Searchable Material 3 bottom sheet listing "All States" followed by all 28 Indian States
 * and 8 Union Territories with station count badges.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatePickerBottomSheet(
    selectedState: String,
    regionalAllStatesCount: Int,
    stateStationCounts: ImmutableMap<String, Int>,
    accentColor: Color,
    onSelectState: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by remember { mutableStateOf("") }

    val trimmed = searchQuery.trim()
    val showAllStates = remember(trimmed) {
        trimmed.isEmpty() ||
            IndianStates.ALL_STATES.contains(trimmed, ignoreCase = true) ||
            "india".contains(trimmed, ignoreCase = true)
    }
    val filteredStates = remember(trimmed) {
        if (trimmed.isEmpty()) {
            IndianStates.states
        } else {
            IndianStates.states.filter { it.contains(trimmed, ignoreCase = true) }
        }
    }
    val filteredUts = remember(trimmed) {
        if (trimmed.isEmpty()) {
            IndianStates.unionTerritories
        } else {
            IndianStates.unionTerritories.filter { it.contains(trimmed, ignoreCase = true) }
        }
    }
    val hasAnyResult = showAllStates || filteredStates.isNotEmpty() || filteredUts.isNotEmpty()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.state_picker_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_state_picker_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.cd_close_sheet),
                    )
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                singleLine = true,
                placeholder = {
                    Text(
                        text = stringResource(R.string.state_picker_search_placeholder),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                },
                trailingIcon = if (searchQuery.isNotEmpty()) {
                    {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.testTag("clear_state_search_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.cd_clear_search),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                } else null,
                shape = MaterialTheme.shapes.medium,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    focusedBorderColor = accentColor,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                ),
                textStyle = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .testTag("state_search_input"),
            )

            if (!hasAnyResult) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Text(
                        text = stringResource(R.string.state_picker_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp),
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(420.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (showAllStates) {
                        item(key = "region_all_states", contentType = "state_row") {
                            val onSelectAll = remember(onSelectState) {
                                { onSelectState(IndianStates.ALL_STATES) }
                            }
                            StatePickerRow(
                                label = IndianStates.ALL_STATES,
                                subtitle = stringResource(R.string.state_picker_all_states_subtitle),
                                count = regionalAllStatesCount,
                                isSelected = selectedState == IndianStates.ALL_STATES,
                                accentColor = accentColor,
                                onClick = onSelectAll,
                                testTag = "state_row_all_states",
                            )
                        }
                    }

                    if (filteredStates.isNotEmpty()) {
                        item(key = "header_states", contentType = "section_header") {
                            Text(
                                text = stringResource(R.string.state_picker_section_states, filteredStates.size),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 6.dp, bottom = 2.dp, start = 4.dp),
                            )
                        }
                        items(
                            items = filteredStates,
                            key = { "state_$it" },
                            contentType = { "state_row" },
                        ) { stateName ->
                            val onPick = remember(stateName, onSelectState) {
                                { onSelectState(stateName) }
                            }
                            StatePickerRow(
                                label = stateName,
                                subtitle = null,
                                count = stateStationCounts[stateName] ?: 0,
                                isSelected = selectedState == stateName,
                                accentColor = accentColor,
                                onClick = onPick,
                                testTag = "state_row_${stateName.lowercase().replace(' ', '_')}",
                            )
                        }
                    }

                    if (filteredUts.isNotEmpty()) {
                        item(key = "header_uts", contentType = "section_header") {
                            Text(
                                text = stringResource(R.string.state_picker_section_uts, filteredUts.size),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp, start = 4.dp),
                            )
                        }
                        items(
                            items = filteredUts,
                            key = { "ut_$it" },
                            contentType = { "state_row" },
                        ) { utName ->
                            val onPick = remember(utName, onSelectState) {
                                { onSelectState(utName) }
                            }
                            StatePickerRow(
                                label = utName,
                                subtitle = null,
                                count = stateStationCounts[utName] ?: 0,
                                isSelected = selectedState == utName,
                                accentColor = accentColor,
                                onClick = onPick,
                                testTag = "state_row_${utName.lowercase().replace(' ', '_')}",
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatePickerRow(
    label: String,
    subtitle: String?,
    count: Int,
    isSelected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    testTag: String,
) {
    val onAccentColor = if (accentColor.luminance() > 0.42f) Color(0xFF101216) else Color.White

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = MaterialTheme.shapes.medium,
        color = if (isSelected) {
            accentColor.copy(alpha = 0.14f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) {
                accentColor.copy(alpha = 0.78f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            if (count > 0) {
                Surface(
                    shape = CircleShape,
                    color = if (isSelected) {
                        accentColor
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                ) {
                    Text(
                        text = count.toString(),
                        style = FrequencyMonoLabelStyle,
                        color = if (isSelected) {
                            onAccentColor
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                    )
                }
            }
        }
    }
}
