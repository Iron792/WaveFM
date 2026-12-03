package com.example.ui

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.RadioController
import com.example.audio.UnifiedRadioController
import com.example.data.StationRepository
import com.example.data.WaveFmPreferencesRepository
import com.example.data.WaveFmUserPreferences
import com.example.model.FmBandConfig
import com.example.model.RadioControllerState
import com.example.model.RadioMode
import com.example.model.RadioStation
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
data class WaveFmUiState(
    val radio: RadioControllerState = RadioControllerState(),
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val allStations: List<RadioStation> = StationRepository.stations,
    val filteredStations: List<RadioStation> = StationRepository.stations,
    val favoriteStations: List<RadioStation> = emptyList(),
    val favoriteStationIds: Set<String> = emptySet(),
    val favoriteOfflineFrequencies: List<Float> = emptyList(),
    val isCurrentFavorite: Boolean = false,
    val showSettingsSheet: Boolean = false,
    val showStationsSheet: Boolean = false,
    val selectedGenreFilter: String? = null,
)

private data class SheetUiState(
    val showSettingsSheet: Boolean = false,
    val showStationsSheet: Boolean = false,
    val selectedGenreFilter: String? = null,
)

class WaveFmViewModel(
    application: Application,
) : AndroidViewModel(application) {

    private val preferencesRepository = WaveFmPreferencesRepository(application)
    private val radioController: RadioController = UnifiedRadioController(application)
    private val sheetState = MutableStateFlow(SheetUiState())

    val uiState: StateFlow<WaveFmUiState> = combine(
        radioController.state,
        preferencesRepository.preferencesFlow,
        sheetState,
    ) { radioState, prefs, sheets ->
        buildUiState(radioState, prefs, sheets)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = WaveFmUiState(
            radio = radioController.state.value,
            favoriteStations = StationRepository.stations.filter {
                it.id in StationRepository.defaultFavoriteIds
            },
            favoriteStationIds = StationRepository.defaultFavoriteIds,
            isCurrentFavorite = true,
        ),
    )

    init {
        radioController.connect()
        viewModelScope.launch {
            runCatching {
                val saved = withContext(Dispatchers.IO) {
                    preferencesRepository.preferencesFlow.first()
                }
                val current = radioController.state.value
                if (!current.isPlaying && !current.isBuffering) {
                    if (saved.lastMode == RadioMode.OFFLINE) {
                        radioController.switchMode(RadioMode.OFFLINE)
                        radioController.commitFrequency(saved.lastFrequencyMhz)
                    } else {
                        val station = StationRepository.findClosestStation(saved.lastFrequencyMhz)
                        radioController.selectStation(station, autoPlay = false)
                    }
                }
            }
        }
    }

    fun onModeSelected(mode: RadioMode) {
        radioController.switchMode(mode)
        persistCurrentSession()
    }

    fun onFrequencyScrub(frequencyMhz: Float) {
        radioController.scrubFrequency(frequencyMhz)
    }

    fun onFrequencyCommit(frequencyMhz: Float) {
        radioController.commitFrequency(frequencyMhz)
        persistCurrentSession()
    }

    fun onStepFrequency(deltaSteps: Int) {
        radioController.stepFrequency(deltaSteps)
        persistCurrentSession()
    }

    fun onTogglePlayPause() {
        radioController.togglePlayPause()
    }

    fun onPreviousOrSeekDown() {
        radioController.previousOrSeekDown()
        persistCurrentSession()
    }

    fun onNextOrSeekUp() {
        radioController.nextOrSeekUp()
        persistCurrentSession()
    }

    fun onSelectStation(station: RadioStation) {
        radioController.selectStation(station, autoPlay = true)
        persistCurrentSession()
    }

    fun onSelectOfflinePreset(frequencyMhz: Float) {
        if (radioController.state.value.mode != RadioMode.OFFLINE) {
            radioController.switchMode(RadioMode.OFFLINE)
        }
        radioController.commitFrequency(frequencyMhz)
        persistCurrentSession()
    }

    fun onToggleCurrentFavorite() {
        val current = radioController.state.value
        viewModelScope.launch(Dispatchers.IO) {
            if (current.mode == RadioMode.ONLINE) {
                val station = current.currentStation
                    ?: StationRepository.findClosestStation(current.frequencyMhz)
                preferencesRepository.toggleFavoriteStation(station.id)
            } else {
                preferencesRepository.toggleFavoriteOfflineFrequency(current.frequencyMhz)
            }
        }
    }

    fun onToggleStationFavorite(stationId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.toggleFavoriteStation(stationId)
        }
    }

    fun onRetryStream() {
        radioController.retryOnlineStream()
    }

    fun onThemeModeSelected(mode: AppThemeMode) {
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.setThemeMode(mode)
        }
    }

    fun onAmoledBlackToggled(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.setThemeMode(
                if (enabled) AppThemeMode.AMOLED else AppThemeMode.DARK
            )
        }
    }

    fun onDynamicColorToggled(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.setDynamicColor(enabled)
        }
    }

    fun onOpenSettingsSheet() {
        sheetState.update { it.copy(showSettingsSheet = true) }
    }

    fun onDismissSettingsSheet() {
        sheetState.update { it.copy(showSettingsSheet = false) }
    }

    fun onOpenStationsSheet() {
        sheetState.update { it.copy(showStationsSheet = true) }
    }

    fun onDismissStationsSheet() {
        sheetState.update { it.copy(showStationsSheet = false) }
    }

    fun onSelectGenreFilter(genre: String?) {
        sheetState.update { it.copy(selectedGenreFilter = genre) }
    }

    private fun persistCurrentSession() {
        val snapshot = radioController.state.value
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.saveLastSession(snapshot.mode, snapshot.frequencyMhz)
        }
    }

    private fun buildUiState(
        radioState: RadioControllerState,
        prefs: WaveFmUserPreferences,
        sheets: SheetUiState,
    ): WaveFmUiState {
        val favoriteStations = StationRepository.stations.filter { it.id in prefs.favoriteStationIds }
        val filteredStations = if (sheets.selectedGenreFilter == null) {
            StationRepository.stations
        } else {
            StationRepository.stations.filter { it.genre == sheets.selectedGenreFilter }
        }
        val offlinePresetFloats = prefs.favoriteOfflineFrequencies
            .mapNotNull { it.toFloatOrNull() }
            .map { FmBandConfig.snapFrequency(it) }
            .sorted()

        val isCurrentFavorite = if (radioState.mode == RadioMode.ONLINE) {
            val stationId = radioState.currentStation?.id
            stationId != null && stationId in prefs.favoriteStationIds
        } else {
            radioState.formattedFrequency in prefs.favoriteOfflineFrequencies
        }

        return WaveFmUiState(
            radio = radioState,
            themeMode = prefs.themeMode,
            dynamicColor = prefs.dynamicColor,
            allStations = StationRepository.stations,
            filteredStations = filteredStations,
            favoriteStations = favoriteStations,
            favoriteStationIds = prefs.favoriteStationIds,
            favoriteOfflineFrequencies = offlinePresetFloats,
            isCurrentFavorite = isCurrentFavorite,
            showSettingsSheet = sheets.showSettingsSheet,
            showStationsSheet = sheets.showStationsSheet,
            selectedGenreFilter = sheets.selectedGenreFilter,
        )
    }

    override fun onCleared() {
        radioController.release()
        super.onCleared()
    }
}
