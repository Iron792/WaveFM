package com.ironic7.wavefm.data

import android.content.Context
import androidx.core.content.edit
import com.ironic7.wavefm.model.FmBandConfig
import com.ironic7.wavefm.model.RadioStation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * Hybrid Indian Radio Directory repository:
 * - Instant startup via curated Indian fallback stations + SharedPreferences JSON cache
 * - Dynamic background refresh from Radio Browser API (with mirror fallback)
 */
object StationRepository {

    private const val PREFS_NAME = "wavefm_indian_station_cache"
    private const val KEY_CACHED_STATIONS = "cached_indian_stations_json"
    private const val KEY_CUSTOM_STATIONS = "custom_stations_json"
    private const val KEY_CACHE_TIMESTAMP = "cached_indian_stations_ts"
    private const val CACHE_TTL_MS = 6L * 60L * 60L * 1000L // 6 hours

    private val customStationsList = mutableListOf<RadioStation>()

    const val FILTER_FAVORITES: String = "__FAVORITES__"

    val categories: List<String> = listOf(
        "Bollywood",
        "Indie",
        "Retro",
        "News",
        "Regional",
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
        ),
        RadioStation(
            id = "air_fm_rainbow",
            name = "AIR FM Rainbow",
            frequencyMhz = 94.3f,
            streamUrl = "https://airhlspush.pc.cdn.bitgravity.com/httppush/hlspbaudio004/hlspbaudio00464kbps.m3u8",
            genre = "Indie",
            location = "New Delhi, IN",
            bitrateLabel = "64 kbps HLS",
            language = "Hindi, English",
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
        ),
        RadioStation(
            id = "radio_mirchi_983",
            name = "Radio Mirchi 98.3",
            frequencyMhz = 98.3f,
            streamUrl = "https://eu8.fastcast4u.com/proxy/clyedupq?mp=/1",
            genre = "Bollywood",
            location = "Mumbai, IN",
            bitrateLabel = "128 kbps MP3",
            language = "Hindi",
        ),
        RadioStation(
            id = "air_fm_gold",
            name = "AIR FM Gold",
            frequencyMhz = 100.1f,
            streamUrl = "https://airhlspush.pc.cdn.bitgravity.com/httppush/hlspbaudio005/hlspbaudio00564kbps.m3u8",
            genre = "News",
            location = "New Delhi, IN",
            bitrateLabel = "64 kbps HLS",
            language = "Hindi, English",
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
        ),
    )

    val defaultFavoriteIds: Set<String> = setOf(
        "radio_mirchi_983",
        "vividh_bharati",
        "air_fm_gold",
        "red_fm_935",
    )

    private val _stationsFlow = MutableStateFlow(fallbackStations)
    val stationsFlow: StateFlow<List<RadioStation>> = _stationsFlow.asStateFlow()

    private val _isLoadingLive = MutableStateFlow(false)
    val isLoadingLive: StateFlow<Boolean> = _isLoadingLive.asStateFlow()

    val stations: List<RadioStation>
        get() = _stationsFlow.value

    /**
     * Loads any cached Indian stations immediately from SharedPreferences, then refreshes
     * from Radio Browser API if the cache is missing, stale, or [forceRefresh] is true.
     */
    suspend fun initializeAndRefresh(
        context: Context,
        forceRefresh: Boolean = false,
    ) = withContext(Dispatchers.IO) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val cachedJson = prefs.getString(KEY_CACHED_STATIONS, null)
        val customJson = prefs.getString(KEY_CUSTOM_STATIONS, null)
        val cachedTs = prefs.getLong(KEY_CACHE_TIMESTAMP, 0L)

        synchronized(customStationsList) {
            customStationsList.clear()
            if (!customJson.isNullOrBlank()) {
                customStationsList.addAll(IndianRadioApiClient.deserializeCachedStations(customJson))
            }
        }

        var hasValidCache = false
        if (!cachedJson.isNullOrBlank()) {
            val cachedList = IndianRadioApiClient.deserializeCachedStations(cachedJson)
            if (cachedList.isNotEmpty()) {
                _stationsFlow.value = mergeWithCustomStations(cachedList)
                hasValidCache = true
            }
        } else if (customStationsList.isNotEmpty()) {
            _stationsFlow.value = mergeWithCustomStations(fallbackStations)
        }

        val isStale = (System.currentTimeMillis() - cachedTs) > CACHE_TTL_MS
        if (!forceRefresh && hasValidCache && !isStale) {
            return@withContext
        }

        _isLoadingLive.value = true
        try {
            val liveStations = IndianRadioApiClient.fetchLiveIndianStations()
            if (liveStations.isNotEmpty()) {
                val merged = mergeWithFallbackAnchors(liveStations)
                _stationsFlow.value = mergeWithCustomStations(merged)
                prefs.edit {
                    putString(KEY_CACHED_STATIONS, IndianRadioApiClient.serializeStations(merged))
                    putLong(KEY_CACHE_TIMESTAMP, System.currentTimeMillis())
                }
            }
        } finally {
            _isLoadingLive.value = false
        }
    }

    suspend fun addCustomStation(
        context: Context,
        name: String,
        streamUrl: String,
    ): RadioStation = withContext(Dispatchers.IO) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val usedSteps = _stationsFlow.value.map { FmBandConfig.frequencyToStep(it.frequencyMhz) }.toSet()
        var chosenFreq = 107.9f
        for (step in FmBandConfig.TOTAL_STEPS downTo 0) {
            if (step !in usedSteps) {
                chosenFreq = FmBandConfig.stepToFrequency(step)
                break
            }
        }
        val station = RadioStation(
            id = "custom_${System.currentTimeMillis()}",
            name = name.trim(),
            frequencyMhz = chosenFreq,
            streamUrl = streamUrl.trim(),
            genre = "Indie",
            location = "Custom, IN",
            bitrateLabel = if (streamUrl.contains(".m3u8", ignoreCase = true)) "HLS Stream" else "Custom Stream",
            language = "Custom",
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
        _stationsFlow.value = mergeWithCustomStations(_stationsFlow.value)
        station
    }

    private fun mergeWithCustomStations(base: List<RadioStation>): List<RadioStation> {
        val customs = synchronized(customStationsList) { customStationsList.toList() }
        if (customs.isEmpty()) return base.sortedBy { it.frequencyMhz }
        val customUrls = customs.map { it.streamUrl.lowercase() }.toSet()
        val filteredBase = base.filter { it.streamUrl.lowercase() !in customUrls }
        return (filteredBase + customs).sortedBy { it.frequencyMhz }
    }

    /**
     * Combines freshly fetched live Indian stations with key curated Indian favorites
     * (avoiding duplicates) so default presets always remain available and dial-synced.
     */
    private fun mergeWithFallbackAnchors(liveStations: List<RadioStation>): List<RadioStation> {
        val liveNames = liveStations.map { it.name.lowercase() }.toSet()
        val liveUrls = liveStations.map { it.streamUrl.lowercase() }.toSet()
        val liveSteps = liveStations.map { FmBandConfig.frequencyToStep(it.frequencyMhz) }.toMutableSet()

        val anchorsToKeep = fallbackStations.filter { fallback ->
            fallback.id in defaultFavoriteIds &&
                fallback.name.lowercase() !in liveNames &&
                fallback.streamUrl.lowercase() !in liveUrls &&
                FmBandConfig.frequencyToStep(fallback.frequencyMhz) !in liveSteps
        }
        anchorsToKeep.forEach { liveSteps.add(FmBandConfig.frequencyToStep(it.frequencyMhz)) }

        return (anchorsToKeep + liveStations).sortedBy { it.frequencyMhz }
    }

    fun getDefaultStation(): RadioStation =
        stations.firstOrNull { it.id == "radio_mirchi_983" }
            ?: stations.firstOrNull { abs(it.frequencyMhz - 98.3f) < 0.2f }
            ?: stations.first()

    fun findById(id: String): RadioStation? = stations.firstOrNull { it.id == id }

    fun findClosestStation(frequencyMhz: Float): RadioStation {
        val list = stations
        val snapped = FmBandConfig.snapFrequency(frequencyMhz)
        return list.minBy { abs(it.frequencyMhz - snapped) }
    }

    fun findExactOrNearbyStation(frequencyMhz: Float, toleranceMhz: Float = 0.45f): RadioStation? {
        val closest = findClosestStation(frequencyMhz)
        return if (abs(closest.frequencyMhz - frequencyMhz) <= toleranceMhz) closest else null
    }

    fun nextStation(currentFrequencyMhz: Float): RadioStation {
        val list = stations
        val snapped = FmBandConfig.snapFrequency(currentFrequencyMhz)
        return list.firstOrNull { it.frequencyMhz > snapped + 0.05f } ?: list.first()
    }

    fun previousStation(currentFrequencyMhz: Float): RadioStation {
        val list = stations
        val snapped = FmBandConfig.snapFrequency(currentFrequencyMhz)
        return list.lastOrNull { it.frequencyMhz < snapped - 0.05f } ?: list.last()
    }
}
