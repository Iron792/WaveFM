package com.ironic7.wavefm.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import kotlinx.coroutines.delay
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.ironic7.wavefm.R
import com.ironic7.wavefm.audio.GenrePalette
import com.ironic7.wavefm.audio.StationArtworkGenerator
import com.ironic7.wavefm.model.RadioControllerState
import com.ironic7.wavefm.model.RadioMode
import com.ironic7.wavefm.model.RadioStation
import com.ironic7.wavefm.ui.components.HeroTunerCard
import com.ironic7.wavefm.ui.components.InlineVolumeSlider
import com.ironic7.wavefm.ui.components.JumpToFrequencyDialog
import com.ironic7.wavefm.ui.components.SleekFrequencySlider
import com.ironic7.wavefm.ui.components.SleepTimerBottomSheet
import com.ironic7.wavefm.ui.components.StatePickerBottomSheet
import com.ironic7.wavefm.ui.components.StreamInfoBottomSheet
import com.ironic7.wavefm.ui.components.WaveFmLoader
import com.ironic7.wavefm.ui.components.material3Scrollbar
import com.ironic7.wavefm.ui.icons.WaveFmIcons
import com.ironic7.wavefm.ui.screens.SettingsScreen
import com.ironic7.wavefm.ui.screens.StationsScreen
import com.ironic7.wavefm.ui.theme.AppThemeMode
import com.ironic7.wavefm.ui.theme.FrequencyMonoLabelStyle

@Composable
fun WaveFmScreen(
    uiState: WaveFmUiState,
    onSelectTab: (WaveFmTab) -> Unit,
    onToggleMode: () -> Unit,
    onModeSelected: (RadioMode) -> Unit,
    onFrequencyScrub: (Float) -> Unit,
    onFrequencyCommit: (Float) -> Unit,
    onTogglePlayPause: () -> Unit,
    onPreviousOrSeekDown: () -> Unit,
    onNextOrSeekUp: () -> Unit,
    onShuffleStation: () -> Unit,
    onVolumeChanged: (Float) -> Unit,
    onSetSleepTimer: (Int) -> Unit,
    onAddCustomStream: (String, String, () -> Unit) -> Unit,
    onSelectStation: (RadioStation) -> Unit,
    onToggleCurrentFavorite: () -> Unit,
    onToggleStationFavorite: (String) -> Unit,
    onRetryStream: () -> Unit,
    onThemeModeSelected: (AppThemeMode) -> Unit,
    onAmoledBlackToggled: (Boolean) -> Unit,
    onDynamicColorToggled: (Boolean) -> Unit,
    onOpenSleepTimerSheet: () -> Unit,
    onDismissSleepTimerSheet: () -> Unit,
    onOpenStreamInfoSheet: () -> Unit,
    onDismissStreamInfoSheet: () -> Unit,
    onOpenStatePickerSheet: () -> Unit,
    onDismissStatePickerSheet: () -> Unit,
    onSelectState: (String) -> Unit,
    onSelectGenreFilter: (String?) -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onRefreshStations: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val isAppResumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    val snackbarHostState = remember { SnackbarHostState() }
    val stationsListState = rememberLazyListState()
    val settingsListState = rememberLazyListState()
    var askedNotificationPermission by rememberSaveable { mutableStateOf(false) }
    var showJumpFrequencyDialog by rememberSaveable { mutableStateOf(false) }
    val onOpenJumpFrequency = remember { { showJumpFrequencyDialog = true } }

    // Return to primary Tuner tab on system Back press when browsing Stations or Settings
    BackHandler(enabled = uiState.activeTab != WaveFmTab.TUNER) {
        onSelectTab(WaveFmTab.TUNER)
    }

    val offlineFallbackMsg = stringResource(R.string.error_stream_unavailable)
    LaunchedEffect(uiState.radio.errorEventId) {
        if (uiState.radio.errorEventId > 0L && uiState.radio.mode == RadioMode.ONLINE) {
            snackbarHostState.showSnackbar(
                message = uiState.radio.errorMessage ?: offlineFallbackMsg,
                duration = SnackbarDuration.Short,
            )
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { /* Playback proceeds regardless; media notification appears when granted */ },
    )

    val radio = uiState.radio
    val triggerPlayPauseWithPermissionCheck = remember(
        context,
        radio.mode,
        radio.isPlaying,
        askedNotificationPermission,
        onTogglePlayPause,
    ) {
        {
            if (radio.mode == RadioMode.ONLINE && !radio.isPlaying && !askedNotificationPermission &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
            ) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) {
                    askedNotificationPermission = true
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            onTogglePlayPause()
        }
    }
    val onSwitchToOnline = remember(onModeSelected) { { onModeSelected(RadioMode.ONLINE) } }
    val onSelectStationAndOpenTuner = remember(onSelectStation, onSelectTab) {
        { station: RadioStation ->
            onSelectStation(station)
            onSelectTab(WaveFmTab.TUNER)
        }
    }
    val onAddCustomStreamAndTune = remember(onAddCustomStream, onSelectTab) {
        { name: String, url: String, onFieldsClear: () -> Unit ->
            onAddCustomStream(name, url) {
                onFieldsClear()
                onSelectTab(WaveFmTab.TUNER)
            }
        }
    }

    val palette = remember(radio.currentStation?.genre, radio.mode) {
        StationArtworkGenerator.paletteForGenre(
            genre = radio.currentStation?.genre,
            isOfflineFm = radio.mode == RadioMode.OFFLINE,
        )
    }

    val isDarkSurface = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val surfaceBase = if (isDarkSurface) {
        if (uiState.amoledBlack) Color.Black else MaterialTheme.colorScheme.background
    } else {
        Color(0xFFFAFAFA)
    }

    // Dynamic station-colored accent in BOTH Dark/AMOLED and Light modes
    val targetAccent = if (isDarkSurface) {
        palette.accentColor
    } else {
        palette.lightAccentColor
    }
    val activeAccent by animateColorAsState(
        targetValue = targetAccent,
        animationSpec = tween(durationMillis = 350),
        label = "screenAccent",
    )

    val targetTopAmbient = if (isDarkSurface) {
        palette.ambientTopColor
    } else {
        targetAccent.copy(alpha = 0.14f).compositeOver(surfaceBase)
    }
    // Deferred Draw-phase color state: ambient backdrop animates at 120/144Hz without recomposing Scaffold
    val animatedAmbientTopState = animateColorAsState(
        targetValue = targetTopAmbient,
        animationSpec = tween(durationMillis = 350),
        label = "ambientTop",
    )

    val ambientGradientCache = remember { AmbientGradientCache() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(surfaceBase)
            .drawBehind {
                drawRect(
                    brush = ambientGradientCache.getBrush(
                        topColor = animatedAmbientTopState.value,
                        surfaceBase = surfaceBase,
                        isDark = isDarkSurface,
                        height = size.height,
                    ),
                )
            },
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState)
            },
            bottomBar = {
                WaveFmNavigationBar(
                    activeTab = uiState.activeTab,
                    accentColor = activeAccent,
                    isDarkSurface = isDarkSurface,
                    amoledBlack = uiState.amoledBlack,
                    onSelectTab = onSelectTab,
                )
            },
        ) { innerPadding ->
            // Zero-rebuild GPU-accelerated tab stack: all 3 tabs stay alive in memory and
            // cross-animate via Draw-phase graphicsLayer (120ms FastOutSlowInEasing fade + 6.dp glide)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                GpuTabLayer(
                    isSelected = uiState.activeTab == WaveFmTab.TUNER,
                ) {
                    TunerTabContent(
                        radio = radio,
                        volumeFraction = uiState.volumeFraction,
                        formattedSleepTimer = uiState.formattedSleepTimer,
                        isCurrentFavorite = uiState.isCurrentFavorite,
                        isSleepTimerActive = uiState.isSleepTimerActive,
                        isStreamInfoOpen = uiState.showStreamInfoSheet,
                        isTabVisible = uiState.activeTab == WaveFmTab.TUNER && isAppResumed,
                        palette = palette,
                        activeAccent = activeAccent,
                        isDarkSurface = isDarkSurface,
                        onSwitchToOnline = onSwitchToOnline,
                        onToggleMode = onToggleMode,
                        onFrequencyScrub = onFrequencyScrub,
                        onFrequencyCommit = onFrequencyCommit,
                        onOpenJumpFrequency = onOpenJumpFrequency,
                        onTogglePlayPause = triggerPlayPauseWithPermissionCheck,
                        onPreviousOrSeekDown = onPreviousOrSeekDown,
                        onNextOrSeekUp = onNextOrSeekUp,
                        onShuffleStation = onShuffleStation,
                        onToggleCurrentFavorite = onToggleCurrentFavorite,
                        onVolumeChanged = onVolumeChanged,
                        onRetryStream = onRetryStream,
                        onOpenSleepTimer = onOpenSleepTimerSheet,
                        onOpenStreamInfo = onOpenStreamInfoSheet,
                    )
                }

                GpuTabLayer(
                    isSelected = uiState.activeTab == WaveFmTab.STATIONS,
                ) {
                    StationsScreen(
                        stationItems = uiState.stationItems,
                        fastScrollSections = uiState.fastScrollSections,
                        totalStationCount = uiState.filteredStations.items.size,
                        currentStationId = radio.currentStation?.id,
                        favoriteStationIds = uiState.favoriteStationIds,
                        favoriteCount = uiState.favoriteCount,
                        selectedGenre = uiState.selectedGenreFilter,
                        selectedState = uiState.selectedState,
                        searchQuery = uiState.searchQuery,
                        isInitialLoading = uiState.isInitialLoading,
                        isLoadingStations = uiState.isLoadingStations,
                        loadingStateName = uiState.loadingStateName,
                        accentColor = activeAccent,
                        isDarkSurface = isDarkSurface,
                        onSelectGenre = onSelectGenreFilter,
                        onOpenStatePicker = onOpenStatePickerSheet,
                        onSearchQueryChanged = onSearchQueryChanged,
                        onRefreshStations = onRefreshStations,
                        onSelectStationAndOpenTuner = onSelectStationAndOpenTuner,
                        onQuickSwipeTune = onSelectStation,
                        onToggleFavorite = onToggleStationFavorite,
                        listState = stationsListState,
                        isTabVisible = uiState.activeTab == WaveFmTab.STATIONS && isAppResumed,
                    )
                }

                GpuTabLayer(
                    isSelected = uiState.activeTab == WaveFmTab.SETTINGS,
                ) {
                    SettingsScreen(
                        themeMode = uiState.themeMode,
                        amoledBlack = uiState.amoledBlack,
                        dynamicColor = uiState.dynamicColor,
                        selectedState = uiState.selectedState,
                        volumeFraction = uiState.volumeFraction,
                        formattedSleepTimer = uiState.formattedSleepTimer,
                        accentColor = activeAccent,
                        isDarkSurface = isDarkSurface,
                        offlineStatus = radio.offlineStatus,
                        isValidatingCustomStream = uiState.isValidatingCustomStream,
                        onThemeModeSelected = onThemeModeSelected,
                        onAmoledBlackToggled = onAmoledBlackToggled,
                        onDynamicColorToggled = onDynamicColorToggled,
                        onOpenStatePicker = onOpenStatePickerSheet,
                        onVolumeChanged = onVolumeChanged,
                        onOpenSleepTimer = onOpenSleepTimerSheet,
                        onAddCustomStream = onAddCustomStreamAndTune,
                        listState = settingsListState,
                    )
                }
            }
        }
    }

    if (showJumpFrequencyDialog) {
        JumpToFrequencyDialog(
            initialFrequencyMhz = radio.frequencyMhz,
            accentColor = activeAccent,
            onJumpToFrequency = { freq ->
                showJumpFrequencyDialog = false
                onFrequencyCommit(freq)
            },
            onDismiss = { showJumpFrequencyDialog = false },
        )
    }

    if (uiState.showSleepTimerSheet) {
        SleepTimerBottomSheet(
            remainingSeconds = uiState.sleepTimerRemainingSeconds,
            formattedRemaining = uiState.formattedSleepTimer,
            accentColor = activeAccent,
            onSelectMinutes = onSetSleepTimer,
            onDismiss = onDismissSleepTimerSheet,
        )
    }

    if (uiState.showStreamInfoSheet) {
        StreamInfoBottomSheet(
            radio = radio,
            accentColor = activeAccent,
            onRetryStream = onRetryStream,
            onDismiss = onDismissStreamInfoSheet,
        )
    }

    if (uiState.showStatePickerSheet) {
        StatePickerBottomSheet(
            selectedState = uiState.selectedState,
            regionalAllStatesCount = uiState.regionalAllStatesCount,
            stateStationCounts = uiState.stateStationCounts,
            accentColor = activeAccent,
            onSelectState = onSelectState,
            onDismiss = onDismissStatePickerSheet,
        )
    }
}

private class AmbientGradientCache {
    private var cachedTop: Color = Color.Unspecified
    private var cachedBase: Color = Color.Unspecified
    private var cachedDark: Boolean = false
    private var cachedHeight: Float = -1f
    private var cachedBrush: Brush? = null

    fun getBrush(
        topColor: Color,
        surfaceBase: Color,
        isDark: Boolean,
        height: Float,
    ): Brush {
        val existing = cachedBrush
        if (existing != null &&
            cachedTop == topColor &&
            cachedBase == surfaceBase &&
            cachedDark == isDark &&
            cachedHeight == height
        ) {
            return existing
        }
        val midColor = if (isDark) {
            topColor.copy(alpha = 0.22f).compositeOver(surfaceBase)
        } else {
            topColor.copy(alpha = 0.35f).compositeOver(surfaceBase)
        }
        val endY = height.coerceAtLeast(1f)
        val brush = if (isDark) {
            Brush.verticalGradient(
                0.0f to topColor,
                0.42f to midColor,
                0.66f to surfaceBase,
                1.0f to surfaceBase,
                startY = 0f,
                endY = endY,
            )
        } else {
            Brush.verticalGradient(
                0.0f to topColor,
                0.28f to midColor,
                0.52f to surfaceBase,
                1.0f to surfaceBase,
                startY = 0f,
                endY = endY,
            )
        }
        cachedTop = topColor
        cachedBase = surfaceBase
        cachedDark = isDark
        cachedHeight = height
        cachedBrush = brush
        return brush
    }
}

@Composable
private fun WaveFmNavigationBar(
    activeTab: WaveFmTab,
    accentColor: Color,
    isDarkSurface: Boolean,
    amoledBlack: Boolean,
    onSelectTab: (WaveFmTab) -> Unit,
) {
    val view = LocalView.current
    val navContainerColor = if (isDarkSurface && amoledBlack) {
        Color.Black
    } else {
        MaterialTheme.colorScheme.surface
    }
    val itemColors = NavigationBarItemDefaults.colors(
        selectedIconColor = accentColor,
        selectedTextColor = accentColor,
        indicatorColor = accentColor.copy(alpha = 0.18f),
        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    val tunerLabel = stringResource(R.string.nav_tuner)
    val stationsLabel = stringResource(R.string.nav_stations)
    val settingsLabel = stringResource(R.string.nav_settings)

    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
        )
        NavigationBar(
            modifier = Modifier.testTag("wavefm_navigation_bar"),
            containerColor = navContainerColor,
            tonalElevation = 0.dp,
            windowInsets = NavigationBarDefaults.windowInsets,
        ) {
            NavigationBarItem(
                selected = activeTab == WaveFmTab.TUNER,
                onClick = {
                    if (activeTab != WaveFmTab.TUNER) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onSelectTab(WaveFmTab.TUNER)
                    }
                },
                icon = {
                    Icon(
                        imageVector = WaveFmIcons.RadioAntenna,
                        contentDescription = tunerLabel,
                    )
                },
                label = {
                    Text(
                        text = tunerLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                alwaysShowLabel = true,
                colors = itemColors,
                modifier = Modifier.testTag("nav_tab_tuner"),
            )
            NavigationBarItem(
                selected = activeTab == WaveFmTab.STATIONS,
                onClick = {
                    if (activeTab != WaveFmTab.STATIONS) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onSelectTab(WaveFmTab.STATIONS)
                    }
                },
                icon = {
                    Icon(
                        imageVector = WaveFmIcons.StationList,
                        contentDescription = stationsLabel,
                    )
                },
                label = {
                    Text(
                        text = stationsLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                alwaysShowLabel = true,
                colors = itemColors,
                modifier = Modifier.testTag("nav_tab_stations"),
            )
            NavigationBarItem(
                selected = activeTab == WaveFmTab.SETTINGS,
                onClick = {
                    if (activeTab != WaveFmTab.SETTINGS) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onSelectTab(WaveFmTab.SETTINGS)
                    }
                },
                icon = {
                    Icon(
                        imageVector = WaveFmIcons.TuneSliders,
                        contentDescription = settingsLabel,
                    )
                },
                label = {
                    Text(
                        text = settingsLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                alwaysShowLabel = true,
                colors = itemColors,
                modifier = Modifier.testTag("nav_tab_settings"),
            )
        }
    }
}

@Composable
private fun GpuTabLayer(
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val slideDistancePx = with(LocalDensity.current) { 6.dp.toPx() }
    val progressState = animateFloatAsState(
        targetValue = if (isSelected) 1f else 0f,
        animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
        label = "tabLayerTransition",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(if (isSelected) 1f else 0f)
            .graphicsLayer {
                val p = progressState.value
                alpha = p
                translationY = (1f - p) * slideDistancePx
            }
            .then(
                if (isSelected) {
                    Modifier
                } else {
                    Modifier
                        .clearAndSetSemantics {}
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        }
                }
            ),
    ) {
        content()
    }
}

@Composable
private fun TunerTabContent(
    radio: RadioControllerState,
    volumeFraction: Float,
    formattedSleepTimer: String?,
    isCurrentFavorite: Boolean,
    isSleepTimerActive: Boolean,
    isStreamInfoOpen: Boolean,
    isTabVisible: Boolean,
    palette: GenrePalette,
    activeAccent: Color,
    isDarkSurface: Boolean,
    onSwitchToOnline: () -> Unit,
    onToggleMode: () -> Unit,
    onFrequencyScrub: (Float) -> Unit,
    onFrequencyCommit: (Float) -> Unit,
    onOpenJumpFrequency: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPreviousOrSeekDown: () -> Unit,
    onNextOrSeekUp: () -> Unit,
    onShuffleStation: () -> Unit,
    onToggleCurrentFavorite: () -> Unit,
    onVolumeChanged: (Float) -> Unit,
    onRetryStream: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenStreamInfo: () -> Unit,
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        val isCompactHeight = maxHeight < 600.dp
        val amLockedHint = if (radio.isCurrentStationAm) {
            stringResource(
                R.string.am_slider_locked_hint,
                radio.currentStation?.frequencyLabel.orEmpty(),
            )
        } else {
            null
        }
        val qualityLabel = radio.audioQualitySpec
            ?: if (radio.mode == RadioMode.OFFLINE) {
                stringResource(R.string.quality_fm_hardware)
            } else {
                radio.currentStation?.bitrateLabel ?: stringResource(R.string.online_stream_badge)
            }
        val stationTitle = radio.currentStation?.name
            ?: stringResource(R.string.offline_manual_frequency_title)
        val stationSubtitle = if (radio.mode == RadioMode.ONLINE) {
            radio.liveMetadataTitle ?: radio.currentStation?.displaySubtitle.orEmpty()
        } else {
            radio.currentStation?.displaySubtitle ?: stringResource(
                if (radio.offlineStatus.isHeadsetAntennaConnected) {
                    R.string.offline_headset_connected
                } else {
                    R.string.offline_headset_disconnected
                }
            )
        }

        if (isCompactHeight) {
            val compactListState = rememberLazyListState()
            LazyColumn(
                state = compactListState,
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 520.dp)
                    .material3Scrollbar(
                        state = compactListState,
                        thumbColor = activeAccent.copy(alpha = 0.65f),
                        enableScrubbing = false,
                    ),
                contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                item(key = "tuner_header", contentType = "header") {
                    PlayerTopHeader(
                        formattedSleepTimer = formattedSleepTimer,
                        accentColor = activeAccent,
                        isDarkSurface = isDarkSurface,
                        onOpenSleepTimer = onOpenSleepTimer,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }
                item(key = "tuner_hero", contentType = "tuner_card") {
                    HeroTunerCard(
                        radio = radio,
                        palette = palette,
                        activeAccent = activeAccent,
                        isDarkSurface = isDarkSurface,
                        onSwitchToOnline = onSwitchToOnline,
                        onRetryStream = onRetryStream,
                        onFrequencyClick = onOpenJumpFrequency,
                        isActive = isTabVisible,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(228.dp),
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }
                item(key = "tuner_controls", contentType = "tuner_controls") {
                    SleekFrequencySlider(
                        frequencyMhz = radio.frequencyMhz,
                        accentColor = activeAccent,
                        isDarkSurface = isDarkSurface,
                        enabled = radio.isFmSliderEnabled,
                        disabledHint = amLockedHint,
                        onScrub = onFrequencyScrub,
                        onCommit = onFrequencyCommit,
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    CenteredStationInfo(
                        primaryTitle = stationTitle,
                        subtitle = stationSubtitle,
                        isDarkSurface = isDarkSurface,
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    PlayerTransportRow(
                        mode = radio.mode,
                        isPlaying = radio.isPlaying,
                        isBuffering = radio.isBuffering,
                        accentColor = activeAccent,
                        isDarkSurface = isDarkSurface,
                        onPreviousOrSeekDown = onPreviousOrSeekDown,
                        onTogglePlayPause = onTogglePlayPause,
                        onNextOrSeekUp = onNextOrSeekUp,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    InlineVolumeSlider(
                        volumeFraction = volumeFraction,
                        accentColor = activeAccent,
                        isDarkSurface = isDarkSurface,
                        onVolumeChanged = onVolumeChanged,
                    )
                    Text(
                        text = qualityLabel,
                        style = FrequencyMonoLabelStyle.copy(fontSize = 11.sp),
                        color = if (isDarkSurface) {
                            Color.White.copy(alpha = 0.50f)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(top = 2.dp, bottom = 10.dp)
                            .testTag("audio_quality_badge"),
                    )
                    CompactTunerUtilityRow(
                        mode = radio.mode,
                        isStreamInfoOpen = isStreamInfoOpen,
                        isFavorite = isCurrentFavorite,
                        isSleepTimerActive = isSleepTimerActive,
                        accentColor = activeAccent,
                        isDarkSurface = isDarkSurface,
                        onToggleMode = onToggleMode,
                        onOpenStreamInfo = onOpenStreamInfo,
                        onToggleFavorite = onToggleCurrentFavorite,
                        onOpenSleepTimer = onOpenSleepTimer,
                        onShuffleStation = onShuffleStation,
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 520.dp)
                    .padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                PlayerTopHeader(
                    formattedSleepTimer = formattedSleepTimer,
                    accentColor = activeAccent,
                    isDarkSurface = isDarkSurface,
                    onOpenSleepTimer = onOpenSleepTimer,
                )

                Spacer(modifier = Modifier.height(12.dp))

                HeroTunerCard(
                    radio = radio,
                    palette = palette,
                    activeAccent = activeAccent,
                    isDarkSurface = isDarkSurface,
                    onSwitchToOnline = onSwitchToOnline,
                    onRetryStream = onRetryStream,
                    onFrequencyClick = onOpenJumpFrequency,
                    isActive = isTabVisible,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = true),
                )

                Spacer(modifier = Modifier.height(16.dp))

                SleekFrequencySlider(
                    frequencyMhz = radio.frequencyMhz,
                    accentColor = activeAccent,
                    isDarkSurface = isDarkSurface,
                    enabled = radio.isFmSliderEnabled,
                    disabledHint = amLockedHint,
                    onScrub = onFrequencyScrub,
                    onCommit = onFrequencyCommit,
                )

                Spacer(modifier = Modifier.height(14.dp))

                CenteredStationInfo(
                    primaryTitle = stationTitle,
                    subtitle = stationSubtitle,
                    isDarkSurface = isDarkSurface,
                )

                Spacer(modifier = Modifier.height(18.dp))

                PlayerTransportRow(
                    mode = radio.mode,
                    isPlaying = radio.isPlaying,
                    isBuffering = radio.isBuffering,
                    accentColor = activeAccent,
                    isDarkSurface = isDarkSurface,
                    onPreviousOrSeekDown = onPreviousOrSeekDown,
                    onTogglePlayPause = onTogglePlayPause,
                    onNextOrSeekUp = onNextOrSeekUp,
                )

                Spacer(modifier = Modifier.height(12.dp))

                InlineVolumeSlider(
                    volumeFraction = volumeFraction,
                    accentColor = activeAccent,
                    isDarkSurface = isDarkSurface,
                    onVolumeChanged = onVolumeChanged,
                )

                Text(
                    text = qualityLabel,
                    style = FrequencyMonoLabelStyle.copy(fontSize = 11.sp),
                    color = if (isDarkSurface) {
                        Color.White.copy(alpha = 0.50f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(top = 2.dp, bottom = 10.dp)
                        .testTag("audio_quality_badge"),
                )

                CompactTunerUtilityRow(
                    mode = radio.mode,
                    isStreamInfoOpen = isStreamInfoOpen,
                    isFavorite = isCurrentFavorite,
                    isSleepTimerActive = isSleepTimerActive,
                    accentColor = activeAccent,
                    isDarkSurface = isDarkSurface,
                    onToggleMode = onToggleMode,
                    onOpenStreamInfo = onOpenStreamInfo,
                    onToggleFavorite = onToggleCurrentFavorite,
                    onOpenSleepTimer = onOpenSleepTimer,
                    onShuffleStation = onShuffleStation,
                )
            }
        }
    }
}

@Composable
private fun PlayerTopHeader(
    formattedSleepTimer: String?,
    accentColor: Color,
    isDarkSurface: Boolean,
    onOpenSleepTimer: () -> Unit,
) {
    val textColor = if (isDarkSurface) Color.White else MaterialTheme.colorScheme.onBackground

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp),
    ) {
        Row(
            modifier = Modifier.align(Alignment.Center),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Icon(
                imageVector = WaveFmIcons.RadioAntenna,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleMedium,
                color = textColor,
            )
        }

        if (formattedSleepTimer != null) {
            Surface(
                onClick = onOpenSleepTimer,
                shape = CircleShape,
                color = accentColor.copy(alpha = 0.18f),
                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .testTag("active_sleep_timer_chip"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = WaveFmIcons.BedtimeMoon,
                        contentDescription = stringResource(R.string.cd_sleep_timer),
                        tint = accentColor,
                        modifier = Modifier.size(12.dp),
                    )
                    Text(
                        text = formattedSleepTimer,
                        style = FrequencyMonoLabelStyle.copy(fontSize = 11.sp),
                        color = if (isDarkSurface) Color.White else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun CenteredStationInfo(
    primaryTitle: String,
    subtitle: String,
    isDarkSurface: Boolean,
) {
    val titleColor = if (isDarkSurface) Color.White else MaterialTheme.colorScheme.onBackground
    val subtitleColor = if (isDarkSurface) {
        Color.White.copy(alpha = 0.70f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = primaryTitle,
            style = MaterialTheme.typography.headlineSmall,
            color = titleColor,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("station_title"),
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = subtitleColor,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("station_subtitle"),
        )
    }
}

@Composable
private fun PlayerTransportRow(
    mode: RadioMode,
    isPlaying: Boolean,
    isBuffering: Boolean,
    accentColor: Color,
    isDarkSurface: Boolean,
    onPreviousOrSeekDown: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNextOrSeekUp: () -> Unit,
) {
    val view = LocalView.current
    val primaryIconTint = if (isDarkSurface) Color.White else MaterialTheme.colorScheme.onBackground
    val playContentColor = remember(accentColor) {
        if (accentColor.luminance() > 0.42f) Color(0xFF101216) else Color.White
    }

    val playInteractionSource = remember { MutableInteractionSource() }
    val isPlayPressed by playInteractionSource.collectIsPressedAsState()
    val playScaleState = animateFloatAsState(
        targetValue = if (isPlayPressed) 0.94f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "playButtonScale",
    )
    val pillCornerRadius by animateDpAsState(
        targetValue = if (isPlaying || isBuffering) 20.dp else 30.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "playPillCorner",
    )
    val pillShape = RoundedCornerShape(pillCornerRadius)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 1. Previous Station / Seek Down
        IconButton(
            onClick = {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onPreviousOrSeekDown()
            },
            modifier = Modifier
                .size(48.dp)
                .testTag("previous_seek_down_button"),
        ) {
            Icon(
                imageVector = WaveFmIcons.SkipPrevious,
                contentDescription = stringResource(
                    if (mode == RadioMode.ONLINE) R.string.cd_previous_station else R.string.cd_seek_down
                ),
                tint = primaryIconTint,
                modifier = Modifier.size(26.dp),
            )
        }

        // 2. Material 3 Expressive Morphing Stadium/Pill Play/Pause Button (136.dp x 60.dp)
        Surface(
            modifier = Modifier
                .width(136.dp)
                .height(60.dp)
                .graphicsLayer {
                    val s = playScaleState.value
                    scaleX = s
                    scaleY = s
                }
                .clip(pillShape)
                .clickable(
                    interactionSource = playInteractionSource,
                    indication = ripple(bounded = true),
                    role = Role.Button,
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onTogglePlayPause()
                    },
                )
                .testTag("play_pause_button"),
            shape = pillShape,
            color = accentColor,
            contentColor = playContentColor,
            shadowElevation = 0.dp,
            tonalElevation = 0.dp,
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(
                    targetState = Pair(isBuffering, isPlaying),
                    transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(140)) },
                    label = "play_icon",
                ) { (buffering, playing) ->
                    when {
                        buffering -> WaveFmLoader(
                            size = 28.dp,
                            color = playContentColor,
                            contentDescription = stringResource(R.string.status_buffering),
                            modifier = Modifier.testTag("tuner_buffering_loader"),
                        )
                        playing -> Icon(
                            imageVector = WaveFmIcons.Pause,
                            contentDescription = stringResource(R.string.cd_pause),
                            tint = playContentColor,
                            modifier = Modifier.size(30.dp),
                        )
                        else -> Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = stringResource(R.string.cd_play),
                            tint = playContentColor,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                }
            }
        }

        // 3. Next Station / Seek Up
        IconButton(
            onClick = {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onNextOrSeekUp()
            },
            modifier = Modifier
                .size(48.dp)
                .testTag("next_seek_up_button"),
        ) {
            Icon(
                imageVector = WaveFmIcons.SkipNext,
                contentDescription = stringResource(
                    if (mode == RadioMode.ONLINE) R.string.cd_next_station else R.string.cd_seek_up
                ),
                tint = primaryIconTint,
                modifier = Modifier.size(26.dp),
            )
        }
    }
}

@Composable
private fun CompactTunerUtilityRow(
    mode: RadioMode,
    isStreamInfoOpen: Boolean,
    isFavorite: Boolean,
    isSleepTimerActive: Boolean,
    accentColor: Color,
    isDarkSurface: Boolean,
    onToggleMode: () -> Unit,
    onOpenStreamInfo: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onShuffleStation: () -> Unit,
) {
    var shufflePulse by remember { mutableStateOf(false) }
    LaunchedEffect(shufflePulse) {
        if (shufflePulse) {
            delay(420L)
            shufflePulse = false
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .testTag("bottom_utility_bar"),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 1. Online / Offline FM Mode
        CompactUtilityIconButton(
            icon = if (mode == RadioMode.ONLINE) WaveFmIcons.StreamWaves else WaveFmIcons.Headphones,
            contentDescription = stringResource(R.string.cd_toggle_mode),
            isActive = mode == RadioMode.OFFLINE,
            accentColor = accentColor,
            isDarkSurface = isDarkSurface,
            onClick = onToggleMode,
            testTag = "mode_toggle_button",
        )

        // 2. Stream Info
        CompactUtilityIconButton(
            icon = WaveFmIcons.InfoCircle,
            contentDescription = stringResource(R.string.cd_stream_info),
            isActive = isStreamInfoOpen,
            accentColor = accentColor,
            isDarkSurface = isDarkSurface,
            onClick = onOpenStreamInfo,
            testTag = "utility_stream_info_button",
        )

        // 3. Favorite Toggle
        CompactUtilityIconButton(
            icon = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
            contentDescription = stringResource(
                if (isFavorite) R.string.cd_favorite_remove else R.string.cd_favorite_add
            ),
            isActive = isFavorite,
            accentColor = accentColor,
            isDarkSurface = isDarkSurface,
            onClick = onToggleFavorite,
            testTag = "favorite_toggle_button",
        )

        // 4. Sleep Timer
        CompactUtilityIconButton(
            icon = WaveFmIcons.BedtimeMoon,
            contentDescription = stringResource(R.string.cd_sleep_timer),
            isActive = isSleepTimerActive,
            accentColor = accentColor,
            isDarkSurface = isDarkSurface,
            onClick = onOpenSleepTimer,
            testTag = "utility_sleep_timer_button",
        )

        // 5. Shuffle Station
        CompactUtilityIconButton(
            icon = WaveFmIcons.Shuffle,
            contentDescription = stringResource(R.string.cd_shuffle_station),
            isActive = shufflePulse,
            accentColor = accentColor,
            isDarkSurface = isDarkSurface,
            onClick = {
                shufflePulse = true
                onShuffleStation()
            },
            testTag = "shuffle_station_button",
        )
    }
}

private val UtilityChipShape = RoundedCornerShape(12.dp)

@Composable
private fun CompactUtilityIconButton(
    icon: ImageVector,
    contentDescription: String,
    isActive: Boolean,
    accentColor: Color,
    isDarkSurface: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    val view = LocalView.current
    val idleTint = if (isDarkSurface) {
        Color.White.copy(alpha = 0.68f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val containerColorState = animateColorAsState(
        targetValue = if (isActive) accentColor.copy(alpha = 0.16f) else Color.Transparent,
        animationSpec = tween(durationMillis = 200),
        label = "utilityChipBg",
    )
    val iconTint by animateColorAsState(
        targetValue = if (isActive) accentColor else idleTint,
        animationSpec = tween(durationMillis = 200),
        label = "utilityChipTint",
    )

    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(UtilityChipShape)
            .drawBehind { drawRect(containerColorState.value) }
            .clickable(
                role = Role.Button,
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onClick()
                },
            )
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(20.dp),
        )
    }
}
