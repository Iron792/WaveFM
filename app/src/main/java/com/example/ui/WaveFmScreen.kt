package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.model.FmBandConfig
import com.example.model.FmStatusReason
import com.example.model.PlaybackState
import com.example.model.RadioMode
import com.example.model.RadioStation
import com.example.ui.components.FrequencyDial
import com.example.ui.components.SettingsBottomSheet
import com.example.ui.components.StationDirectorySheet
import com.example.ui.icons.WaveFmIcons
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.FrequencyDisplayStyle
import com.example.ui.theme.FrequencyMonoLabelStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WaveFmScreen(
    uiState: WaveFmUiState,
    onModeSelected: (RadioMode) -> Unit,
    onFrequencyScrub: (Float) -> Unit,
    onFrequencyCommit: (Float) -> Unit,
    onStepFrequency: (Int) -> Unit,
    onTogglePlayPause: () -> Unit,
    onPreviousOrSeekDown: () -> Unit,
    onNextOrSeekUp: () -> Unit,
    onSelectStation: (RadioStation) -> Unit,
    onSelectOfflinePreset: (Float) -> Unit,
    onToggleCurrentFavorite: () -> Unit,
    onToggleStationFavorite: (String) -> Unit,
    onRetryStream: () -> Unit,
    onThemeModeSelected: (AppThemeMode) -> Unit,
    onAmoledBlackToggled: (Boolean) -> Unit,
    onDynamicColorToggled: (Boolean) -> Unit,
    onOpenSettingsSheet: () -> Unit,
    onDismissSettingsSheet: () -> Unit,
    onOpenStationsSheet: () -> Unit,
    onDismissStationsSheet: () -> Unit,
    onSelectGenreFilter: (String?) -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onRefreshStations: () -> Unit,
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var askedNotificationPermission by rememberSaveable { mutableStateOf(false) }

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
        onResult = { /* Playback proceeds regardless; notification appears when granted */ },
    )

    val triggerPlayPauseWithPermissionCheck: () -> Unit = {
        val radio = uiState.radio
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

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = WaveFmIcons.RadioAntenna,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onOpenStationsSheet,
                        modifier = Modifier.testTag("open_stations_button"),
                    ) {
                        Icon(
                            imageVector = WaveFmIcons.StationList,
                            contentDescription = stringResource(R.string.cd_all_stations),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = onOpenSettingsSheet,
                        modifier = Modifier.testTag("open_settings_button"),
                    ) {
                        Icon(
                            imageVector = WaveFmIcons.TuneSliders,
                            contentDescription = stringResource(R.string.cd_settings),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                // 1. Mode Switcher (Online vs Offline FM)
                ModeSwitcherRow(
                    selectedMode = uiState.radio.mode,
                    onModeSelected = onModeSelected,
                )

                // 2. Main Precision Tuner Console
                TunerConsoleCard(
                    uiState = uiState,
                    onFrequencyScrub = onFrequencyScrub,
                    onFrequencyCommit = onFrequencyCommit,
                    onStepDown = { onStepFrequency(-1) },
                    onStepUp = { onStepFrequency(1) },
                    onSwitchToOnline = { onModeSelected(RadioMode.ONLINE) },
                    onRetryStream = onRetryStream,
                )

                // 3. Flat Tonal Playback Controls
                PlaybackControlBar(
                    mode = uiState.radio.mode,
                    isPlaying = uiState.radio.isPlaying,
                    isBuffering = uiState.radio.isBuffering,
                    isFavorite = uiState.isCurrentFavorite,
                    onToggleFavorite = onToggleCurrentFavorite,
                    onPreviousOrSeekDown = onPreviousOrSeekDown,
                    onTogglePlayPause = triggerPlayPauseWithPermissionCheck,
                    onNextOrSeekUp = onNextOrSeekUp,
                    onOpenStations = onOpenStationsSheet,
                )

                // 4. Saved Presets / Favorites Strip
                SavedPresetsSection(
                    mode = uiState.radio.mode,
                    currentFrequencyLabel = uiState.radio.formattedFrequency,
                    currentStationId = uiState.radio.currentStation?.id,
                    favoriteStations = uiState.favoriteStations,
                    favoriteOfflineFrequencies = uiState.favoriteOfflineFrequencies,
                    onSelectStation = onSelectStation,
                    onSelectOfflinePreset = onSelectOfflinePreset,
                    onBrowseAll = onOpenStationsSheet,
                )

                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    if (uiState.showSettingsSheet) {
        SettingsBottomSheet(
            themeMode = uiState.themeMode,
            dynamicColor = uiState.dynamicColor,
            offlineStatus = uiState.radio.offlineStatus,
            onThemeModeSelected = onThemeModeSelected,
            onAmoledBlackToggled = onAmoledBlackToggled,
            onDynamicColorToggled = onDynamicColorToggled,
            onDismiss = onDismissSettingsSheet,
        )
    }

    if (uiState.showStationsSheet) {
        StationDirectorySheet(
            stations = uiState.filteredStations,
            currentStationId = uiState.radio.currentStation?.id,
            favoriteStationIds = uiState.favoriteStationIds,
            selectedGenre = uiState.selectedGenreFilter,
            searchQuery = uiState.searchQuery,
            isLoadingStations = uiState.isLoadingStations,
            onSelectGenre = onSelectGenreFilter,
            onSearchQueryChanged = onSearchQueryChanged,
            onRefreshStations = onRefreshStations,
            onSelectStation = onSelectStation,
            onToggleFavorite = onToggleStationFavorite,
            onDismiss = onDismissStationsSheet,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModeSwitcherRow(
    selectedMode: RadioMode,
    onModeSelected: (RadioMode) -> Unit,
) {
    SingleChoiceSegmentedButtonRow(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("mode_switcher"),
    ) {
        SegmentedButton(
            selected = selectedMode == RadioMode.ONLINE,
            onClick = { onModeSelected(RadioMode.ONLINE) },
            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
            icon = {
                Icon(
                    imageVector = WaveFmIcons.StreamWaves,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            },
            colors = SegmentedButtonDefaults.colors(
                activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                inactiveContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                activeBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                inactiveBorderColor = MaterialTheme.colorScheme.outlineVariant,
            ),
            modifier = Modifier.testTag("mode_online_button"),
        ) {
            Text(
                text = stringResource(R.string.mode_online),
                style = MaterialTheme.typography.labelLarge,
            )
        }

        SegmentedButton(
            selected = selectedMode == RadioMode.OFFLINE,
            onClick = { onModeSelected(RadioMode.OFFLINE) },
            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
            icon = {
                Icon(
                    imageVector = WaveFmIcons.Headphones,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            },
            colors = SegmentedButtonDefaults.colors(
                activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                inactiveContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                activeBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                inactiveBorderColor = MaterialTheme.colorScheme.outlineVariant,
            ),
            modifier = Modifier.testTag("mode_offline_button"),
        ) {
            Text(
                text = stringResource(R.string.mode_offline),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun TunerConsoleCard(
    uiState: WaveFmUiState,
    onFrequencyScrub: (Float) -> Unit,
    onFrequencyCommit: (Float) -> Unit,
    onStepDown: () -> Unit,
    onStepUp: () -> Unit,
    onSwitchToOnline: () -> Unit,
    onRetryStream: () -> Unit,
) {
    val radio = uiState.radio

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top technical status strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Text(
                        text = stringResource(
                            if (radio.mode == RadioMode.ONLINE) {
                                R.string.online_stream_badge
                            } else {
                                R.string.offline_tuner_badge
                            }
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }

                StatusPill(
                    mode = radio.mode,
                    playbackState = radio.playbackState,
                    offlineReason = radio.offlineStatus.reason,
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Hero Tabular Frequency Display (e.g., 98.3 MHz)
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.testTag("frequency_readout"),
            ) {
                Text(
                    text = radio.formattedFrequency,
                    style = FrequencyDisplayStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.unit_mhz),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 11.dp),
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Station Name & Metadata / Offline Band Subtitle
            val primaryTitle = if (radio.mode == RadioMode.ONLINE) {
                radio.currentStation?.name ?: stringResource(R.string.offline_manual_frequency_title)
            } else {
                stringResource(R.string.offline_manual_frequency_title)
            }

            val secondarySubtitle = if (radio.mode == RadioMode.ONLINE) {
                radio.liveMetadataTitle ?: radio.currentStation?.let {
                    "${it.genre} • ${it.location} • ${it.bitrateLabel}"
                }.orEmpty()
            } else {
                stringResource(
                    if (radio.offlineStatus.isHeadsetAntennaConnected) {
                        R.string.offline_headset_connected
                    } else {
                        R.string.offline_headset_disconnected
                    }
                )
            }

            Text(
                text = primaryTitle,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("station_title"),
            )

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SignalEqualizerBars(isPlaying = radio.isPlaying)
                Text(
                    text = secondarySubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Contextual Offline Hardware Notice or Online Stream Error Notice
            AnimatedVisibility(
                visible = radio.mode == RadioMode.OFFLINE &&
                    radio.offlineStatus.reason != FmStatusReason.READY,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                OfflineNoticeBanner(
                    reason = radio.offlineStatus.reason,
                    onSwitchToOnline = onSwitchToOnline,
                    modifier = Modifier.padding(top = 14.dp),
                )
            }

            AnimatedVisibility(
                visible = radio.mode == RadioMode.ONLINE && radio.playbackState == PlaybackState.ERROR,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                OnlineErrorBanner(
                    errorMessage = radio.errorMessage,
                    onRetry = onRetryStream,
                    modifier = Modifier.padding(top = 14.dp),
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Custom Interactive FM Dial
            FrequencyDial(
                frequencyMhz = radio.frequencyMhz,
                mode = radio.mode,
                stations = uiState.allStations,
                onScrub = onFrequencyScrub,
                onCommit = onFrequencyCommit,
                onStepDown = onStepDown,
                onStepUp = onStepUp,
            )
        }
    }
}

@Composable
private fun StatusPill(
    mode: RadioMode,
    playbackState: PlaybackState,
    offlineReason: FmStatusReason,
) {
    val labelRes = when {
        mode == RadioMode.OFFLINE && offlineReason == FmStatusReason.ANTENNA_REQUIRED ->
            R.string.status_no_antenna
        mode == RadioMode.OFFLINE && offlineReason == FmStatusReason.HARDWARE_UNSUPPORTED ->
            R.string.status_no_hardware
        playbackState == PlaybackState.PLAYING -> R.string.status_playing
        playbackState == PlaybackState.BUFFERING -> R.string.status_buffering
        playbackState == PlaybackState.SEEKING -> R.string.status_seeking
        playbackState == PlaybackState.ERROR -> R.string.status_error
        playbackState == PlaybackState.PAUSED -> R.string.status_paused
        else -> R.string.status_stopped
    }

    val isLive = playbackState == PlaybackState.PLAYING
    val isWarning = (mode == RadioMode.OFFLINE && offlineReason != FmStatusReason.READY) ||
        playbackState == PlaybackState.ERROR

    val containerColor = when {
        isLive -> MaterialTheme.colorScheme.primaryContainer
        isWarning -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val contentColor = when {
        isLive -> MaterialTheme.colorScheme.onPrimaryContainer
        isWarning -> MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = CircleShape,
        color = containerColor,
        modifier = Modifier.testTag("playback_status_pill"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Canvas(modifier = Modifier.size(6.dp)) {
                drawCircle(color = contentColor)
            }
            Text(
                text = stringResource(labelRes),
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
            )
        }
    }
}

@Composable
private fun SignalEqualizerBars(isPlaying: Boolean) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val idleColor = MaterialTheme.colorScheme.outlineVariant

    if (!isPlaying) {
        Canvas(modifier = Modifier.size(width = 16.dp, height = 14.dp)) {
            val barWidth = 3.dp.toPx()
            val gap = (size.width - barWidth * 3f) / 2f
            val barHeight = (size.height * 0.28f).coerceAtLeast(3.dp.toPx())
            for (index in 0 until 3) {
                drawRoundRect(
                    color = idleColor,
                    topLeft = Offset(index * (barWidth + gap), size.height - barHeight),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                )
            }
        }
        return
    }

    val infiniteTransition = rememberInfiniteTransition(label = "eq")
    val bar1 by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
        label = "bar1",
    )
    val bar2 by infiniteTransition.animateFloat(
        initialValue = 0.9f,
        targetValue = 0.3f,
        animationSpec = infiniteRepeatable(tween(340), RepeatMode.Reverse),
        label = "bar2",
    )
    val bar3 by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(490), RepeatMode.Reverse),
        label = "bar3",
    )

    Canvas(modifier = Modifier.size(width = 16.dp, height = 14.dp)) {
        val barWidth = 3.dp.toPx()
        val gap = (size.width - barWidth * 3f) / 2f
        val heights = floatArrayOf(bar1, bar2, bar3)

        for (index in 0 until 3) {
            val barHeight = (size.height * heights[index]).coerceAtLeast(3.dp.toPx())
            drawRoundRect(
                color = primaryColor,
                topLeft = Offset(index * (barWidth + gap), size.height - barHeight),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}

@Composable
private fun OfflineNoticeBanner(
    reason: FmStatusReason,
    onSwitchToOnline: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val messageRes = if (reason == FmStatusReason.ANTENNA_REQUIRED) {
        R.string.offline_headset_needed_detail
    } else {
        R.string.offline_no_chip_detail
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("offline_notice_banner"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = if (reason == FmStatusReason.ANTENNA_REQUIRED) {
                        WaveFmIcons.Headphones
                    } else {
                        Icons.Filled.Warning
                    },
                    contentDescription = stringResource(R.string.cd_antenna_status),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = stringResource(messageRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            FilledTonalButton(
                onClick = onSwitchToOnline,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                modifier = Modifier
                    .align(Alignment.End)
                    .testTag("switch_to_online_button"),
            ) {
                Icon(
                    imageVector = WaveFmIcons.StreamWaves,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.offline_switch_to_online),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}

@Composable
private fun OnlineErrorBanner(
    errorMessage: String?,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("online_error_banner"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = errorMessage ?: stringResource(R.string.error_stream_unavailable),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
            )
            FilledTonalButton(
                onClick = onRetry,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier.testTag("retry_stream_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.error_retry),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}

@Composable
private fun PlaybackControlBar(
    mode: RadioMode,
    isPlaying: Boolean,
    isBuffering: Boolean,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onPreviousOrSeekDown: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNextOrSeekUp: () -> Unit,
    onOpenStations: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Favorite toggle
            FilledTonalIconButton(
                onClick = onToggleFavorite,
                shape = CircleShape,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = if (isFavorite) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    contentColor = if (isFavorite) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                ),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("favorite_toggle_button"),
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = stringResource(
                        if (isFavorite) R.string.cd_favorite_remove else R.string.cd_favorite_add
                    ),
                    modifier = Modifier.size(22.dp),
                )
            }

            // Previous / Seek Down
            FilledTonalIconButton(
                onClick = onPreviousOrSeekDown,
                shape = CircleShape,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
                modifier = Modifier
                    .size(54.dp)
                    .testTag("previous_seek_down_button"),
            ) {
                Icon(
                    imageVector = WaveFmIcons.SkipPrevious,
                    contentDescription = stringResource(
                        if (mode == RadioMode.ONLINE) R.string.cd_previous_station else R.string.cd_seek_down
                    ),
                    modifier = Modifier.size(26.dp),
                )
            }

            // Prominent flat Play / Pause button
            FilledIconButton(
                onClick = onTogglePlayPause,
                shape = CircleShape,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier
                    .size(72.dp)
                    .testTag("play_pause_button"),
            ) {
                AnimatedContent(
                    targetState = Triple(isBuffering, isPlaying, mode),
                    transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(150)) },
                    label = "play_icon",
                ) { (buffering, playing, _) ->
                    when {
                        buffering -> CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 3.dp,
                        )
                        playing -> Icon(
                            imageVector = WaveFmIcons.Pause,
                            contentDescription = stringResource(R.string.cd_pause),
                            modifier = Modifier.size(34.dp),
                        )
                        else -> Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = stringResource(R.string.cd_play),
                            modifier = Modifier.size(36.dp),
                        )
                    }
                }
            }

            // Next / Seek Up
            FilledTonalIconButton(
                onClick = onNextOrSeekUp,
                shape = CircleShape,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
                modifier = Modifier
                    .size(54.dp)
                    .testTag("next_seek_up_button"),
            ) {
                Icon(
                    imageVector = WaveFmIcons.SkipNext,
                    contentDescription = stringResource(
                        if (mode == RadioMode.ONLINE) R.string.cd_next_station else R.string.cd_seek_up
                    ),
                    modifier = Modifier.size(26.dp),
                )
            }

            // Directory quick trigger
            FilledTonalIconButton(
                onClick = onOpenStations,
                shape = CircleShape,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("stations_shortcut_button"),
            ) {
                Icon(
                    imageVector = WaveFmIcons.StationList,
                    contentDescription = stringResource(R.string.cd_all_stations),
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
private fun SavedPresetsSection(
    mode: RadioMode,
    currentFrequencyLabel: String,
    currentStationId: String?,
    favoriteStations: List<RadioStation>,
    favoriteOfflineFrequencies: List<Float>,
    onSelectStation: (RadioStation) -> Unit,
    onSelectOfflinePreset: (Float) -> Unit,
    onBrowseAll: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.section_favorites),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            TextButton(
                onClick = onBrowseAll,
                modifier = Modifier.testTag("browse_all_stations_button"),
            ) {
                Text(
                    text = stringResource(R.string.button_browse_all),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }

        val isEmpty = if (mode == RadioMode.ONLINE) {
            favoriteStations.isEmpty()
        } else {
            favoriteOfflineFrequencies.isEmpty()
        }

        if (isEmpty) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = stringResource(R.string.empty_favorites_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.empty_favorites_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else if (mode == RadioMode.ONLINE) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("favorites_lazy_row"),
            ) {
                items(favoriteStations, key = { it.id }) { station ->
                    val isSelected = station.id == currentStationId
                    PresetCard(
                        frequencyLabel = station.frequencyLabel,
                        title = station.name,
                        subtitle = station.genre,
                        isSelected = isSelected,
                        onClick = { onSelectStation(station) },
                        testTag = "preset_card_${station.id}",
                    )
                }
            }
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("offline_favorites_lazy_row"),
            ) {
                items(favoriteOfflineFrequencies, key = { it }) { freq ->
                    val label = FmBandConfig.formatFrequency(freq)
                    PresetCard(
                        frequencyLabel = label,
                        title = "$label MHz",
                        subtitle = stringResource(R.string.fm_band_badge),
                        isSelected = label == currentFrequencyLabel,
                        onClick = { onSelectOfflinePreset(freq) },
                        testTag = "offline_preset_$label",
                    )
                }
            }
        }
    }
}

@Composable
private fun PresetCard(
    frequencyLabel: String,
    title: String,
    subtitle: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    Surface(
        modifier = Modifier
            .width(142.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = MaterialTheme.shapes.medium,
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (isSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = frequencyLabel,
                    style = FrequencyMonoLabelStyle,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                if (isSelected) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(7.dp),
                    ) {}
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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
