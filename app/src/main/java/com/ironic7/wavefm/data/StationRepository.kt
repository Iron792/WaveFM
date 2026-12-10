package com.ironic7.wavefm.data

import android.content.Context
import androidx.core.content.edit
import com.ironic7.wavefm.model.FmBandConfig
import com.ironic7.wavefm.model.RadioBand
import com.ironic7.wavefm.model.RadioStation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.util.Collections
import java.util.Locale
import kotlin.math.abs

/**
 * Hybrid Indian Radio Directory repository:
 * - Instant startup via curated Indian fallback stations + Bhopal regional catalog +
 *   All-India 36-State/UT regional fallbacks + SharedPreferences JSON cache
 * - Dynamic background refresh from Radio Browser API (with mirror fallback, live Bhopal
 *   stream resolution, and on-demand per-state fetching)
 * - Strictly additive merge: never removes existing curated, Bhopal, live, favorite, or custom stations
 */
object StationRepository {

    private const val PREFS_NAME = "wavefm_indian_station_cache"
    private const val KEY_CACHED_STATIONS = "cached_indian_stations_json"
    private const val KEY_CUSTOM_STATIONS = "custom_stations_json"
    private const val KEY_CACHE_TIMESTAMP = "cached_indian_stations_ts"
    private const val KEY_SELECTED_STATE = "selected_region_state"
    private const val CACHE_TTL_MS = 6L * 60L * 60L * 1000L // 6 hours
    private const val MIN_STATIONS_BEFORE_STATE_FETCH = 5

    private val customStationsList = mutableListOf<RadioStation>()
    private val fetchedStatesThisSession: MutableSet<String> =
        Collections.synchronizedSet(HashSet())

    const val FILTER_FAVORITES: String = "__FAVORITES__"
    const val GENRE_REGIONAL: String = "Regional"

    val stationOrderComparator: Comparator<RadioStation> = compareBy<RadioStation>(
        { it.band.ordinal },
        { if (it.isAmStation) it.frequencyKhz ?: Int.MAX_VALUE else 0 },
        { it.frequencyMhz },
        { it.name.lowercase(Locale.US) },
    )

    val categories: List<String> = listOf(
        "Bollywood",
        "Indie",
        "Retro",
        "News",
        GENRE_REGIONAL,
        "Devotional",
        "Chill",
    )

    val fallbackStations: List<RadioStation> = listOf(
        RadioStation(
            id = "radio_city_911",
            name = "Radio City 91.1 FM",
            frequencyMhz = 91.1f,
            streamUrl = "https://prclive1.listenon.in/Hindi",
            genre = "Bollywood",
            location = "Mumbai, IN",
            bitrateLabel = "128 kbps MP3",
            language = "Hindi",
            state = "Maharashtra",
        ),
        RadioStation(
            id = "big_fm_927",
            name = "Big FM 92.7",
            frequencyMhz = 92.7f,
            streamUrl = "https://stream.zeno.fm/dbstwo3dvhhtv",
            genre = "Bollywood",
            location = "Mumbai, IN",
            bitrateLabel = "128 kbps MP3",
            language = "Hindi",
            state = "Maharashtra",
        ),
        RadioStation(
            id = "red_fm_935",
            name = "Red FM 93.5",
            frequencyMhz = 93.5f,
            streamUrl = "https://stream.zeno.fm/9phrkb1e3v8uv",
            genre = "Bollywood",
            location = "New Delhi, IN",
            bitrateLabel = "128 kbps MP3",
            language = "Hindi",
            state = "Delhi",
        ),
        RadioStation(
            id = "air_fm_rainbow",
            name = "AIR FM Rainbow",
            frequencyMhz = 94.3f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio004/playlist.m3u8",
            genre = "Indie",
            location = "New Delhi, IN",
            bitrateLabel = "64 kbps HLS",
            language = "Hindi, English",
            state = "Delhi",
        ),
        RadioStation(
            id = "bollywood_retro_950",
            name = "Bollywood Retro Hits",
            frequencyMhz = 95.0f,
            streamUrl = "https://stream.zeno.fm/60ef4p33vxquv",
            genre = "Retro",
            location = "Mumbai, IN",
            bitrateLabel = "128 kbps MP3",
            language = "Hindi",
            state = "Maharashtra",
        ),
        RadioStation(
            id = "radio_mirchi_983",
            name = "Radio Mirchi 98.3",
            frequencyMhz = 98.3f,
            streamUrl = "https://eu8.fastcast4u.com/proxy/clyedupq/stream",
            genre = "Bollywood",
            location = "Mumbai, IN",
            bitrateLabel = "128 kbps MP3",
            language = "Hindi",
            state = "Maharashtra",
        ),
        RadioStation(
            id = "air_fm_gold",
            name = "AIR FM Gold",
            frequencyMhz = 100.1f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio005/playlist.m3u8",
            genre = "News",
            location = "New Delhi, IN",
            bitrateLabel = "64 kbps HLS",
            language = "Hindi, English",
            state = "Delhi",
        ),
        RadioStation(
            id = "vividh_bharati",
            name = "Vividh Bharati AIR",
            frequencyMhz = 101.6f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio001/playlist.m3u8",
            genre = "Retro",
            location = "Mumbai, IN",
            bitrateLabel = "HLS Stream",
            language = "Hindi",
            state = "Maharashtra",
        ),
        RadioStation(
            id = "air_bhopal",
            name = "Akashvani Bhopal",
            frequencyMhz = 102.6f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio211/playlist.m3u8",
            genre = "News",
            location = "Bhopal, IN",
            bitrateLabel = "HLS Stream",
            language = "Hindi",
            state = "Madhya Pradesh",
        ),
        RadioStation(
            id = "ishq_chill_1040",
            name = "Hindi Indie & Chill",
            frequencyMhz = 104.0f,
            streamUrl = "https://stream.zeno.fm/0r0xa792kwzuv",
            genre = "Chill",
            location = "Bengaluru, IN",
            bitrateLabel = "128 kbps MP3",
            language = "Hindi, English",
            state = "Karnataka",
        ),
        RadioStation(
            id = "bhakti_sagar_1056",
            name = "Bhakti Sagar FM",
            frequencyMhz = 105.6f,
            streamUrl = "https://stream.zeno.fm/2939c73m4k8uv",
            genre = "Devotional",
            location = "Varanasi, IN",
            bitrateLabel = "128 kbps MP3",
            language = "Hindi",
            state = "Uttar Pradesh",
        ),
        RadioStation(
            id = "punjabi_beats_1072",
            name = "Punjabi Beats FM",
            frequencyMhz = 107.2f,
            streamUrl = "https://stream.zeno.fm/1k0y9f0cm0quv",
            genre = "Regional",
            location = "Chandigarh, IN",
            bitrateLabel = "128 kbps MP3",
            language = "Punjabi",
            state = "Chandigarh",
        ),
    )

    /**
     * Dedicated Bhopal, India broadcast stations (6 FM + 1 AM 1593 kHz) appended and merged
     * cleanly alongside all existing curated, live Radio Browser, and custom stations.
     */
    val bhopalStations: List<RadioStation> = listOf(
        RadioStation(
            id = "bhopal_big_927",
            name = "BIG 92.7 FM (Bhopal)",
            frequencyMhz = 92.7f,
            streamUrl = "https://stream.zeno.fm/dbstwo3dvhhtv",
            genre = "Bollywood",
            location = "Bhopal, IN",
            bitrateLabel = "128 kbps MP3",
            language = "Hindi",
            subtitleOverride = "Bollywood & Pop • Bhopal, IN",
            state = "Madhya Pradesh",
        ),
        RadioStation(
            id = "bhopal_red_935",
            name = "93.5 Red FM (Bhopal)",
            frequencyMhz = 93.5f,
            streamUrl = "https://stream.zeno.fm/9phrkb1e3v8uv",
            genre = "Bollywood",
            location = "Bhopal, IN",
            bitrateLabel = "128 kbps MP3",
            language = "Hindi",
            subtitleOverride = "Bollywood, Rock & Talk • Bhopal, IN",
            state = "Madhya Pradesh",
        ),
        RadioStation(
            id = "bhopal_my_fm_943",
            name = "94.3 MY FM (Bhopal)",
            frequencyMhz = 94.3f,
            streamUrl = "https://prclive1.listenon.in/Hindi",
            genre = "Bollywood",
            location = "Bhopal, IN",
            bitrateLabel = "128 kbps MP3",
            language = "Hindi",
            subtitleOverride = "Hindi Music, Pop & News • Bhopal, IN",
            state = "Madhya Pradesh",
        ),
        RadioStation(
            id = "bhopal_mirchi_983",
            name = "Radio Mirchi 98.3 FM (Bhopal)",
            frequencyMhz = 98.3f,
            streamUrl = "https://eu8.fastcast4u.com/proxy/clyedupq/stream",
            genre = "Bollywood",
            location = "Bhopal, IN",
            bitrateLabel = "128 kbps MP3",
            language = "Hindi",
            subtitleOverride = "Bollywood & Popular • Bhopal, IN",
            state = "Madhya Pradesh",
        ),
        RadioStation(
            id = "bhopal_vividh_bharati_1035",
            name = "Vividh Bharati (Akashvani)",
            frequencyMhz = 103.5f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio001/playlist.m3u8",
            genre = "Retro",
            location = "Bhopal, IN",
            bitrateLabel = "64 kbps HLS",
            language = "Hindi",
            subtitleOverride = "Classic Songs & Old Hits • Bhopal, IN",
            state = "Madhya Pradesh",
        ),
        RadioStation(
            id = "bhopal_gyan_vani_1042",
            name = "Gyan Vani 104.2 FM",
            frequencyMhz = 104.2f,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio211/playlist.m3u8",
            genre = "Regional",
            location = "Bhopal, IN",
            bitrateLabel = "HLS Stream",
            language = "Hindi, English",
            subtitleOverride = "Educational & Community • Bhopal, IN",
            state = "Madhya Pradesh",
        ),
        RadioStation(
            id = "bhopal_akashvani_1593",
            name = "Akashvani Bhopal (All India Radio)",
            frequencyMhz = FmBandConfig.MAX_FREQ_MHZ,
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio211/playlist.m3u8",
            genre = "News",
            location = "Bhopal, IN",
            bitrateLabel = "HLS Stream",
            language = "Hindi",
            subtitleOverride = "News, Talk & Indian Music • Bhopal, IN",
            band = RadioBand.AM,
            frequencyKhz = 1593,
            state = "Madhya Pradesh",
        ),
    )

    val defaultFavoriteIds: Set<String> = setOf(
        "radio_mirchi_983",
        "vividh_bharati",
        "air_fm_gold",
        "red_fm_935",
    )

    private val _stationsFlow = MutableStateFlow(
        mergeDirectory(
            existingOrLive = emptyList(),
            resolvedBhopal = bhopalStations,
            customs = emptyList(),
        )
    )
    val stationsFlow: StateFlow<List<RadioStation>> = _stationsFlow.asStateFlow()

    private val _selectedRegion = MutableStateFlow(IndianStates.ALL_STATES)
    val selectedRegion: StateFlow<String> = _selectedRegion.asStateFlow()

    private val _activeQueue = MutableStateFlow<List<RadioStation>>(_stationsFlow.value)
    val activeQueue: StateFlow<List<RadioStation>> = _activeQueue.asStateFlow()

    private var activeCategoryFilter: String? = null
    private var activeFavoriteIds: Set<String> = defaultFavoriteIds

    private val _isLoadingLive = MutableStateFlow(false)
    val isLoadingLive: StateFlow<Boolean> = _isLoadingLive.asStateFlow()

    private val _loadingRegionName = MutableStateFlow<String?>(null)
    val loadingRegionName: StateFlow<String?> = _loadingRegionName.asStateFlow()

    private val _isInitialCacheLoaded = MutableStateFlow(false)
    val isInitialCacheLoaded: StateFlow<Boolean> = _isInitialCacheLoaded.asStateFlow()

    val stations: List<RadioStation>
        get() = _stationsFlow.value

    /**
     * Strict normalized region matcher:
     * - When [region] is "All States", matches every station.
     * - When [region] is a specific Indian State/UT, matches ONLY stations whose canonical
     *   state or mapped city (e.g., Bhopal/Indore/Ujjain -> Madhya Pradesh) belongs to [region].
     * - Never matches unrelated states or "National" fallback stations when a specific region is set.
     */
    fun matchesRegion(station: RadioStation, region: String): Boolean {
        if (region == IndianStates.ALL_STATES) return true
        val canonicalState = resolveCanonicalState(station)
        return canonicalState.equals(region, ignoreCase = true)
    }

    fun resolveCanonicalState(station: RadioStation): String {
        val raw = station.state.trim()
        if (raw.isNotEmpty() && !raw.equals(IndianStates.NATIONAL, ignoreCase = true)) {
            if (IndianStates.isValidRegion(raw) && raw != IndianStates.ALL_STATES) {
                return raw
            }
        }
        return IndianStates.normalizeIndianState(
            rawState = raw,
            name = station.name,
            tags = station.genre,
            language = station.language,
            location = station.location,
        )
    }

    fun stationsForRegion(
        region: String,
        allStations: List<RadioStation> = _stationsFlow.value,
    ): List<RadioStation> {
        if (region == IndianStates.ALL_STATES) return allStations
        return allStations.filter { matchesRegion(it, region) }
    }

    /**
     * Updates the single-source selected region and immediately rebuilds [activeQueue]
     * strictly locked to that region.
     */
    fun setSelectedRegion(region: String): List<RadioStation> {
        val valid = if (IndianStates.isValidRegion(region)) region else IndianStates.ALL_STATES
        _selectedRegion.value = valid
        return rebuildActiveQueue()
    }

    /**
     * Syncs active category / favorite context for queue derivation when in "All States" mode,
     * while strictly enforcing the regional boundary whenever a specific state is selected.
     */
    fun updateQueueContext(
        region: String,
        selectedGenre: String?,
        favoriteIds: Set<String>,
    ): List<RadioStation> {
        val valid = if (IndianStates.isValidRegion(region)) region else IndianStates.ALL_STATES
        _selectedRegion.value = valid
        activeCategoryFilter = selectedGenre
        activeFavoriteIds = favoriteIds
        return rebuildActiveQueue()
    }

    private fun publishStations(updatedStations: List<RadioStation>) {
        _stationsFlow.value = updatedStations
        rebuildActiveQueue(updatedStations)
    }

    private fun rebuildActiveQueue(
        allStations: List<RadioStation> = _stationsFlow.value,
    ): List<RadioStation> {
        val region = _selectedRegion.value
        val computed = if (region != IndianStates.ALL_STATES) {
            // Hard rule: when a specific region is set, activeQueue contains ONLY stations in that region
            stationsForRegion(region, allStations)
        } else {
            when (val genre = activeCategoryFilter) {
                null -> allStations
                FILTER_FAVORITES -> allStations.filter { it.id in activeFavoriteIds }.ifEmpty { allStations }
                else -> allStations.filter { it.genre.equals(genre, ignoreCase = true) }.ifEmpty { allStations }
            }
        }
        _activeQueue.value = computed
        return computed
    }

    /**
     * Loads any cached Indian stations immediately from SharedPreferences, ensures curated +
     * Bhopal + All-India regional stations are cleanly merged without overwriting existing entries,
     * then refreshes from Radio Browser API if the cache is missing, stale, or [forceRefresh] is true.
     */
    suspend fun initializeAndRefresh(
        context: Context,
        forceRefresh: Boolean = false,
    ) = withContext(Dispatchers.IO) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val cachedJson = prefs.getString(KEY_CACHED_STATIONS, null)
        val customJson = prefs.getString(KEY_CUSTOM_STATIONS, null)
        val cachedTs = prefs.getLong(KEY_CACHE_TIMESTAMP, 0L)

        val snapshotCustom = synchronized(customStationsList) {
            customStationsList.clear()
            if (!customJson.isNullOrBlank()) {
                customStationsList.addAll(IndianRadioApiClient.deserializeCachedStations(customJson))
            }
            customStationsList.toList()
        }

        var hasValidCache = false
        try {
            if (!cachedJson.isNullOrBlank()) {
                val cachedList = IndianRadioApiClient.deserializeCachedStations(cachedJson)
                if (cachedList.isNotEmpty()) {
                    publishStations(
                        mergeDirectory(
                            existingOrLive = cachedList,
                            resolvedBhopal = bhopalStations,
                            customs = snapshotCustom,
                        )
                    )
                    hasValidCache = true
                }
            } else if (snapshotCustom.isNotEmpty()) {
                publishStations(
                    mergeDirectory(
                        existingOrLive = emptyList(),
                        resolvedBhopal = bhopalStations,
                        customs = snapshotCustom,
                    )
                )
            }
        } finally {
            _isInitialCacheLoaded.value = true
        }

        val isStale = (System.currentTimeMillis() - cachedTs) > CACHE_TTL_MS
        if (!forceRefresh && hasValidCache && !isStale) {
            return@withContext
        }

        _isLoadingLive.value = true
        try {
            val liveResult = IndianRadioApiClient.fetchLiveIndianDirectory()
            if (liveResult.stations.isNotEmpty() || liveResult.streamCandidates.isNotEmpty()) {
                val resolvedFallbacks = IndianRadioApiClient.resolveFallbackStreams(
                    fallbackStations = fallbackStations,
                    candidates = liveResult.streamCandidates,
                )
                val resolvedBhopal = IndianRadioApiClient.resolveBhopalStreams(
                    bhopalStations = bhopalStations,
                    candidates = liveResult.streamCandidates,
                )
                val existingNonCustom = _stationsFlow.value.filter { !it.id.startsWith("custom_") }
                val mergedNonCustom = mergeDirectory(
                    existingOrLive = liveResult.stations + existingNonCustom,
                    resolvedBhopal = resolvedBhopal,
                    customs = emptyList(),
                    resolvedFallbacks = resolvedFallbacks,
                )
                val currentCustoms = synchronized(customStationsList) { customStationsList.toList() }
                publishStations(
                    mergeDirectory(
                        existingOrLive = mergedNonCustom,
                        resolvedBhopal = resolvedBhopal,
                        customs = currentCustoms,
                        resolvedFallbacks = resolvedFallbacks,
                    )
                )
                prefs.edit {
                    putString(KEY_CACHED_STATIONS, IndianRadioApiClient.serializeStations(mergedNonCustom))
                    putLong(KEY_CACHE_TIMESTAMP, System.currentTimeMillis())
                }
            }
        } finally {
            _isLoadingLive.value = false
        }
    }

    /**
     * On-demand lightweight fetch when a user selects a specific Indian State/UT that currently
     * has few cached stations. Results are merged additively and cached locally in SharedPreferences.
     */
    suspend fun fetchAndCacheStateStations(
        context: Context,
        stateName: String,
    ) = withContext(Dispatchers.IO) {
        if (stateName == IndianStates.ALL_STATES || !IndianStates.isValidRegion(stateName)) {
            return@withContext
        }
        val currentStateCount = _stationsFlow.value.count { matchesRegion(it, stateName) }
        if (currentStateCount >= MIN_STATIONS_BEFORE_STATE_FETCH && stateName in fetchedStatesThisSession) {
            return@withContext
        }
        if (!fetchedStatesThisSession.add(stateName) && currentStateCount >= MIN_STATIONS_BEFORE_STATE_FETCH) {
            return@withContext
        }

        _loadingRegionName.value = stateName
        _isLoadingLive.value = true
        try {
            val stateStations = IndianRadioApiClient.fetchStationsForState(stateName)
            if (stateStations.isNotEmpty()) {
                val existingNonCustom = _stationsFlow.value.filter { !it.id.startsWith("custom_") }
                val mergedNonCustom = mergeDirectory(
                    existingOrLive = existingNonCustom + stateStations,
                    resolvedBhopal = bhopalStations,
                    customs = emptyList(),
                )
                val currentCustoms = synchronized(customStationsList) { customStationsList.toList() }
                publishStations(
                    mergeDirectory(
                        existingOrLive = mergedNonCustom,
                        resolvedBhopal = bhopalStations,
                        customs = currentCustoms,
                    )
                )
                val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                prefs.edit {
                    putString(KEY_CACHED_STATIONS, IndianRadioApiClient.serializeStations(mergedNonCustom))
                }
            }
        } finally {
            _loadingRegionName.value = null
            _isLoadingLive.value = false
        }
    }

    suspend fun addCustomStation(
        context: Context,
        name: String,
        streamUrl: String,
    ): RadioStation = withContext(Dispatchers.IO) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val usedSteps = _stationsFlow.value
            .filter { !it.isAmStation }
            .map { FmBandConfig.frequencyToStep(it.frequencyMhz) }
            .toSet()
        var chosenFreq = 107.9f
        for (step in FmBandConfig.TOTAL_STEPS downTo 0) {
            if (step !in usedSteps) {
                chosenFreq = FmBandConfig.stepToFrequency(step)
                break
            }
        }
        val activeRegion = _selectedRegion.value
        val stationState = if (activeRegion != IndianStates.ALL_STATES) {
            activeRegion
        } else {
            IndianStates.NATIONAL
        }
        val station = RadioStation(
            id = "custom_${System.currentTimeMillis()}",
            name = name.trim(),
            frequencyMhz = chosenFreq,
            streamUrl = streamUrl.trim(),
            genre = "Indie",
            location = if (stationState == IndianStates.NATIONAL) "Custom, IN" else "$stationState, IN",
            bitrateLabel = if (streamUrl.contains(".m3u8", ignoreCase = true)) "HLS Stream" else "Custom Stream",
            language = "Custom",
            state = stationState,
        )
        val snapshotCustom: List<RadioStation>
        synchronized(customStationsList) {
            customStationsList.removeAll { it.streamUrl.equals(station.streamUrl, ignoreCase = true) }
            customStationsList.add(station)
            snapshotCustom = customStationsList.toList()
        }
        prefs.edit {
            putString(KEY_CUSTOM_STATIONS, IndianRadioApiClient.serializeStations(snapshotCustom))
        }
        publishStations(
            mergeDirectory(
                existingOrLive = _stationsFlow.value.filter { !it.id.startsWith("custom_") },
                resolvedBhopal = bhopalStations,
                customs = snapshotCustom,
            )
        )
        station
    }

    /**
     * Additive, non-destructive merge across existing curated stations, Bhopal stations,
     * All-India regional fallbacks, dynamically fetched Radio Browser stations, and
     * user-added custom streams. Deduplicates strictly by exact ID or exact normalized name.
     */
    private fun isDeprecatedFallbackUrl(url: String): Boolean =
        url.contains("eu8.fastcast4u.com/proxy/clyedupq?mp=/1", ignoreCase = true) ||
            url.contains("airhlspush.pc.cdn.bitgravity.com", ignoreCase = true)

    internal fun mergeDirectory(
        existingOrLive: List<RadioStation>,
        resolvedBhopal: List<RadioStation> = bhopalStations,
        customs: List<RadioStation> = emptyList(),
        resolvedFallbacks: List<RadioStation> = fallbackStations,
    ): List<RadioStation> {
        val regionalFallbacks = IndianStates.curatedRegionalFallbacks
        val merged = ArrayList<RadioStation>(
            resolvedFallbacks.size + resolvedBhopal.size + regionalFallbacks.size +
                existingOrLive.size + customs.size
        )
        val seenIds = HashSet<String>()
        val seenNames = HashSet<String>()

        fun appendIfUnique(station: RadioStation) {
            val normalizedId = station.id.trim().lowercase(Locale.US)
            val normalizedName = station.name.trim().lowercase(Locale.US)
            if (normalizedId in seenIds || normalizedName in seenNames) return
            seenIds.add(normalizedId)
            seenNames.add(normalizedName)
            merged.add(station)
        }

        // 1. Preserve all curated Indian stations, upgrading URLs from live Radio Browser matches
        val cachedById = existingOrLive.associateBy { it.id }
        resolvedFallbacks.forEach { fallback ->
            val preferred = if (resolvedFallbacks === fallbackStations) {
                cachedById[fallback.id]?.takeIf { !isDeprecatedFallbackUrl(it.streamUrl) }?.let { cached ->
                    fallback.copy(streamUrl = cached.streamUrl, bitrateLabel = cached.bitrateLabel)
                } ?: fallback
            } else {
                fallback
            }
            appendIfUnique(preferred)
        }

        // 2. Append all 7 Bhopal stations (preserving any dynamically resolved live streams)
        val cachedBhopalById = existingOrLive
            .filter { it.id.startsWith("bhopal_") }
            .associateBy { it.id }
        resolvedBhopal.forEach { bhopal ->
            val preferred = if (resolvedBhopal === bhopalStations) {
                cachedBhopalById[bhopal.id]?.takeIf { !isDeprecatedFallbackUrl(it.streamUrl) }?.let { cached ->
                    bhopal.copy(streamUrl = cached.streamUrl, bitrateLabel = cached.bitrateLabel)
                } ?: bhopal
            } else {
                bhopal
            }
            appendIfUnique(preferred)
        }

        // 3. Append All-India regional fallback stations covering all 28 States & 8 UTs
        regionalFallbacks.forEach(::appendIfUnique)

        // 4. Append all live / cached Radio Browser stations (skipping exact ID/name duplicates only)
        existingOrLive.forEach { station ->
            if (!isDeprecatedFallbackUrl(station.streamUrl)) {
                appendIfUnique(station)
            }
        }

        // 5. Preserve all user-added custom streams
        customs.forEach(::appendIfUnique)

        return merged.sortedWith(stationOrderComparator)
    }

    fun getDefaultStation(): RadioStation {
        val queue = _activeQueue.value
        if (_selectedRegion.value != IndianStates.ALL_STATES && queue.isNotEmpty()) {
            return queue.first()
        }
        return queue.firstOrNull { it.id == "radio_mirchi_983" }
            ?: queue.firstOrNull { !it.isAmStation && abs(it.frequencyMhz - 98.3f) < 0.2f }
            ?: queue.firstOrNull()
            ?: stations.first()
    }

    fun findById(id: String): RadioStation? = stations.firstOrNull { it.id == id }

    fun findClosestInQueue(
        frequencyMhz: Float,
        queue: List<RadioStation> = _activeQueue.value,
    ): RadioStation? {
        if (queue.isEmpty()) return null
        val fmList = queue.filter { !it.isAmStation }.ifEmpty { queue }
        val snapped = FmBandConfig.snapFrequency(frequencyMhz)
        return fmList.minBy { abs(it.frequencyMhz - snapped) }
    }

    fun findExactOrNearbyInQueue(
        frequencyMhz: Float,
        toleranceMhz: Float = 0.45f,
        queue: List<RadioStation> = _activeQueue.value,
    ): RadioStation? {
        val fmList = queue.filter { !it.isAmStation }
        if (fmList.isEmpty()) return null
        val snapped = FmBandConfig.snapFrequency(frequencyMhz)
        val closest = fmList.minBy { abs(it.frequencyMhz - snapped) }
        return if (abs(closest.frequencyMhz - snapped) <= toleranceMhz) closest else null
    }

    fun findClosestStation(frequencyMhz: Float): RadioStation {
        return findClosestInQueue(frequencyMhz, _activeQueue.value)
            ?: stations.first()
    }

    fun findExactOrNearbyStation(frequencyMhz: Float, toleranceMhz: Float = 0.45f): RadioStation? {
        return findExactOrNearbyInQueue(frequencyMhz, toleranceMhz, _activeQueue.value)
    }

    /**
     * Resolves an FM station for the Offline hardware dial at [frequencyMhz].
     * Prioritizes Bhopal FM stations (92.7, 93.5, 94.3, 98.3, 103.5, 104.2 MHz)
     * when multiple stations share the same frequency so tuning cleanly highlights them.
     */
    fun findOfflineFmStation(
        frequencyMhz: Float,
        toleranceMhz: Float = 0.06f,
    ): RadioStation? {
        val snapped = FmBandConfig.snapFrequency(frequencyMhz)
        val fmMatches = stations.filter { station ->
            !station.isAmStation && abs(station.frequencyMhz - snapped) <= toleranceMhz
        }
        if (fmMatches.isEmpty()) return null
        return fmMatches.minWith(
            compareBy<RadioStation>(
                { abs(it.frequencyMhz - snapped) },
                { if (it.id.startsWith("bhopal_")) 0 else 1 },
            )
        )
    }

    /**
     * Strictly circular Next navigation locked to [queue] (defaults to [activeQueue]).
     */
    fun nextInQueue(
        currentStationId: String?,
        queue: List<RadioStation> = _activeQueue.value,
    ): RadioStation? {
        if (queue.isEmpty()) return null
        val currentIndex = if (currentStationId != null) {
            queue.indexOfFirst { it.id == currentStationId }
        } else {
            -1
        }
        val nextIndex = if (currentIndex >= 0) (currentIndex + 1) % queue.size else 0
        return queue[nextIndex]
    }

    /**
     * Strictly circular Previous navigation locked to [queue] (defaults to [activeQueue]).
     */
    fun previousInQueue(
        currentStationId: String?,
        queue: List<RadioStation> = _activeQueue.value,
    ): RadioStation? {
        if (queue.isEmpty()) return null
        val currentIndex = if (currentStationId != null) {
            queue.indexOfFirst { it.id == currentStationId }
        } else {
            -1
        }
        val prevIndex = if (currentIndex >= 0) {
            (currentIndex - 1 + queue.size) % queue.size
        } else {
            queue.lastIndex
        }
        return queue[prevIndex]
    }

    fun nextStation(currentStationId: String?, currentFrequencyMhz: Float): RadioStation {
        val queue = _activeQueue.value
        nextInQueue(currentStationId, queue)?.let { return it }
        return fallbackStations.first()
    }

    fun previousStation(currentStationId: String?, currentFrequencyMhz: Float): RadioStation {
        val queue = _activeQueue.value
        previousInQueue(currentStationId, queue)?.let { return it }
        return fallbackStations.first()
    }

    fun nextStation(currentFrequencyMhz: Float): RadioStation =
        nextStation(currentStationId = null, currentFrequencyMhz = currentFrequencyMhz)

    fun previousStation(currentFrequencyMhz: Float): RadioStation =
        previousStation(currentStationId = null, currentFrequencyMhz = currentFrequencyMhz)
}
