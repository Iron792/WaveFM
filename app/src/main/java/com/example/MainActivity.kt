package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.WaveFmScreen
import com.example.ui.WaveFmViewModel
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.WaveFmTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        setContent {
            val viewModel: WaveFmViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            val systemDark = isSystemInDarkTheme()
            val useDarkTheme = when (uiState.themeMode) {
                AppThemeMode.SYSTEM -> systemDark
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK, AppThemeMode.AMOLED -> true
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
                dynamicColor = uiState.dynamicColor,
            ) {
                WaveFmScreen(
                    uiState = uiState,
                    onModeSelected = viewModel::onModeSelected,
                    onFrequencyScrub = viewModel::onFrequencyScrub,
                    onFrequencyCommit = viewModel::onFrequencyCommit,
                    onStepFrequency = viewModel::onStepFrequency,
                    onTogglePlayPause = viewModel::onTogglePlayPause,
                    onPreviousOrSeekDown = viewModel::onPreviousOrSeekDown,
                    onNextOrSeekUp = viewModel::onNextOrSeekUp,
                    onSelectStation = viewModel::onSelectStation,
                    onSelectOfflinePreset = viewModel::onSelectOfflinePreset,
                    onToggleCurrentFavorite = viewModel::onToggleCurrentFavorite,
                    onToggleStationFavorite = viewModel::onToggleStationFavorite,
                    onRetryStream = viewModel::onRetryStream,
                    onThemeModeSelected = viewModel::onThemeModeSelected,
                    onAmoledBlackToggled = viewModel::onAmoledBlackToggled,
                    onDynamicColorToggled = viewModel::onDynamicColorToggled,
                    onOpenSettingsSheet = viewModel::onOpenSettingsSheet,
                    onDismissSettingsSheet = viewModel::onDismissSettingsSheet,
                    onOpenStationsSheet = viewModel::onOpenStationsSheet,
                    onDismissStationsSheet = viewModel::onDismissStationsSheet,
                    onSelectGenreFilter = viewModel::onSelectGenreFilter,
                    onSearchQueryChanged = viewModel::onSearchQueryChanged,
                    onRefreshStations = viewModel::onRefreshStations,
                )
            }
        }
    }
}
