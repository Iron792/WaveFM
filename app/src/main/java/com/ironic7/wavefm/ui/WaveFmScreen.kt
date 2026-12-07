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
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.ironic7.wavefm.R
import com.ironic7.wavefm.audio.GenrePalette
import com.ironic7.wavefm.audio.StationArtworkGenerator
import com.ironic7.wavefm.model.RadioControllerState
import com.ironic7.wavefm.model.RadioMode
import com.ironic7.wavefm.model.RadioStation
import com.ironic7.wavefm.ui.components.HeroTunerCard
import com.ironic7.wavefm.ui.components.InlineVolumeSlider
import com.ironic7.wavefm.ui.components.MorphingControlButton
import com.ironic7.wavefm.ui.components.MorphingPlayPausePill
import com.ironic7.wavefm.ui.components.SleekFrequencySlider
import com.ironic7.wavefm.ui.components.SleepTimerBottomSheet
import com.ironic7.wavefm.ui.components.StatePickerBottomSheet
import com.ironic7.wavefm.ui.components.StreamInfoBottomSheet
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
    onAddCustomStream: (String, String) -> Boolean,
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
    val snackbarHostState = remember { SnackbarHostState() }
    var askedNotificationPermission by rememberSaveable { mutableStateOf(false) }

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
        { name: String, url: String ->
            val added = onAddCustomStream(name, url)
            if (added) {
                onSelectTab(WaveFmTab.TUNER)
            }
            added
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
        MaterialTheme.colorScheme.surface
    }

    val useDynamicLightAccent = !isDarkSurface &&
        uiState.dynamicColor &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val targetAccent = when {
        isDarkSurface -> palette.accentColor
        useDynamicLightAccent -> MaterialTheme.colorScheme.primary
        else -> palette.lightAccentColor
    }
    val activeAccent by animateColorAsState(
        targetValue = targetAccent,
        animationSpec = tween(durationMillis = 420),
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
        animationSpec = tween(durationMillis = 480),
        label = "ambientTop",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(surfaceBase)
            .drawBehind {
                val topColor = animatedAmbientTopState.value
                val midColor = if (isDarkSurface) {
                    topColor.copy(alpha = 0.22f).compositeOver(surfaceBase)
                } else {
                    topColor.copy(alpha = 0.26f).compositeOver(surfaceBase)
                }
                drawRect(
                    brush = Brush.verticalGradient(
                        colorStops = if (isDarkSurface) {
                            arrayOf(
                                0.0f to topColor,
                                0.42f to midColor,
                                0.66f to surfaceBase,
                                1.0f to surfaceBase,
                            )
                        } else {
                            arrayOf(
                                0.0f to topColor,
                                0.28f to midColor,
                                0.50f to surfaceBase,
                                1.0f to surfaceBase,
                            )
                        },
                    ),
                )
            },
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(bottom = 88.dp),
                )
            },
        ) { _ ->
            AnimatedContent(
                targetState = uiState.activeTab,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                label = "wavefm_tab_content",
                modifier = Modifier.fillMaxSize(),
            ) { tab ->
                when (tab) {
                    WaveFmTab.TUNER -> {
                        TunerTabContent(
                            uiState = uiState,
                            palette = palette,
                            activeAccent = activeAccent,
                            isDarkSurface = isDarkSurface,
                            onSwitchToOnline = onSwitchToOnline,
                            onToggleMode = onToggleMode,
                            onFrequencyScrub = onFrequencyScrub,
                            onFrequencyCommit = onFrequencyCommit,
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

                    WaveFmTab.STATIONS -> {
                        StationsScreen(
                            stations = uiState.filteredStations,
                            currentStationId = radio.currentStation?.id,
                            favoriteStationIds = uiState.favoriteStationIds,
                            favoriteCount = uiState.favoriteCount,
                            selectedGenre = uiState.selectedGenreFilter,
                            selectedState = uiState.selectedState,
                            searchQuery = uiState.searchQuery,
                            isLoadingStations = uiState.isLoadingStations,
                            accentColor = activeAccent,
                            onSelectGenre = onSelectGenreFilter,
                            onOpenStatePicker = onOpenStatePickerSheet,
                            onSearchQueryChanged = onSearchQueryChanged,
                            onRefreshStations = onRefreshStations,
                            onSelectStationAndOpenTuner = onSelectStationAndOpenTuner,
                            onQuickSwipeTune = onSelectStation,
                            onToggleFavorite = onToggleStationFavorite,
                        )
                    }

                    WaveFmTab.SETTINGS -> {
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
                            onThemeModeSelected = onThemeModeSelected,
                            onAmoledBlackToggled = onAmoledBlackToggled,
                            onDynamicColorToggled = onDynamicColorToggled,
                            onOpenStatePicker = onOpenStatePickerSheet,
                            onVolumeChanged = onVolumeChanged,
                            onOpenSleepTimer = onOpenSleepTimerSheet,
                            onAddCustomStream = onAddCustomStreamAndTune,
                        )
                    }
                }
            }
        }

        // Telegram-style Floating Dock Navigation Bar overlay so lists scroll cleanly underneath
        FloatingDockNavigationBar(
            activeTab = uiState.activeTab,
            isDarkSurface = isDarkSurface,
            amoledBlack = uiState.amoledBlack,
            onSelectTab = onSelectTab,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp),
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

@Composable
private fun FloatingDockNavigationBar(
    activeTab: WaveFmTab,
    isDarkSurface: Boolean,
    amoledBlack: Boolean,
    onSelectTab: (WaveFmTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dockContainerColor = if (isDarkSurface && amoledBlack) {
        Color(0xFF121216).copy(alpha = 0.94f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f)
    }
    val borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val shadowElevation = if (isDarkSurface) 0.dp else 3.dp

    Surface(
        modifier = modifier
            .wrapContentWidth()
            .widthIn(max = 300.dp)
            .height(64.dp)
            .testTag("wavefm_navigation_bar"),
        shape = CircleShape,
        color = dockContainerColor,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = shadowElevation,
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxHeight()
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FloatingDockTabItem(
                selected = activeTab == WaveFmTab.TUNER,
                icon = WaveFmIcons.RadioAntenna,
                label = stringResource(R.string.nav_tuner),
                onClick = { onSelectTab(WaveFmTab.TUNER) },
                testTag = "nav_tab_tuner",
            )
            FloatingDockTabItem(
                selected = activeTab == WaveFmTab.STATIONS,
                icon = WaveFmIcons.StationList,
                label = stringResource(R.string.nav_stations),
                onClick = { onSelectTab(WaveFmTab.STATIONS) },
                testTag = "nav_tab_stations",
            )
            FloatingDockTabItem(
                selected = activeTab == WaveFmTab.SETTINGS,
                icon = WaveFmIcons.TuneSliders,
                label = stringResource(R.string.nav_settings),
                onClick = { onSelectTab(WaveFmTab.SETTINGS) },
                testTag = "nav_tab_settings",
            )
        }
    }
}

@Composable
private fun FloatingDockTabItem(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String,
) {
    val view = LocalView.current
    val pillColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            Color.Transparent
        },
        animationSpec = tween(durationMillis = 180),
        label = "dockTabPill",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(durationMillis = 180),
        label = "dockTabContent",
    )
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .fillMaxHeight()
            .widthIn(min = 84.dp)
            .clip(CircleShape)
            .background(pillColor)
            .semantics { this.selected = selected }
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true),
                role = Role.Tab,
                onClick = {
                    if (!selected) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    onClick()
                },
            )
            .padding(horizontal = 14.dp, vertical = 4.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TunerTabContent(
    uiState: WaveFmUiState,
    palette: GenrePalette,
    activeAccent: Color,
    isDarkSurface: Boolean,
    onSwitchToOnline: () -> Unit,
    onToggleMode: () -> Unit,
    onFrequencyScrub: (Float) -> Unit,
    onFrequencyCommit: (Float) -> Unit,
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
    val radio = uiState.radio

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        val isCompactHeight = maxHeight < 710.dp
        val columnModifier = Modifier
            .fillMaxSize()
            .widthIn(max = 520.dp)
            .then(if (isCompactHeight) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            .padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 92.dp)

        Column(
            modifier = columnModifier,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Minimal brand header with Stream Info on left & active Sleep Timer pill on right
            PlayerTopHeader(
                formattedSleepTimer = uiState.formattedSleepTimer,
                accentColor = activeAccent,
                isDarkSurface = isDarkSurface,
                onOpenStreamInfo = onOpenStreamInfo,
                onOpenSleepTimer = onOpenSleepTimer,
            )

            Spacer(modifier = Modifier.height(10.dp))

            // 1. Full-Bleed Ambient Hero Tuner Canvas
            val cardModifier = if (isCompactHeight) {
                Modifier
                    .fillMaxWidth()
                    .height(216.dp)
            } else {
                Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = true)
            }
            HeroTunerCard(
                radio = radio,
                palette = palette,
                activeAccent = activeAccent,
                isDarkSurface = isDarkSurface,
                onSwitchToOnline = onSwitchToOnline,
                onRetryStream = onRetryStream,
                modifier = cardModifier,
            )

            Spacer(modifier = Modifier.height(14.dp))

            // 2. Sleek Frequency Tuner Slider (87.5 .. 108.0 MHz; locked for AM)
            val amLockedHint = if (radio.isCurrentStationAm) {
                stringResource(
                    R.string.am_slider_locked_hint,
                    radio.currentStation?.frequencyLabel.orEmpty(),
                )
            } else {
                null
            }
            SleekFrequencySlider(
                frequencyMhz = radio.frequencyMhz,
                accentColor = activeAccent,
                isDarkSurface = isDarkSurface,
                enabled = radio.isFmSliderEnabled,
                disabledHint = amLockedHint,
                onScrub = onFrequencyScrub,
                onCommit = onFrequencyCommit,
            )

            Spacer(modifier = Modifier.height(12.dp))

            // 3. Centered Station Title, Subtitle & Monospace Bitrate Spec
            CenteredStationInfo(
                radio = radio,
                isDarkSurface = isDarkSurface,
            )

            Spacer(modifier = Modifier.height(16.dp))

            // 4. Primary Transport Row: Prev + 148x64 Morphing Play/Pause Pill + Next
            PrimaryTransportRow(
                mode = radio.mode,
                isPlaying = radio.isPlaying,
                isBuffering = radio.isBuffering,
                accentColor = activeAccent,
                isDarkSurface = isDarkSurface,
                onPreviousOrSeekDown = onPreviousOrSeekDown,
                onTogglePlayPause = onTogglePlayPause,
                onNextOrSeekUp = onNextOrSeekUp,
            )

            Spacer(modifier = Modifier.height(16.dp))

            // 5. 4x 64dp Material 3 Expressive Morphing Action Buttons
            ExpressiveQuickActionsRow(
                mode = radio.mode,
                isFavorite = uiState.isCurrentFavorite,
                isSleepTimerActive = uiState.isSleepTimerActive,
                formattedSleepTimer = uiState.formattedSleepTimer,
                accentColor = activeAccent,
                isDarkSurface = isDarkSurface,
                onToggleMode = onToggleMode,
                onToggleFavorite = onToggleCurrentFavorite,
                onOpenSleepTimer = onOpenSleepTimer,
                onShuffleStation = onShuffleStation,
            )

            Spacer(modifier = Modifier.height(10.dp))

            // 6. Inline Volume Slider synced with AudioManager.STREAM_MUSIC
            InlineVolumeSlider(
                volumeFraction = uiState.volumeFraction,
                accentColor = activeAccent,
                isDarkSurface = isDarkSurface,
                onVolumeChanged = onVolumeChanged,
            )
        }
    }
}

@Composable
private fun PlayerTopHeader(
    formattedSleepTimer: String?,
    accentColor: Color,
    isDarkSurface: Boolean,
    onOpenStreamInfo: () -> Unit,
    onOpenSleepTimer: () -> Unit,
) {
    val textColor = if (isDarkSurface) Color.White else MaterialTheme.colorScheme.onBackground
    val iconTint = if (isDarkSurface) Color.White.copy(alpha = 0.72f) else MaterialTheme.colorScheme.onSurfaceVariant

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
    ) {
        IconButton(
            onClick = onOpenStreamInfo,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .size(48.dp)
                .testTag("utility_stream_info_button"),
        ) {
            Icon(
                imageVector = WaveFmIcons.InfoCircle,
                contentDescription = stringResource(R.string.cd_stream_info),
                tint = iconTint,
                modifier = Modifier.size(21.dp),
            )
        }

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
    radio: RadioControllerState,
    isDarkSurface: Boolean,
) {
    val primaryTitle = radio.currentStation?.name
        ?: stringResource(R.string.offline_manual_frequency_title)

    val subtitle = if (radio.mode == RadioMode.ONLINE) {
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

    val qualityLabel = radio.audioQualitySpec
        ?: if (radio.mode == RadioMode.OFFLINE) {
            stringResource(R.string.quality_fm_hardware)
        } else {
            radio.currentStation?.bitrateLabel ?: stringResource(R.string.online_stream_badge)
        }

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
        verticalArrangement = Arrangement.spacedBy(3.dp),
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
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("station_subtitle"),
        )
        Text(
            text = qualityLabel,
            style = FrequencyMonoLabelStyle.copy(fontSize = 11.sp),
            color = subtitleColor.copy(alpha = 0.74f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("audio_quality_badge"),
        )
    }
}

@Composable
private fun PrimaryTransportRow(
    mode: RadioMode,
    isPlaying: Boolean,
    isBuffering: Boolean,
    accentColor: Color,
    isDarkSurface: Boolean,
    onPreviousOrSeekDown: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNextOrSeekUp: () -> Unit,
) {
    val primaryIconTint = if (isDarkSurface) Color.White else MaterialTheme.colorScheme.onBackground

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onPreviousOrSeekDown,
            modifier = Modifier
                .size(52.dp)
                .testTag("previous_seek_down_button"),
        ) {
            Icon(
                imageVector = WaveFmIcons.SkipPrevious,
                contentDescription = stringResource(
                    if (mode == RadioMode.ONLINE) R.string.cd_previous_station else R.string.cd_seek_down
                ),
                tint = primaryIconTint,
                modifier = Modifier.size(30.dp),
            )
        }

        MorphingPlayPausePill(
            isPlaying = isPlaying,
            isBuffering = isBuffering,
            accentColor = accentColor,
            onClick = onTogglePlayPause,
        )

        IconButton(
            onClick = onNextOrSeekUp,
            modifier = Modifier
                .size(52.dp)
                .testTag("next_seek_up_button"),
        ) {
            Icon(
                imageVector = WaveFmIcons.SkipNext,
                contentDescription = stringResource(
                    if (mode == RadioMode.ONLINE) R.string.cd_next_station else R.string.cd_seek_up
                ),
                tint = primaryIconTint,
                modifier = Modifier.size(30.dp),
            )
        }
    }
}

@Composable
private fun ExpressiveQuickActionsRow(
    mode: RadioMode,
    isFavorite: Boolean,
    isSleepTimerActive: Boolean,
    formattedSleepTimer: String?,
    accentColor: Color,
    isDarkSurface: Boolean,
    onToggleMode: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onShuffleStation: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("expressive_actions_row"),
        horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.Top,
    ) {
        MorphingControlButton(
            icon = if (mode == RadioMode.ONLINE) WaveFmIcons.StreamWaves else WaveFmIcons.Headphones,
            label = stringResource(
                if (mode == RadioMode.ONLINE) R.string.action_mode_online else R.string.action_mode_offline
            ),
            contentDescription = stringResource(R.string.cd_toggle_mode),
            isActive = mode == RadioMode.OFFLINE,
            accentColor = accentColor,
            isDarkSurface = isDarkSurface,
            onClick = onToggleMode,
            testTag = "mode_toggle_button",
        )

        MorphingControlButton(
            icon = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
            label = stringResource(R.string.action_favorite),
            contentDescription = stringResource(
                if (isFavorite) R.string.cd_favorite_remove else R.string.cd_favorite_add
            ),
            isActive = isFavorite,
            accentColor = accentColor,
            isDarkSurface = isDarkSurface,
            onClick = onToggleFavorite,
            testTag = "favorite_toggle_button",
        )

        MorphingControlButton(
            icon = WaveFmIcons.BedtimeMoon,
            label = formattedSleepTimer ?: stringResource(R.string.action_timer),
            contentDescription = stringResource(R.string.cd_sleep_timer),
            isActive = isSleepTimerActive,
            accentColor = accentColor,
            isDarkSurface = isDarkSurface,
            onClick = onOpenSleepTimer,
            testTag = "utility_sleep_timer_button",
        )

        MorphingControlButton(
            icon = WaveFmIcons.Shuffle,
            label = stringResource(R.string.action_shuffle),
            contentDescription = stringResource(R.string.cd_shuffle_station),
            isActive = false,
            accentColor = accentColor,
            isDarkSurface = isDarkSurface,
            onClick = onShuffleStation,
            testTag = "shuffle_station_button",
        )
    }
}
