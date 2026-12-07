package com.ironic7.wavefm

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ironic7.wavefm.ui.WaveFmScreen
import com.ironic7.wavefm.ui.WaveFmViewModel
import com.ironic7.wavefm.ui.theme.AppThemeMode
import com.ironic7.wavefm.ui.theme.WaveFmTheme

class MainActivity : ComponentActivity() {

    private val viewModel: WaveFmViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)

        // Hold native splash cleanly until initial DataStore theme preferences emit
        splashScreen.setKeepOnScreenCondition {
            !viewModel.isInitialStateReady.value
        }

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            val systemDark = isSystemInDarkTheme()
            val useDarkTheme = when (uiState.themeMode) {
                AppThemeMode.SYSTEM -> systemDark
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }

            // Dynamically sync transparent edge-to-edge system bar icon contrast with active theme
            DisposableEffect(useDarkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (useDarkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (useDarkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                )
                onDispose {}
            }

            WaveFmTheme(
                themeMode = uiState.themeMode,
                amoledBlack = uiState.amoledBlack,
                dynamicColor = uiState.dynamicColor,
            ) {
                WaveFmScreen(
                    uiState = uiState,
                    onSelectTab = viewModel::onSelectTab,
                    onToggleMode = viewModel::onToggleMode,
                    onModeSelected = viewModel::onModeSelected,
                    onFrequencyScrub = viewModel::onFrequencyScrub,
                    onFrequencyCommit = viewModel::onFrequencyCommit,
                    onTogglePlayPause = viewModel::onTogglePlayPause,
                    onPreviousOrSeekDown = viewModel::onPreviousOrSeekDown,
                    onNextOrSeekUp = viewModel::onNextOrSeekUp,
                    onShuffleStation = viewModel::onShuffleStation,
                    onVolumeChanged = viewModel::onVolumeChanged,
                    onSetSleepTimer = viewModel::onSetSleepTimer,
                    onAddCustomStream = viewModel::onAddCustomStream,
                    onSelectStation = viewModel::onSelectStation,
                    onToggleCurrentFavorite = viewModel::onToggleCurrentFavorite,
                    onToggleStationFavorite = viewModel::onToggleStationFavorite,
                    onRetryStream = viewModel::onRetryStream,
                    onThemeModeSelected = viewModel::onThemeModeSelected,
                    onAmoledBlackToggled = viewModel::onAmoledBlackToggled,
                    onDynamicColorToggled = viewModel::onDynamicColorToggled,
                    onOpenSleepTimerSheet = viewModel::onOpenSleepTimerSheet,
                    onDismissSleepTimerSheet = viewModel::onDismissSleepTimerSheet,
                    onOpenStreamInfoSheet = viewModel::onOpenStreamInfoSheet,
                    onDismissStreamInfoSheet = viewModel::onDismissStreamInfoSheet,
                    onOpenStatePickerSheet = viewModel::onOpenStatePickerSheet,
                    onDismissStatePickerSheet = viewModel::onDismissStatePickerSheet,
                    onSelectState = viewModel::onSelectState,
                    onSelectGenreFilter = viewModel::onSelectGenreFilter,
                    onSearchQueryChanged = viewModel::onSearchQueryChanged,
                    onRefreshStations = viewModel::onRefreshStations,
                )
            }
        }
    }
}
