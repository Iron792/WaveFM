package com.ironic7.wavefm.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import kotlinx.coroutines.delay
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ironic7.wavefm.R
import com.ironic7.wavefm.data.IndianStates
import com.ironic7.wavefm.data.StationRepository
import com.ironic7.wavefm.model.ImmutableList
import com.ironic7.wavefm.model.ImmutableSet
import com.ironic7.wavefm.model.RadioStation
import com.ironic7.wavefm.ui.StationGroupKind
import com.ironic7.wavefm.ui.StationGroupSection
import com.ironic7.wavefm.ui.components.FastScrollSection
import com.ironic7.wavefm.ui.components.StateSelectorBar
import com.ironic7.wavefm.ui.components.SwipeToTuneStationCard
import com.ironic7.wavefm.ui.components.TeardropFastScroller
import com.ironic7.wavefm.ui.components.WaveFmContainedLoader
import com.ironic7.wavefm.ui.components.WaveFmLoader
import com.ironic7.wavefm.ui.components.groupedCardShape
import com.ironic7.wavefm.ui.components.waveFmLoaderContainerColor
import com.ironic7.wavefm.ui.theme.FrequencyMonoLabelStyle

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun StationsScreen(
    stationGroups: ImmutableList<StationGroupSection>,
    fastScrollSections: ImmutableList<FastScrollSection>,
    totalStationCount: Int,
    currentStationId: String?,
    favoriteStationIds: ImmutableSet<String>,
    favoriteCount: Int,
    selectedGenre: String?,
    selectedState: String,
    searchQuery: String,
    isInitialLoading: Boolean,
    isLoadingStations: Boolean,
    loadingStateName: String?,
    accentColor: Color,
    isDarkSurface: Boolean,
    onSelectGenre: (String?) -> Unit,
    onOpenStatePicker: () -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onRefreshStations: () -> Unit,
    onSelectStationAndOpenTuner: (RadioStation) -> Unit,
    onQuickSwipeTune: (RadioStation) -> Unit,
    onToggleFavorite: (String) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
) {
    val chipShape = remember { RoundedCornerShape(8.dp) }
    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = accentColor.copy(alpha = 0.20f),
        selectedLabelColor = MaterialTheme.colorScheme.onSurface,
        selectedLeadingIconColor = accentColor,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    val bhopalSectionTitle = stringResource(R.string.section_bhopal_local)
    val favoritesSectionTitle = stringResource(R.string.section_pinned_favorites)
    val allIndiaSectionTitle = stringResource(R.string.section_all_india)
    val regionalStateTitle = stringResource(R.string.section_regional_state, selectedState)
    val matchingTitle = stringResource(R.string.section_matching_stations, totalStationCount)

    val placeholderSuggestions = listOf(
        stringResource(R.string.search_placeholder_bhopal),
        stringResource(R.string.search_placeholder_vividh),
        stringResource(R.string.search_placeholder_regional),
    )
    var placeholderIndex by remember { mutableIntStateOf(0) }
    val isSearchEmpty = searchQuery.isEmpty()
    LaunchedEffect(isSearchEmpty) {
        if (!isSearchEmpty) return@LaunchedEffect
        while (true) {
            delay(3_200L)
            placeholderIndex = (placeholderIndex + 1) % placeholderSuggestions.size
        }
    }

    val groups = stationGroups.items
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val pullToRefreshState = rememberPullToRefreshState()
    val loaderContainerColor = waveFmLoaderContainerColor(accentColor, isDarkSurface)
    val loadingStatusLabel = when {
        !loadingStateName.isNullOrBlank() -> stringResource(
            R.string.loading_state_stations,
            loadingStateName,
        )
        selectedState != IndianStates.ALL_STATES -> stringResource(
            R.string.loading_state_stations,
            selectedState,
        )
        else -> stringResource(R.string.loading_india_directory)
    }
    val isPullToRefreshActive = isLoadingStations && groups.isNotEmpty() && loadingStateName == null

    Box(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp)
                .padding(top = 10.dp),
        ) {
            // 52.dp Floating Pill Search Bar (CircleShape) with animated cycling placeholder + Refresh action
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(52.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shadowElevation = 0.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 16.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clipToBounds(),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (isSearchEmpty) {
                            AnimatedContent(
                                targetState = placeholderIndex,
                                transitionSpec = {
                                    (slideInVertically(tween(260)) { it / 2 } + fadeIn(tween(240))) togetherWith
                                        (slideOutVertically(tween(200)) { -it / 2 } + fadeOut(tween(180)))
                                },
                                label = "search_placeholder_cycle",
                            ) { idx ->
                                Text(
                                    text = placeholderSuggestions[idx % placeholderSuggestions.size],
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChanged,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                            cursorBrush = SolidColor(accentColor),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("station_search_input"),
                        )
                    }
                    if (!isSearchEmpty) {
                        IconButton(
                            onClick = { onSearchQueryChanged("") },
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("clear_search_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.cd_clear_search),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = onRefreshStations,
                        enabled = !isLoadingStations,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("refresh_stations_button"),
                    ) {
                        AnimatedContent(
                            targetState = isLoadingStations,
                            transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(150)) },
                            label = "search_refresh_loader",
                        ) { refreshing ->
                            if (refreshing) {
                                WaveFmLoader(
                                    size = 22.dp,
                                    color = accentColor,
                                    contentDescription = stringResource(R.string.cd_loading),
                                    modifier = Modifier.testTag("search_bar_loading_indicator"),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = stringResource(R.string.cd_refresh_stations),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            PullToRefreshBox(
                isRefreshing = isPullToRefreshActive,
                onRefresh = onRefreshStations,
                state = pullToRefreshState,
                indicator = {
                    PullToRefreshDefaults.LoadingIndicator(
                        state = pullToRefreshState,
                        isRefreshing = isPullToRefreshActive,
                        containerColor = loaderContainerColor,
                        color = accentColor,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .testTag("stations_pull_to_refresh_indicator"),
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("stations_lazy_list"),
                    contentPadding = PaddingValues(
                        top = 4.dp,
                        bottom = 112.dp + navBarBottom,
                    ),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    // Index 0: Scrollable Filter Chips rail + contextual State Selector + swipe micro-hint
                    item(
                        key = "stations_filter_header",
                        contentType = "filter_header",
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                item(key = "all", contentType = "filter_chip") {
                                    val isSelected = selectedGenre == null
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = { onSelectGenre(null) },
                                        shape = chipShape,
                                        label = { Text(stringResource(R.string.filter_all_genres)) },
                                        leadingIcon = if (isSelected) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Filled.Check,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        } else null,
                                        colors = chipColors,
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = isSelected,
                                            borderColor = Color.Transparent,
                                            selectedBorderColor = accentColor.copy(alpha = 0.65f),
                                            selectedBorderWidth = 1.dp,
                                        ),
                                        modifier = Modifier.testTag("filter_chip_all"),
                                    )
                                }

                                item(key = "favorites", contentType = "filter_chip_fav") {
                                    val isSelected = selectedGenre == StationRepository.FILTER_FAVORITES
                                    val favLabel = if (favoriteCount > 0) {
                                        stringResource(R.string.filter_favorites_count, favoriteCount)
                                    } else {
                                        stringResource(R.string.filter_favorites)
                                    }
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = {
                                            onSelectGenre(if (isSelected) null else StationRepository.FILTER_FAVORITES)
                                        },
                                        shape = chipShape,
                                        label = { Text(favLabel) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (isSelected) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                                contentDescription = null,
                                                tint = if (isSelected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        },
                                        colors = chipColors,
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = isSelected,
                                            borderColor = Color.Transparent,
                                            selectedBorderColor = accentColor.copy(alpha = 0.65f),
                                            selectedBorderWidth = 1.dp,
                                        ),
                                        modifier = Modifier.testTag("filter_chip_favorites"),
                                    )
                                }

                                items(
                                    items = StationRepository.categories,
                                    key = { it },
                                    contentType = { "filter_chip" },
                                ) { genre ->
                                    val isSelected = selectedGenre == genre
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = { onSelectGenre(if (isSelected) null else genre) },
                                        shape = chipShape,
                                        label = { Text(genre) },
                                        leadingIcon = if (isSelected) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Filled.Check,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        } else null,
                                        colors = chipColors,
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = isSelected,
                                            borderColor = Color.Transparent,
                                            selectedBorderColor = accentColor.copy(alpha = 0.65f),
                                            selectedBorderWidth = 1.dp,
                                        ),
                                        modifier = Modifier.testTag("filter_chip_${genre.lowercase()}"),
                                    )
                                }
                            }

                            AnimatedVisibility(
                                visible = selectedGenre == StationRepository.GENRE_REGIONAL ||
                                    selectedState != IndianStates.ALL_STATES,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut(),
                            ) {
                                StateSelectorBar(
                                    selectedState = selectedState,
                                    stationCount = totalStationCount,
                                    accentColor = accentColor,
                                    onClick = onOpenStatePicker,
                                )
                            }

                            if (groups.isNotEmpty()) {
                                Text(
                                    text = stringResource(R.string.stations_swipe_hint),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }

                    if (groups.isEmpty() && (isInitialLoading || isLoadingStations)) {
                        item(
                            key = "directory_initial_loader",
                            contentType = "loading_state",
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 72.dp, bottom = 48.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                WaveFmContainedLoader(
                                    accentColor = accentColor,
                                    isDarkSurface = isDarkSurface,
                                    size = 48.dp,
                                    label = loadingStatusLabel,
                                    modifier = Modifier
                                        .padding(horizontal = 32.dp)
                                        .testTag("directory_loading_indicator"),
                                )
                            }
                        }
                    } else if (groups.isEmpty()) {
                        item(
                            key = "empty_search_card",
                            contentType = "empty_state",
                        ) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 16.dp),
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                shadowElevation = 0.dp,
                            ) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.empty_search_title),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = stringResource(R.string.empty_search_hint),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    } else {
                        groups.forEachIndexed { groupIdx, group ->
                            val groupTitle = when (group.kind) {
                                StationGroupKind.BHOPAL_LOCAL -> bhopalSectionTitle
                                StationGroupKind.PINNED_FAVORITES -> favoritesSectionTitle
                                StationGroupKind.ALL_INDIA -> allIndiaSectionTitle
                                StationGroupKind.REGIONAL_STATE -> regionalStateTitle
                                StationGroupKind.MATCHING -> matchingTitle
                            }
                            item(
                                key = "header_${group.id}",
                                contentType = "section_header",
                            ) {
                                Text(
                                    text = groupTitle,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = accentColor,
                                    modifier = Modifier.padding(
                                        top = if (groupIdx == 0) 4.dp else 16.dp,
                                        bottom = 6.dp,
                                        start = 20.dp,
                                        end = 16.dp,
                                    ),
                                )
                            }

                            val groupStations = group.stations.items
                            itemsIndexed(
                                items = groupStations,
                                key = { _, station -> "${group.id}_${station.id}" },
                                contentType = { _, _ -> "station_card" },
                            ) { index, station ->
                                val shape = groupedCardShape(index, groupStations.size)
                                val isCurrent = station.id == currentStationId
                                val isFavorite = station.id in favoriteStationIds
                                val onCardClick = remember(station.id, onSelectStationAndOpenTuner) {
                                    { onSelectStationAndOpenTuner(station) }
                                }
                                val onCardSwipe = remember(station.id, onQuickSwipeTune) {
                                    { onQuickSwipeTune(station) }
                                }
                                val onCardFavorite = remember(station.id, onToggleFavorite) {
                                    { onToggleFavorite(station.id) }
                                }

                                GroupedStationCard(
                                    station = station,
                                    isCurrent = isCurrent,
                                    isFavorite = isFavorite,
                                    shape = shape,
                                    accentColor = accentColor,
                                    isDarkSurface = isDarkSurface,
                                    onClick = onCardClick,
                                    onSwipeTune = onCardSwipe,
                                    onToggleFavorite = onCardFavorite,
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                            }
                        }
                    }
                }

                if (groups.isNotEmpty()) {
                    TeardropFastScroller(
                        sections = fastScrollSections.items,
                        listState = listState,
                        accentColor = accentColor,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(bottom = 96.dp + navBarBottom),
                    )
                }

                // Centered Expressive ContainedLoadingIndicator overlay during on-demand state fetches
                androidx.compose.animation.AnimatedVisibility(
                    visible = isLoadingStations && !loadingStateName.isNullOrBlank() && groups.isNotEmpty(),
                    enter = fadeIn(tween(160)),
                    exit = fadeOut(tween(160)),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(bottom = 96.dp + navBarBottom),
                ) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.24f)),
                        shadowElevation = 0.dp,
                    ) {
                        WaveFmContainedLoader(
                            accentColor = accentColor,
                            isDarkSurface = isDarkSurface,
                            size = 48.dp,
                            label = loadingStatusLabel,
                            modifier = Modifier
                                .padding(horizontal = 24.dp, vertical = 20.dp)
                                .testTag("directory_loading_indicator"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupedStationCard(
    station: RadioStation,
    isCurrent: Boolean,
    isFavorite: Boolean,
    shape: RoundedCornerShape,
    accentColor: Color,
    isDarkSurface: Boolean,
    onClick: () -> Unit,
    onSwipeTune: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val onAccentColor = if (accentColor.luminance() > 0.42f) Color(0xFF101216) else Color.White
    val activeBase = if (isDarkSurface) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        Color.White
    }
    val cardColor = if (isCurrent) {
        accentColor.copy(alpha = if (isDarkSurface) 0.20f else 0.14f).compositeOver(activeBase)
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    val titleColor = MaterialTheme.colorScheme.onSurface
    val subtitleColor = if (isCurrent) {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.76f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val heartTint = when {
        isFavorite -> accentColor
        isCurrent -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    SwipeToTuneStationCard(
        shape = shape,
        accentColor = accentColor,
        onSwipeTune = onSwipeTune,
        modifier = modifier,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .clickable(onClick = onClick)
                .testTag("station_row_${station.id}"),
            shape = shape,
            color = cardColor,
            border = if (isCurrent) {
                BorderStroke(1.5.dp, accentColor.copy(alpha = 0.65f))
            } else {
                null
            },
            shadowElevation = 0.dp,
            tonalElevation = 0.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp, top = 11.dp, bottom = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isCurrent) {
                        accentColor
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    shadowElevation = 0.dp,
                ) {
                    Text(
                        text = station.frequencyLabel,
                        style = FrequencyMonoLabelStyle,
                        color = if (isCurrent) {
                            onAccentColor
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (isCurrent) {
                            Canvas(modifier = Modifier.size(7.dp)) {
                                drawCircle(color = accentColor)
                            }
                        }
                        Text(
                            text = station.name,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = titleColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = station.displaySubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = subtitleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("station_fav_${station.id}"),
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = stringResource(
                            if (isFavorite) R.string.cd_favorite_remove else R.string.cd_favorite_add
                        ),
                        tint = heartTint,
                    )
                }
            }
        }
    }
}
