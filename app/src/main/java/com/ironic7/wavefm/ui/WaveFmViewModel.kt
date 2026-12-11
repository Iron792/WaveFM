package com.ironic7.wavefm.ui

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ironic7.wavefm.audio.RadioController
import com.ironic7.wavefm.audio.SystemVolumeMonitor
import com.ironic7.wavefm.audio.UnifiedRadioController
import com.ironic7.wavefm.data.IndianStates
import com.ironic7.wavefm.data.StationRepository
import com.ironic7.wavefm.data.WaveFmPreferencesRepository
import com.ironic7.wavefm.data.WaveFmUserPreferences
import com.ironic7.wavefm.model.ImmutableList
import com.ironic7.wavefm.model.ImmutableMap
import com.ironic7.wavefm.model.ImmutableSet
import com.ironic7.wavefm.model.RadioControllerState
import com.ironic7.wavefm.model.RadioMode
import com.ironic7.wavefm.model.RadioStation
import com.ironic7.wavefm.ui.components.FastScrollSection
import com.ironic7.wavefm.ui.components.GroupedCardPosition
import com.ironic7.wavefm.ui.components.groupedCardPosition
import com.ironic7.wavefm.ui.theme.AppThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

enum class WaveFmTab {
    TUNER,
    STATIONS,
    SETTINGS,
}

enum class StationGroupKind {
    BHOPAL_LOCAL,
    PINNED_FAVORITES,
    ALL_INDIA,
    REGIONAL_STATE,
    MATCHING,
}

@Immutable
data class StationGroupSection(
    val id: String,
    val kind: StationGroupKind,
    val stations: ImmutableList<RadioStation>,
)

@Immutable
sealed interface StationListItem {
    val id: String
    val contentType: String

    @Immutable
    data class Header(
        override val id: String,
        val kind: StationGroupKind,
        val isFirstGroup: Boolean,
    ) : StationListItem {
        override val contentType: String = "header"
    }

    @Immutable
    data class StationRow(
        override val id: String,
        val station: RadioStation,
        val cardPosition: GroupedCardPosition,
    ) : StationListItem {
        override val contentType: String = "station"
    }
}

@Immutable
data class WaveFmUiState(
    val radio: RadioControllerState = RadioControllerState(),
    val activeTab: WaveFmTab = WaveFmTab.TUNER,
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val amoledBlack: Boolean = true,
    val dynamicColor: Boolean = true,
    val volumeFraction: Float = 0.7f,
    val sleepTimerRemainingSeconds: Int? = null,
    val filteredStations: ImmutableList<RadioStation> = ImmutableList(StationRepository.fallbackStations),
    val stationGroups: ImmutableList<StationGroupSection> = ImmutableList(),
    val stationItems: ImmutableList<StationListItem> = ImmutableList(),
    val fastScrollSections: ImmutableList<FastScrollSection> = ImmutableList(),
    val favoriteCount: Int = 0,
    val favoriteStationIds: ImmutableSet<String> = ImmutableSet(),
    val isCurrentFavorite: Boolean = false,
    val isInitialLoading: Boolean = true,
    val isLoadingStations: Boolean = false,
    val loadingStateName: String? = null,
    val isValidatingCustomStream: Boolean = false,
    val showSleepTimerSheet: Boolean = false,
    val showStreamInfoSheet: Boolean = false,
    val showStatePickerSheet: Boolean = false,
    val selectedGenreFilter: String? = null,
    val selectedState: String = IndianStates.ALL_STATES,
    val regionalAllStatesCount: Int = 0,
    val stateStationCounts: ImmutableMap<String, Int> = ImmutableMap(),
    val searchQuery: String = "",
) {
    val isSleepTimerActive: Boolean
        get() = (sleepTimerRemainingSeconds ?: 0) > 0

    val formattedSleepTimer: String?
        get() = sleepTimerRemainingSeconds?.takeIf { it > 0 }?.let { totalSeconds ->
            val mins = totalSeconds / 60
            val secs = totalSeconds % 60
            String.format(Locale.US, "%d:%02d", mins, secs)
        }
}

private data class UtilityUiState(
    val activeTab: WaveFmTab = WaveFmTab.TUNER,
    val sleepTimerRemainingSeconds: Int? = null,
    val showSleepTimerSheet: Boolean = false,
    val showStreamInfoSheet: Boolean = false,
    val showStatePickerSheet: Boolean = false,
    val selectedGenreFilter: String? = null,
    val searchQuery: String = "",
    val isValidatingCustomStream: Boolean = false,
)

private data class DirectoryFilterQuery(
    val selectedGenre: String?,
    val selectedState: String,
    val searchQuery: String,
)

private data class LoadingStatusSnapshot(
    val isLoadingLive: Boolean,
    val loadingRegionName: String?,
    val isInitialCacheLoaded: Boolean,
)

private data class StationDirectorySnapshot(
    val filteredStations: ImmutableList<RadioStation>,
    val stationGroups: ImmutableList<StationGroupSection>,
    val stationItems: ImmutableList<StationListItem>,
    val fastScrollSections: ImmutableList<FastScrollSection>,
    val favoriteCount: Int,
    val favoriteStationIds: ImmutableSet<String>,
    val selectedRegion: String,
    val regionalAllStatesCount: Int,
    val stateStationCounts: ImmutableMap<String, Int>,
    val isInitialLoading: Boolean,
    val isLoadingLive: Boolean,
    val loadingRegionName: String?,
)

class WaveFmViewModel(
    application: Application,
) : AndroidViewModel(application) {

    private val preferencesRepository = WaveFmPreferencesRepository(application)
    private val radioController: RadioController = UnifiedRadioController(application)
    private val volumeMonitor = SystemVolumeMonitor(application)
    private val _isInitialStateReady = MutableStateFlow(false)
    val isInitialStateReady: StateFlow<Boolean> = _isInitialStateReady
    private val utilityState = MutableStateFlow(UtilityUiState())
    private var sleepTimerJob: Job? = null

    val selectedRegion: StateFlow<String> = StationRepository.selectedRegion
    val activeQueue: StateFlow<List<RadioStation>> = StationRepository.activeQueue

    @OptIn(FlowPreview::class)
    private val debouncedSearchQueryFlow = utilityState
        .map { it.searchQuery }
        .distinctUntilChanged()
        .debounce { query -> if (query.isBlank()) 0L else 120L }

    private val directoryFilterQueryFlow = combine(
        utilityState.map { it.selectedGenreFilter }.distinctUntilChanged(),
        debouncedSearchQueryFlow,
        StationRepository.selectedRegion,
    ) { genre, search, region ->
        DirectoryFilterQuery(
            selectedGenre = genre,
            selectedState = region,
            searchQuery = search,
        )
    }.distinctUntilChanged()

    private val favoriteIdsFlow = preferencesRepository.preferencesFlow
        .map { it.favoriteStationIds }
        .distinctUntilChanged()

    private val directoryLoadingStatusFlow = combine(
        StationRepository.isLoadingLive,
        StationRepository.loadingRegionName,
        StationRepository.isInitialCacheLoaded,
    ) { isLoadingLive, loadingRegionName, isInitialCacheLoaded ->
        LoadingStatusSnapshot(
            isLoadingLive = isLoadingLive,
            loadingRegionName = loadingRegionName,
            isInitialCacheLoaded = isInitialCacheLoaded,
        )
    }.distinctUntilChanged()

    // Heavy station search/genre/state filtering runs off the Main thread and ONLY when directory inputs change —
    // never on volume slider drags, frequency scrubs, or 1-second sleep timer ticks.
    private val directorySnapshotFlow = combine(
        StationRepository.stationsFlow,
        directoryLoadingStatusFlow,
        favoriteIdsFlow,
        directoryFilterQueryFlow,
    ) { allStations, loadingStatus, favIds, query ->
        val selectedRegionValue = query.selectedState
        val isSpecificRegion = selectedRegionValue != IndianStates.ALL_STATES

        // Keep repository activeQueue locked to the selected region / category
        StationRepository.updateQueueContext(
            region = selectedRegionValue,
            selectedGenre = query.selectedGenre,
            favoriteIds = favIds,
        )

        val regionalAllStatesCount = allStations.count {
            it.genre.equals(StationRepository.GENRE_REGIONAL, ignoreCase = true)
        }
        val stateCounts = HashMap<String, Int>(IndianStates.allRegionsSorted.size)
        for (station in allStations) {
            val canonical = StationRepository.resolveCanonicalState(station)
            if (canonical != IndianStates.NATIONAL && canonical != IndianStates.ALL_STATES) {
                stateCounts[canonical] = (stateCounts[canonical] ?: 0) + 1
            }
        }

        // Strict regional boundary: when a specific state is selected, ONLY stations in that state appear
        val basePool = if (isSpecificRegion) {
            StationRepository.stationsForRegion(selectedRegionValue, allStations)
        } else {
            allStations
        }
        val favoriteCount = basePool.count { it.id in favIds }

        val trimmedQuery = query.searchQuery.trim()
        val filtered = basePool.filter { station ->
            val genreMatches = when (query.selectedGenre) {
                null -> true
                StationRepository.FILTER_FAVORITES -> station.id in favIds
                StationRepository.GENRE_REGIONAL -> if (isSpecificRegion) {
                    true
                } else {
                    station.genre.equals(StationRepository.GENRE_REGIONAL, ignoreCase = true)
                }
                else -> station.genre.equals(query.selectedGenre, ignoreCase = true)
            }
            val queryMatches = trimmedQuery.isEmpty() ||
                station.name.contains(trimmedQuery, ignoreCase = true) ||
                station.location.contains(trimmedQuery, ignoreCase = true) ||
                station.state.contains(trimmedQuery, ignoreCase = true) ||
                station.displaySubtitle.contains(trimmedQuery, ignoreCase = true) ||
                station.language.contains(trimmedQuery, ignoreCase = true) ||
                station.genre.contains(trimmedQuery, ignoreCase = true) ||
                station.frequencyLabel.contains(trimmedQuery, ignoreCase = true) ||
                station.displayFrequencyNumber.contains(trimmedQuery, ignoreCase = true) ||
                (station.isAmStation && trimmedQuery.equals("am", ignoreCase = true))
            genreMatches && queryMatches
        }
        val precomputedGroups = buildStationGroups(
            filtered = filtered,
            favoriteIds = favIds,
            selectedGenre = query.selectedGenre,
            selectedRegion = selectedRegionValue,
            searchQuery = trimmedQuery,
        )
        val precomputedItems = flattenStationGroups(precomputedGroups)
        val precomputedFastScroll = buildFastScrollSections(precomputedGroups)

        StationDirectorySnapshot(
            filteredStations = ImmutableList(filtered),
            stationGroups = ImmutableList(precomputedGroups),
            stationItems = ImmutableList(precomputedItems),
            fastScrollSections = ImmutableList(precomputedFastScroll),
            favoriteCount = favoriteCount,
            favoriteStationIds = ImmutableSet(favIds),
            selectedRegion = selectedRegionValue,
            regionalAllStatesCount = regionalAllStatesCount,
            stateStationCounts = ImmutableMap(stateCounts),
            isInitialLoading = !loadingStatus.isInitialCacheLoaded,
            isLoadingLive = loadingStatus.isLoadingLive,
            loadingRegionName = loadingStatus.loadingRegionName,
        )
    }.flowOn(Dispatchers.Default)

    private val initialGroups = buildStationGroups(
        filtered = StationRepository.stations,
        favoriteIds = StationRepository.defaultFavoriteIds,
        selectedGenre = null,
        selectedRegion = StationRepository.selectedRegion.value,
        searchQuery = "",
    )

    val uiState: StateFlow<WaveFmUiState> = combine(
        radioController.state,
        preferencesRepository.preferencesFlow,
        directorySnapshotFlow,
        volumeMonitor.volumeFraction,
        utilityState,
    ) { radioState, prefs, directory, volumeFraction, utility ->
        buildUiState(
            radioState = radioState,
            prefs = prefs,
            directory = directory,
            volumeFraction = volumeFraction,
            utility = utility,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = WaveFmUiState(
            radio = radioController.state.value,
            volumeFraction = volumeMonitor.volumeFraction.value,
            filteredStations = ImmutableList(StationRepository.stations),
            stationGroups = ImmutableList(initialGroups),
            stationItems = ImmutableList(flattenStationGroups(initialGroups)),
            fastScrollSections = ImmutableList(buildFastScrollSections(initialGroups)),
            favoriteCount = StationRepository.stations.count {
                it.id in StationRepository.defaultFavoriteIds
            },
            favoriteStationIds = ImmutableSet(StationRepository.defaultFavoriteIds),
            isCurrentFavorite = true,
        ),
    )

    init {
        volumeMonitor.start()
        radioController.connect()
        viewModelScope.launch {
            try {
                val saved = withContext(Dispatchers.IO) {
                    preferencesRepository.preferencesFlow.first()
                }
                val initialQueue = StationRepository.setSelectedRegion(saved.selectedRegion)
                val current = radioController.state.value
                if (!current.isPlaying && !current.isBuffering) {
                    if (saved.lastMode == RadioMode.OFFLINE) {
                        radioController.switchMode(RadioMode.OFFLINE)
                        radioController.commitFrequency(saved.lastFrequencyMhz)
                    } else {
                        val station = StationRepository.findClosestInQueue(
                            frequencyMhz = saved.lastFrequencyMhz,
                            queue = initialQueue,
                        ) ?: initialQueue.firstOrNull()
                        if (station != null) {
                            radioController.selectStation(station, autoPlay = false)
                        }
                    }
                } else if (saved.selectedRegion != IndianStates.ALL_STATES) {
                    radioController.syncWithActiveRegion(saved.selectedRegion, initialQueue)
                }

                if (saved.selectedRegion != IndianStates.ALL_STATES) {
                    launch(Dispatchers.IO) {
                        runCatching {
                            StationRepository.fetchAndCacheStateStations(
                                getApplication(),
                                saved.selectedRegion,
                            )
                        }
                    }
                }
            } catch (_: Throwable) {
                // Keep default theme and fallback station cleanly
            } finally {
                _isInitialStateReady.value = true
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                StationRepository.initializeAndRefresh(getApplication(), forceRefresh = false)
            }
        }
    }

    fun onRefreshStations() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                StationRepository.initializeAndRefresh(getApplication(), forceRefresh = true)
                val region = StationRepository.selectedRegion.value
                if (region != IndianStates.ALL_STATES) {
                    StationRepository.fetchAndCacheStateStations(getApplication(), region)
                }
            }
        }
    }

    fun onModeSelected(mode: RadioMode) {
        radioController.switchMode(mode)
        persistCurrentSession()
    }

    fun onToggleMode() {
        val nextMode = if (radioController.state.value.mode == RadioMode.ONLINE) {
            RadioMode.OFFLINE
        } else {
            RadioMode.ONLINE
        }
        onModeSelected(nextMode)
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

    fun onShuffleStation() {
        radioController.playRandomStation()
        persistCurrentSession()
    }

    fun onVolumeChanged(fraction: Float) {
        volumeMonitor.setVolumeFraction(fraction)
    }

    fun onSetSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        radioController.setStreamVolume(1f)

        if (minutes <= 0) {
            utilityState.update { it.copy(sleepTimerRemainingSeconds = null) }
            return
        }

        val totalSeconds = minutes * 60
        utilityState.update { it.copy(sleepTimerRemainingSeconds = totalSeconds) }

        sleepTimerJob = viewModelScope.launch(Dispatchers.Default) {
            var remaining = totalSeconds
            while (remaining > 5) {
                delay(1_000L)
                remaining -= 1
                utilityState.update { it.copy(sleepTimerRemainingSeconds = remaining) }
            }

            // Smooth 5-second linear volume fade-out before pausing playback cleanly
            val fadeSteps = 50 // 50 x 100ms = 5 seconds
            for (step in fadeSteps downTo 1) {
                val secsLeft = ((step + 9) / 10).coerceAtLeast(1)
                utilityState.update { it.copy(sleepTimerRemainingSeconds = secsLeft) }
                radioController.setStreamVolume(step.toFloat() / fadeSteps.toFloat())
                delay(100L)
            }

            radioController.setStreamVolume(0f)
            radioController.pause()
            delay(150L)
            radioController.setStreamVolume(1f)
            utilityState.update { it.copy(sleepTimerRemainingSeconds = null) }
        }
    }

    fun onAddCustomStream(
        name: String,
        url: String,
        onAdded: () -> Unit = {},
    ) {
        if (utilityState.value.isValidatingCustomStream) return
        val cleanName = name.trim()
        val trimmedUrl = url.trim()
        if (cleanName.isBlank() || !isValidStreamUrl(trimmedUrl)) {
            return
        }
        utilityState.update { it.copy(isValidatingCustomStream = true) }
        viewModelScope.launch(Dispatchers.IO) {
            val startedAtMs = System.currentTimeMillis()
            try {
                // Lightweight non-blocking connection probe (gracefully hands off to Media3 even if server rejects Range/HEAD)
                probeCustomStreamUrl(trimmedUrl)
                val elapsed = System.currentTimeMillis() - startedAtMs
                if (elapsed < 280L) {
                    delay(280L - elapsed)
                }
                val added = StationRepository.addCustomStation(
                    context = getApplication(),
                    name = cleanName,
                    streamUrl = trimmedUrl,
                )
                withContext(Dispatchers.Main.immediate) {
                    radioController.selectStation(added, autoPlay = true)
                    persistCurrentSession()
                    onAdded()
                }
            } finally {
                utilityState.update { it.copy(isValidatingCustomStream = false) }
            }
        }
    }

    private fun probeCustomStreamUrl(streamUrl: String) {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(streamUrl).openConnection() as? HttpURLConnection)?.apply {
                requestMethod = "GET"
                connectTimeout = 2_000
                readTimeout = 1_500
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "WaveFM/1.0")
                setRequestProperty("Range", "bytes=0-0")
            }
            connection?.connect()
            connection?.responseCode
        } catch (_: Throwable) {
            // Let Media3 ExoPlayer handle specialized Icecast/HLS handshakes directly
        } finally {
            connection?.disconnect()
        }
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
                    ?: StationRepository.findClosestInQueue(current.frequencyMhz)
                    ?: return@launch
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
            preferencesRepository.setAmoledBlack(enabled)
        }
    }

    fun onDynamicColorToggled(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.setDynamicColor(enabled)
        }
    }

    fun onSelectTab(tab: WaveFmTab) {
        utilityState.update { it.copy(activeTab = tab) }
    }

    fun onOpenSleepTimerSheet() {
        utilityState.update { it.copy(showSleepTimerSheet = true) }
    }

    fun onDismissSleepTimerSheet() {
        utilityState.update { it.copy(showSleepTimerSheet = false) }
    }

    fun onOpenStreamInfoSheet() {
        utilityState.update { it.copy(showStreamInfoSheet = true) }
    }

    fun onDismissStreamInfoSheet() {
        utilityState.update { it.copy(showStreamInfoSheet = false) }
    }

    fun onOpenStatePickerSheet() {
        utilityState.update { it.copy(showStatePickerSheet = true) }
    }

    fun onDismissStatePickerSheet() {
        utilityState.update { it.copy(showStatePickerSheet = false) }
    }

    fun onSelectState(stateName: String) {
        val valid = if (IndianStates.isValidRegion(stateName)) stateName else IndianStates.ALL_STATES
        utilityState.update { it.copy(showStatePickerSheet = false) }

        // 1. Rebuild activeQueue immediately and sync playback + MediaSession metadata
        val newQueue = StationRepository.setSelectedRegion(valid)
        radioController.syncWithActiveRegion(valid, newQueue)
        persistCurrentSession()

        // 2. Persist single source of truth in DataStore & fetch additional state streams on demand
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.setSelectedRegion(valid)
            if (valid != IndianStates.ALL_STATES) {
                runCatching {
                    StationRepository.fetchAndCacheStateStations(getApplication(), valid)
                }
                val refreshedQueue = StationRepository.activeQueue.value
                withContext(Dispatchers.Main.immediate) {
                    if (StationRepository.selectedRegion.value == valid) {
                        radioController.syncWithActiveRegion(valid, refreshedQueue)
                    }
                }
            }
        }
    }

    fun onSelectGenreFilter(genre: String?) {
        utilityState.update { it.copy(selectedGenreFilter = genre) }
        val activeState = StationRepository.selectedRegion.value
        StationRepository.updateQueueContext(
            region = activeState,
            selectedGenre = genre,
            favoriteIds = uiState.value.favoriteStationIds.items,
        )
        if (genre == StationRepository.GENRE_REGIONAL && activeState != IndianStates.ALL_STATES) {
            viewModelScope.launch(Dispatchers.IO) {
                runCatching {
                    StationRepository.fetchAndCacheStateStations(getApplication(), activeState)
                }
            }
        }
    }

    fun onSearchQueryChanged(query: String) {
        utilityState.update { it.copy(searchQuery = query) }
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
        directory: StationDirectorySnapshot,
        volumeFraction: Float,
        utility: UtilityUiState,
    ): WaveFmUiState {
        val isCurrentFavorite = if (radioState.mode == RadioMode.ONLINE) {
            val stationId = radioState.currentStation?.id
            stationId != null && stationId in directory.favoriteStationIds
        } else {
            radioState.formattedFrequency in prefs.favoriteOfflineFrequencies
        }

        return WaveFmUiState(
            radio = radioState,
            activeTab = utility.activeTab,
            themeMode = prefs.themeMode,
            amoledBlack = prefs.amoledBlack,
            dynamicColor = prefs.dynamicColor,
            volumeFraction = volumeFraction,
            sleepTimerRemainingSeconds = utility.sleepTimerRemainingSeconds,
            filteredStations = directory.filteredStations,
            stationGroups = directory.stationGroups,
            stationItems = directory.stationItems,
            fastScrollSections = directory.fastScrollSections,
            favoriteCount = directory.favoriteCount,
            favoriteStationIds = directory.favoriteStationIds,
            isCurrentFavorite = isCurrentFavorite,
            isInitialLoading = directory.isInitialLoading,
            isLoadingStations = directory.isLoadingLive,
            loadingStateName = directory.loadingRegionName,
            isValidatingCustomStream = utility.isValidatingCustomStream,
            showSleepTimerSheet = utility.showSleepTimerSheet,
            showStreamInfoSheet = utility.showStreamInfoSheet,
            showStatePickerSheet = utility.showStatePickerSheet,
            selectedGenreFilter = utility.selectedGenreFilter,
            selectedState = directory.selectedRegion,
            regionalAllStatesCount = directory.regionalAllStatesCount,
            stateStationCounts = directory.stateStationCounts,
            searchQuery = utility.searchQuery,
        )
    }

    private fun buildStationGroups(
        filtered: List<RadioStation>,
        favoriteIds: Set<String>,
        selectedGenre: String?,
        selectedRegion: String,
        searchQuery: String,
    ): List<StationGroupSection> {
        if (filtered.isEmpty()) return emptyList()

        val isSpecificRegion = selectedRegion != IndianStates.ALL_STATES
        val isUnfilteredAll = selectedGenre == null && searchQuery.isEmpty()

        return if (isSpecificRegion) {
            if (isUnfilteredAll) {
                val favorites = filtered.filter { it.id in favoriteIds }
                val favIdSet = favorites.mapTo(HashSet()) { it.id }
                val regionalRest = filtered
                    .filter { it.id !in favIdSet }
                    .sortedBy { it.name.lowercase(Locale.US) }
                buildList {
                    if (favorites.isNotEmpty()) {
                        add(StationGroupSection("pinned_favorites", StationGroupKind.PINNED_FAVORITES, ImmutableList(favorites)))
                    }
                    if (regionalRest.isNotEmpty()) {
                        add(StationGroupSection("filtered", StationGroupKind.REGIONAL_STATE, ImmutableList(regionalRest)))
                    }
                }
            } else {
                val sorted = filtered.sortedBy { it.name.lowercase(Locale.US) }
                val kind = if (selectedGenre == StationRepository.GENRE_REGIONAL && searchQuery.isEmpty()) {
                    StationGroupKind.REGIONAL_STATE
                } else {
                    StationGroupKind.MATCHING
                }
                listOf(StationGroupSection("filtered", kind, ImmutableList(sorted)))
            }
        } else if (isUnfilteredAll) {
            val bhopal = filtered.filter { it.location.contains("Bhopal", ignoreCase = true) }
            val bhopalIds = bhopal.mapTo(HashSet()) { it.id }
            val favorites = filtered.filter { it.id !in bhopalIds && it.id in favoriteIds }
            val usedIds = HashSet<String>(bhopalIds.size + favorites.size).apply {
                addAll(bhopalIds)
                favorites.forEach { add(it.id) }
            }
            val allIndia = filtered
                .filter { it.id !in usedIds }
                .sortedBy { it.name.lowercase(Locale.US) }

            buildList {
                if (bhopal.isNotEmpty()) {
                    add(StationGroupSection("bhopal_local", StationGroupKind.BHOPAL_LOCAL, ImmutableList(bhopal)))
                }
                if (favorites.isNotEmpty()) {
                    add(StationGroupSection("pinned_favorites", StationGroupKind.PINNED_FAVORITES, ImmutableList(favorites)))
                }
                if (allIndia.isNotEmpty()) {
                    add(StationGroupSection("all_india", StationGroupKind.ALL_INDIA, ImmutableList(allIndia)))
                }
            }
        } else {
            val sorted = filtered.sortedBy { it.name.lowercase(Locale.US) }
            listOf(StationGroupSection("filtered", StationGroupKind.MATCHING, ImmutableList(sorted)))
        }
    }

    private fun flattenStationGroups(
        groups: List<StationGroupSection>,
    ): List<StationListItem> {
        if (groups.isEmpty()) return emptyList()
        val capacity = groups.sumOf { it.stations.items.size + 1 }
        val flattened = ArrayList<StationListItem>(capacity)
        groups.forEachIndexed { groupIdx, group ->
            flattened += StationListItem.Header(
                id = "header_${group.id}",
                kind = group.kind,
                isFirstGroup = groupIdx == 0,
            )
            val stations = group.stations.items
            val count = stations.size
            for (index in 0 until count) {
                val station = stations[index]
                flattened += StationListItem.StationRow(
                    id = "${group.id}_${station.id}",
                    station = station,
                    cardPosition = groupedCardPosition(index, count),
                )
            }
        }
        return flattened
    }

    private fun buildFastScrollSections(
        groups: List<StationGroupSection>,
    ): List<FastScrollSection> {
        if (groups.isEmpty()) return emptyList()
        val sections = ArrayList<FastScrollSection>(28)
        val seenLetters = HashSet<String>()
        // Index 0 in StationsScreen LazyColumn is reserved for the scrollable Filter/State header
        var itemIndex = 1
        groups.forEach { group ->
            if (group.id == "bhopal_local") {
                sections += FastScrollSection(letter = "B", listIndex = itemIndex)
            } else if (group.id == "pinned_favorites") {
                sections += FastScrollSection(letter = "★", listIndex = itemIndex)
            }
            itemIndex += 1 // Section header
            if (group.id == "all_india" || group.id == "filtered") {
                group.stations.items.forEach { station ->
                    val firstChar = station.name.trim().firstOrNull { it.isLetterOrDigit() }
                    val letter = when {
                        firstChar == null -> "#"
                        firstChar.isDigit() -> "#"
                        else -> firstChar.uppercaseChar().toString()
                    }
                    if (seenLetters.add(letter)) {
                        sections += FastScrollSection(letter = letter, listIndex = itemIndex)
                    }
                    itemIndex += 1
                }
            } else {
                itemIndex += group.stations.items.size
            }
        }
        return sections
    }

    companion object {
        fun isValidStreamUrl(url: String): Boolean {
            val trimmed = url.trim()
            if (trimmed.contains(" ") || trimmed.contains("\n")) return false
            val withoutScheme = when {
                trimmed.startsWith("https://", ignoreCase = true) -> trimmed.substring(8)
                trimmed.startsWith("http://", ignoreCase = true) -> trimmed.substring(7)
                else -> return false
            }
            val host = withoutScheme.substringBefore('/').substringBefore('?').substringBefore(':')
            return host.isNotBlank() && host.contains('.')
        }
    }

    override fun onCleared() {
        sleepTimerJob?.cancel()
        volumeMonitor.stop()
        radioController.release()
        super.onCleared()
    }
}
