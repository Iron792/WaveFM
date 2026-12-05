package com.ironic7.wavefm.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.ironic7.wavefm.R
import com.ironic7.wavefm.audio.StationArtworkGenerator
import com.ironic7.wavefm.model.RadioControllerState
import com.ironic7.wavefm.model.RadioMode
import com.ironic7.wavefm.model.RadioStation
import com.ironic7.wavefm.ui.components.HeroTunerCard
import com.ironic7.wavefm.ui.components.InlineVolumeSlider
import com.ironic7.wavefm.ui.components.SettingsBottomSheet
import com.ironic7.wavefm.ui.components.SleekFrequencySlider
import com.ironic7.wavefm.ui.components.SleepTimerBottomSheet
import com.ironic7.wavefm.ui.components.StationDirectorySheet
import com.ironic7.wavefm.ui.components.StreamInfoBottomSheet
import com.ironic7.wavefm.ui.icons.WaveFmIcons
import com.ironic7.wavefm.ui.theme.AppThemeMode
import com.ironic7.wavefm.ui.theme.FrequencyMonoLabelStyle

@Composable
fun WaveFmScreen(
    uiState: WaveFmUiState,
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
    onOpenSettingsSheet: () -> Unit,
    onDismissSettingsSheet: () -> Unit,
    onOpenStationsSheet: () -> Unit,
    onDismissStationsSheet: () -> Unit,
    onOpenSleepTimerSheet: () -> Unit,
    onDismissSleepTimerSheet: () -> Unit,
    onOpenStreamInfoSheet: () -> Unit,
    onDismissStreamInfoSheet: () -> Unit,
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
                    topColor.copy(alpha = 0.28f).compositeOver(surfaceBase)
                }
                drawRect(
                    brush = Brush.verticalGradient(
                        colorStops = if (isDarkSurface) {
                            arrayOf(
                                0.0f to topColor,
                                0.44f to midColor,
                                0.68f to surfaceBase,
                                1.0f to surfaceBase,
                            )
                        } else {
                            arrayOf(
                                0.0f to topColor,
                                0.30f to midColor,
                                0.52f to surfaceBase,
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
                    modifier = Modifier.navigationBarsPadding(),
                )
            },
        ) { _ ->
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
                contentAlignment = Alignment.TopCenter,
            ) {
                val isCompactHeight = maxHeight < 640.dp
                val columnModifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 520.dp)
                    .then(if (isCompactHeight) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                    .padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 10.dp)

                Column(
                    modifier = columnModifier,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // Minimal top header bar with breathing room below status bar
                    PlayerTopHeader(
                        formattedSleepTimer = uiState.formattedSleepTimer,
                        accentColor = activeAccent,
                        isDarkSurface = isDarkSurface,
                        onOpenSleepTimer = onOpenSleepTimerSheet,
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // 1. Hero Tuner Card
                    val cardModifier = if (isCompactHeight) {
                        Modifier
                            .fillMaxWidth()
                            .height(236.dp)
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

                    Spacer(modifier = Modifier.height(18.dp))

                    // 2. Sleek Thin Frequency Tuner Slider (87.5 .. 108.0 MHz; locked for AM stations)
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

                    Spacer(modifier = Modifier.height(16.dp))

                    // 3. Centered Station Title & Live ICY / Clean Subtitle
                    CenteredStationInfo(
                        radio = radio,
                        isDarkSurface = isDarkSurface,
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    // 4. 5-Button Playback Row with Prominent Accent Play/Pause Button
                    PlayerTransportRow(
                        mode = radio.mode,
                        isPlaying = radio.isPlaying,
                        isBuffering = radio.isBuffering,
                        accentColor = activeAccent,
                        isDarkSurface = isDarkSurface,
                        onToggleMode = onToggleMode,
                        onPreviousOrSeekDown = onPreviousOrSeekDown,
                        onTogglePlayPause = triggerPlayPauseWithPermissionCheck,
                        onNextOrSeekUp = onNextOrSeekUp,
                        onShuffleStation = onShuffleStation,
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // 5. Inline Volume Slider synced with AudioManager.STREAM_MUSIC
                    InlineVolumeSlider(
                        volumeFraction = uiState.volumeFraction,
                        accentColor = activeAccent,
                        isDarkSurface = isDarkSurface,
                        onVolumeChanged = onVolumeChanged,
                    )

                    // 6. Audio Quality Spec Badge (monospace technical readout)
                    val qualityLabel = radio.audioQualitySpec
                        ?: if (radio.mode == RadioMode.OFFLINE) {
                            stringResource(R.string.quality_fm_hardware)
                        } else {
                            radio.currentStation?.bitrateLabel ?: stringResource(R.string.online_stream_badge)
                        }
                    Text(
                        text = qualityLabel,
                        style = FrequencyMonoLabelStyle.copy(fontSize = 11.sp),
                        color = if (isDarkSurface) {
                            Color.White.copy(alpha = 0.48f)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(top = 4.dp, bottom = 14.dp)
                            .testTag("audio_quality_badge"),
                    )

                    // 7. 5-Icon Bottom Utility Bar
                    BottomUtilityBar(
                        isFavorite = uiState.isCurrentFavorite,
                        isSleepTimerActive = uiState.isSleepTimerActive,
                        accentColor = activeAccent,
                        isDarkSurface = isDarkSurface,
                        onOpenStreamInfo = onOpenStreamInfoSheet,
                        onToggleFavorite = onToggleCurrentFavorite,
                        onOpenSleepTimer = onOpenSleepTimerSheet,
                        onOpenStations = onOpenStationsSheet,
                        onOpenSettings = onOpenSettingsSheet,
                    )
                }
            }
        }
    }

    if (uiState.showSettingsSheet) {
        SettingsBottomSheet(
            themeMode = uiState.themeMode,
            amoledBlack = uiState.amoledBlack,
            dynamicColor = uiState.dynamicColor,
            accentColor = activeAccent,
            offlineStatus = radio.offlineStatus,
            onThemeModeSelected = onThemeModeSelected,
            onAmoledBlackToggled = onAmoledBlackToggled,
            onDynamicColorToggled = onDynamicColorToggled,
            onAddCustomStream = onAddCustomStream,
            onDismiss = onDismissSettingsSheet,
        )
    }

    if (uiState.showStationsSheet) {
        StationDirectorySheet(
            stations = uiState.filteredStations,
            currentStationId = radio.currentStation?.id,
            favoriteStationIds = uiState.favoriteStationIds,
            favoriteCount = uiState.favoriteCount,
            selectedGenre = uiState.selectedGenreFilter,
            searchQuery = uiState.searchQuery,
            isLoadingStations = uiState.isLoadingStations,
            accentColor = activeAccent,
            onSelectGenre = onSelectGenreFilter,
            onSearchQueryChanged = onSearchQueryChanged,
            onRefreshStations = onRefreshStations,
            onSelectStation = onSelectStation,
            onToggleFavorite = onToggleStationFavorite,
            onDismiss = onDismissStationsSheet,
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

    val titleColor = if (isDarkSurface) Color.White else MaterialTheme.colorScheme.onBackground
    val subtitleColor = if (isDarkSurface) {
        Color.White.copy(alpha = 0.68f)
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
    onToggleMode: () -> Unit,
    onPreviousOrSeekDown: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNextOrSeekUp: () -> Unit,
    onShuffleStation: () -> Unit,
) {
    val primaryIconTint = if (isDarkSurface) Color.White else MaterialTheme.colorScheme.onBackground
    val secondaryIconTint = if (isDarkSurface) {
        Color.White.copy(alpha = 0.72f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    // High-contrast accent Play/Pause fill with crisp readable foreground icon
    val playContainerColor = accentColor
    val playContentColor = if (accentColor.luminance() > 0.42f) Color(0xFF101216) else Color.White

    val playInteractionSource = remember { MutableInteractionSource() }
    val isPlayPressed by playInteractionSource.collectIsPressedAsState()
    // Deferred graphicsLayer state read: press spring runs on RenderThread with zero recomposition
    val playScaleState = animateFloatAsState(
        targetValue = if (isPlayPressed) 0.91f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "playButtonScale",
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 1. Online / Offline mode toggle
        FilledTonalIconButton(
            onClick = onToggleMode,
            shape = CircleShape,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = if (mode == RadioMode.OFFLINE) {
                    accentColor.copy(alpha = 0.22f)
                } else {
                    Color.Transparent
                },
                contentColor = if (mode == RadioMode.OFFLINE) accentColor else secondaryIconTint,
            ),
            modifier = Modifier
                .size(48.dp)
                .testTag("mode_toggle_button"),
        ) {
            Icon(
                imageVector = if (mode == RadioMode.ONLINE) {
                    WaveFmIcons.StreamWaves
                } else {
                    WaveFmIcons.Headphones
                },
                contentDescription = stringResource(R.string.cd_toggle_mode),
                modifier = Modifier.size(22.dp),
            )
        }

        // 2. Previous Station / Seek Down
        IconButton(
            onClick = onPreviousOrSeekDown,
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
                modifier = Modifier.size(30.dp),
            )
        }

        // 3. Prominent Circular Accent Play / Pause Button (flat, no drop shadow, tactile press scale)
        FilledIconButton(
            onClick = onTogglePlayPause,
            shape = CircleShape,
            interactionSource = playInteractionSource,
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = playContainerColor,
                contentColor = playContentColor,
            ),
            modifier = Modifier
                .size(72.dp)
                .graphicsLayer {
                    val s = playScaleState.value
                    scaleX = s
                    scaleY = s
                }
                .testTag("play_pause_button"),
        ) {
            AnimatedContent(
                targetState = Pair(isBuffering, isPlaying),
                transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(140)) },
                label = "play_icon",
            ) { (buffering, playing) ->
                when {
                    buffering -> CircularProgressIndicator(
                        modifier = Modifier.size(26.dp),
                        color = playContentColor,
                        strokeWidth = 2.8.dp,
                    )
                    playing -> Icon(
                        imageVector = WaveFmIcons.Pause,
                        contentDescription = stringResource(R.string.cd_pause),
                        modifier = Modifier.size(32.dp),
                    )
                    else -> Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = stringResource(R.string.cd_play),
                        modifier = Modifier.size(36.dp),
                    )
                }
            }
        }

        // 4. Next Station / Seek Up
        IconButton(
            onClick = onNextOrSeekUp,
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
                modifier = Modifier.size(30.dp),
            )
        }

        // 5. Random / Shuffle Station
        IconButton(
            onClick = onShuffleStation,
            modifier = Modifier
                .size(48.dp)
                .testTag("shuffle_station_button"),
        ) {
            Icon(
                imageVector = WaveFmIcons.Shuffle,
                contentDescription = stringResource(R.string.cd_shuffle_station),
                tint = secondaryIconTint,
                modifier = Modifier.size(21.dp),
            )
        }
    }
}

@Composable
private fun BottomUtilityBar(
    isFavorite: Boolean,
    isSleepTimerActive: Boolean,
    accentColor: Color,
    isDarkSurface: Boolean,
    onOpenStreamInfo: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenStations: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val idleTint = if (isDarkSurface) {
        Color.White.copy(alpha = 0.68f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp)
            .testTag("bottom_utility_bar"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 1. Live Info / Stream Details
        IconButton(
            onClick = onOpenStreamInfo,
            modifier = Modifier
                .size(48.dp)
                .testTag("utility_stream_info_button"),
        ) {
            Icon(
                imageVector = WaveFmIcons.InfoCircle,
                contentDescription = stringResource(R.string.cd_stream_info),
                tint = idleTint,
                modifier = Modifier.size(21.dp),
            )
        }

        // 2. Favorite Toggle
        IconButton(
            onClick = onToggleFavorite,
            modifier = Modifier
                .size(48.dp)
                .testTag("favorite_toggle_button"),
        ) {
            Icon(
                imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                contentDescription = stringResource(
                    if (isFavorite) R.string.cd_favorite_remove else R.string.cd_favorite_add
                ),
                tint = if (isFavorite) accentColor else idleTint,
                modifier = Modifier.size(22.dp),
            )
        }

        // 3. Sleep Timer
        IconButton(
            onClick = onOpenSleepTimer,
            modifier = Modifier
                .size(48.dp)
                .testTag("utility_sleep_timer_button"),
        ) {
            Icon(
                imageVector = WaveFmIcons.BedtimeMoon,
                contentDescription = stringResource(R.string.cd_sleep_timer),
                tint = if (isSleepTimerActive) accentColor else idleTint,
                modifier = Modifier.size(21.dp),
            )
        }

        // 4. Indian Radio Directory
        IconButton(
            onClick = onOpenStations,
            modifier = Modifier
                .size(48.dp)
                .testTag("open_stations_button"),
        ) {
            Icon(
                imageVector = WaveFmIcons.StationList,
                contentDescription = stringResource(R.string.cd_all_stations),
                tint = idleTint,
                modifier = Modifier.size(22.dp),
            )
        }

        // 5. Settings
        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier
                .size(48.dp)
                .testTag("open_settings_button"),
        ) {
            Icon(
                imageVector = WaveFmIcons.TuneSliders,
                contentDescription = stringResource(R.string.cd_settings),
                tint = idleTint,
                modifier = Modifier.size(21.dp),
            )
        }
    }
}
