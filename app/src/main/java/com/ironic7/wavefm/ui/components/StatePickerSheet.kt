package com.ironic7.wavefm.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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

private val StateSelectorShape = RoundedCornerShape(16.dp)
private val EmptyPickerCardShape = RoundedCornerShape(18.dp)

@Immutable
private sealed interface StatePickerListItem {
    val id: String
    val contentType: String

    @Immutable
    data class Header(
        override val id: String,
        val isStates: Boolean,
        val count: Int,
    ) : StatePickerListItem {
        override val contentType: String = "header"
    }

    @Immutable
    data class StateRow(
        override val id: String,
        val name: String,
        val isAllStates: Boolean,
        val cardPosition: GroupedCardPosition,
        val testTag: String,
    ) : StatePickerListItem {
        override val contentType: String = "state_row"
    }
}

@Immutable
private data class StatePickerRowTokens(
    val accentColor: Color,
    val onAccentColor: Color,
    val selectedCardColor: Color,
    val unselectedCardColor: Color,
    val unselectedBadgeColor: Color,
    val titleColor: Color,
    val subtitleColor: Color,
)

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
    val onAccentColor = remember(accentColor) {
        if (accentColor.luminance() > 0.42f) Color(0xFF101216) else Color.White
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .heightIn(min = 48.dp)
            .clip(StateSelectorShape)
            .clickable(onClick = onClick)
            .testTag("state_selector_bar"),
        shape = StateSelectorShape,
        color = if (isSpecificState) {
            accentColor.copy(alpha = 0.14f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = if (isSpecificState) {
            BorderStroke(1.dp, accentColor.copy(alpha = 0.55f))
        } else {
            null
        },
        shadowElevation = 0.dp,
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
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                    shadowElevation = 0.dp,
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
 * Searchable Material 3 Expressive bottom sheet listing "All States" followed by all 28 Indian States
 * and 8 Union Territories in a single flat [LazyColumn] with a draw-phase [material3Scrollbar].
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
    val listState = rememberLazyListState()
    var searchQuery by remember { mutableStateOf("") }
    var scrubFraction by remember { mutableStateOf<Float?>(null) }
    val onScrubChanged = remember { { fraction: Float? -> scrubFraction = fraction } }

    val colorScheme = MaterialTheme.colorScheme
    val allStatesSubtitle = stringResource(R.string.state_picker_all_states_subtitle)

    val rowTokens = remember(accentColor, colorScheme) {
        StatePickerRowTokens(
            accentColor = accentColor,
            onAccentColor = if (accentColor.luminance() > 0.42f) Color(0xFF101216) else Color.White,
            selectedCardColor = accentColor.copy(alpha = 0.16f),
            unselectedCardColor = colorScheme.surfaceContainer,
            unselectedBadgeColor = colorScheme.surfaceContainerHigh,
            titleColor = colorScheme.onSurface,
            subtitleColor = colorScheme.onSurfaceVariant,
        )
    }

    val trimmed = searchQuery.trim()
    val (pickerItems, fastScrollSections) = remember(trimmed) {
        val showAllStates = trimmed.isEmpty() ||
            IndianStates.ALL_STATES.contains(trimmed, ignoreCase = true) ||
            "india".contains(trimmed, ignoreCase = true)
        val filteredStates = if (trimmed.isEmpty()) {
            IndianStates.states
        } else {
            IndianStates.states.filter { it.contains(trimmed, ignoreCase = true) }
        }
        val filteredUts = if (trimmed.isEmpty()) {
            IndianStates.unionTerritories
        } else {
            IndianStates.unionTerritories.filter { it.contains(trimmed, ignoreCase = true) }
        }

        val flattened = ArrayList<StatePickerListItem>(
            (if (showAllStates) 1 else 0) +
                (if (filteredStates.isNotEmpty()) filteredStates.size + 1 else 0) +
                (if (filteredUts.isNotEmpty()) filteredUts.size + 1 else 0),
        )
        val sections = ArrayList<FastScrollSection>(24)
        val seenLetters = HashSet<String>()

        if (showAllStates) {
            sections += FastScrollSection(letter = "★", listIndex = flattened.size)
            flattened += StatePickerListItem.StateRow(
                id = "region_all_states",
                name = IndianStates.ALL_STATES,
                isAllStates = true,
                cardPosition = GroupedCardPosition.SINGLE,
                testTag = "state_row_all_states",
            )
        }

        if (filteredStates.isNotEmpty()) {
            flattened += StatePickerListItem.Header(
                id = "header_states",
                isStates = true,
                count = filteredStates.size,
            )
            val stateCount = filteredStates.size
            for (index in 0 until stateCount) {
                val stateName = filteredStates[index]
                val letter = stateName.firstOrNull()?.uppercaseChar()?.toString() ?: "#"
                if (seenLetters.add(letter)) {
                    sections += FastScrollSection(letter = letter, listIndex = flattened.size)
                }
                flattened += StatePickerListItem.StateRow(
                    id = "state_$stateName",
                    name = stateName,
                    isAllStates = false,
                    cardPosition = groupedCardPosition(index, stateCount),
                    testTag = "state_row_${stateName.lowercase().replace(' ', '_')}",
                )
            }
        }

        if (filteredUts.isNotEmpty()) {
            flattened += StatePickerListItem.Header(
                id = "header_uts",
                isStates = false,
                count = filteredUts.size,
            )
            if (seenLetters.add("UT")) {
                sections += FastScrollSection(letter = "UT", listIndex = flattened.size)
            }
            val utCount = filteredUts.size
            for (index in 0 until utCount) {
                val utName = filteredUts[index]
                flattened += StatePickerListItem.StateRow(
                    id = "ut_$utName",
                    name = utName,
                    isAllStates = false,
                    cardPosition = groupedCardPosition(index, utCount),
                    testTag = "state_row_${utName.lowercase().replace(' ', '_')}",
                )
            }
        }

        flattened to sections
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colorScheme.surfaceContainerLow,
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
                    color = colorScheme.onSurface,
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

            // 52.dp Pill Search Bar (CircleShape)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .height(52.dp),
                shape = CircleShape,
                color = colorScheme.surfaceContainerHigh,
                shadowElevation = 0.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = stringResource(R.string.state_picker_search_placeholder),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = colorScheme.onSurface,
                            ),
                            cursorBrush = SolidColor(accentColor),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("state_search_input"),
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("clear_state_search_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.cd_clear_search),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            if (pickerItems.isEmpty()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    shape = EmptyPickerCardShape,
                    color = colorScheme.surfaceContainer,
                    shadowElevation = 0.dp,
                ) {
                    Text(
                        text = stringResource(R.string.state_picker_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp),
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(430.dp),
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .material3Scrollbar(
                                state = listState,
                                thumbColor = accentColor.copy(alpha = 0.65f),
                                enableScrubbing = true,
                                onScrubFractionChanged = onScrubChanged,
                            )
                            .testTag("state_picker_lazy_list"),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        items(
                            items = pickerItems,
                            key = { it.id },
                            contentType = { it.contentType },
                        ) { item ->
                            when (item) {
                                is StatePickerListItem.Header -> {
                                    Text(
                                        text = stringResource(
                                            if (item.isStates) {
                                                R.string.state_picker_section_states
                                            } else {
                                                R.string.state_picker_section_uts
                                            },
                                            item.count,
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(
                                            top = if (item.isStates) 12.dp else 14.dp,
                                            bottom = 6.dp,
                                            start = 4.dp,
                                        ),
                                    )
                                }

                                is StatePickerListItem.StateRow -> {
                                    val onPick = remember(item.name, onSelectState) {
                                        { onSelectState(item.name) }
                                    }
                                    val count = if (item.isAllStates) {
                                        regionalAllStatesCount
                                    } else {
                                        stateStationCounts[item.name] ?: 0
                                    }
                                    StatePickerRow(
                                        label = item.name,
                                        subtitle = if (item.isAllStates) allStatesSubtitle else null,
                                        count = count,
                                        isSelected = selectedState == item.name,
                                        shape = groupedCardShape(item.cardPosition),
                                        tokens = rowTokens,
                                        onClick = onPick,
                                        testTag = item.testTag,
                                    )
                                }
                            }
                        }
                    }

                    if (scrubFraction != null && fastScrollSections.size >= 3) {
                        ScrollbarScrubLetterOverlay(
                            scrubFraction = scrubFraction,
                            sections = fastScrollSections,
                            accentColor = accentColor,
                            modifier = Modifier.align(Alignment.CenterEnd),
                        )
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
    shape: RoundedCornerShape,
    tokens: StatePickerRowTokens,
    onClick: () -> Unit,
    testTag: String,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(shape)
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = shape,
        color = if (isSelected) tokens.selectedCardColor else tokens.unselectedCardColor,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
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
                        tint = tokens.accentColor,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleSmall,
                        color = tokens.titleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.subtitleColor,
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
                    color = if (isSelected) tokens.accentColor else tokens.unselectedBadgeColor,
                    shadowElevation = 0.dp,
                ) {
                    Text(
                        text = count.toString(),
                        style = FrequencyMonoLabelStyle,
                        color = if (isSelected) tokens.onAccentColor else tokens.subtitleColor,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                    )
                }
            }
        }
    }
}
