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
import java.util.Locale
import kotlin.math.abs

/**
 * Hybrid Indian Radio Directory repository:
 * - Instant startup via curated Indian fallback stations + Bhopal regional catalog + SharedPreferences JSON cache
 * - Dynamic background refresh from Radio Browser API (with mirror fallback and live stream resolution)
 * - Strictly additive merge: never removes existing curated, live, favorite, or custom stations
 */
object StationRepository {

    private const val PREFS_NAME = "wavefm_indian_station_cache"
    private const val KEY_CACHED_STATIONS = "cached_indian_stations_json"
    private const val KEY_CUSTOM_STATIONS = "custom_stations_json"
    private const val KEY_CACHE_TIMESTAMP = "cached_indian_stations_ts"
    private const val CACHE_TTL_MS = 6L * 60L * 60L * 1000L // 6 hours

    private val customStationsList = mutableListOf<RadioStation>()

    const val FILTER_FAVORITES: String = "__FAVORITES__"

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
        ),
        RadioStation(
            id = "bhopal_mirchi_983",
            name = "Radio Mirchi 98.3 FM (Bhopal)",
            frequencyMhz = 98.3f,
            streamUrl = "https://eu8.fastcast4u.com/proxy/clyedupq?mp=/1",
            genre = "Bollywood",
            location = "Bhopal, IN",
            bitrateLabel = "128 kbps MP3",
            language = "Hindi",
            subtitleOverride = "Bollywood & Popular • Bhopal, IN",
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

    private val _isLoadingLive = MutableStateFlow(false)
    val isLoadingLive: StateFlow<Boolean> = _isLoadingLive.asStateFlow()

    val stations: List<RadioStation>
        get() = _stationsFlow.value

    /**
     * Loads any cached Indian stations immediately from SharedPreferences, ensures curated +
     * Bhopal stations are cleanly merged without overwriting existing entries, then refreshes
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

        val snapshotCustom = synchronized(customStationsList) {
            customStationsList.clear()
            if (!customJson.isNullOrBlank()) {
                customStationsList.addAll(IndianRadioApiClient.deserializeCachedStations(customJson))
            }
            customStationsList.toList()
        }

        var hasValidCache = false
        if (!cachedJson.isNullOrBlank()) {
            val cachedList = IndianRadioApiClient.deserializeCachedStations(cachedJson)
            if (cachedList.isNotEmpty()) {
                _stationsFlow.value = mergeDirectory(
                    existingOrLive = cachedList,
                    resolvedBhopal = bhopalStations,
                    customs = snapshotCustom,
                )
                hasValidCache = true
            }
        } else if (snapshotCustom.isNotEmpty()) {
            _stationsFlow.value = mergeDirectory(
                existingOrLive = emptyList(),
                resolvedBhopal = bhopalStations,
                customs = snapshotCustom,
            )
        }

        val isStale = (System.currentTimeMillis() - cachedTs) > CACHE_TTL_MS
        if (!forceRefresh && hasValidCache && !isStale) {
            return@withContext
        }

        _isLoadingLive.value = true
        try {
            val liveResult = IndianRadioApiClient.fetchLiveIndianDirectory()
            if (liveResult.stations.isNotEmpty() || liveResult.streamCandidates.isNotEmpty()) {
                val resolvedBhopal = IndianRadioApiClient.resolveBhopalStreams(
                    bhopalStations = bhopalStations,
                    candidates = liveResult.streamCandidates,
                )
                val mergedNonCustom = mergeDirectory(
                    existingOrLive = liveResult.stations,
                    resolvedBhopal = resolvedBhopal,
                    customs = emptyList(),
                )
                val currentCustoms = synchronized(customStationsList) { customStationsList.toList() }
                _stationsFlow.value = mergeDirectory(
                    existingOrLive = mergedNonCustom,
                    resolvedBhopal = resolvedBhopal,
                    customs = currentCustoms,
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
        _stationsFlow.value = mergeDirectory(
            existingOrLive = _stationsFlow.value.filter { !it.id.startsWith("custom_") },
            resolvedBhopal = bhopalStations,
            customs = snapshotCustom,
        )
        station
    }

    /**
     * Additive, non-destructive merge across existing curated stations, Bhopal stations,
     * dynamically fetched Radio Browser stations, and user-added custom streams.
     * Deduplicates strictly by exact station ID or exact normalized station name.
     */
    internal fun mergeDirectory(
        existingOrLive: List<RadioStation>,
        resolvedBhopal: List<RadioStation> = bhopalStations,
        customs: List<RadioStation> = emptyList(),
    ): List<RadioStation> {
        val merged = ArrayList<RadioStation>(
            fallbackStations.size + resolvedBhopal.size + existingOrLive.size + customs.size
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

        // 1. Preserve all existing curated Indian stations untouched
        fallbackStations.forEach(::appendIfUnique)

        // 2. Append all 7 Bhopal stations (using any dynamically resolved live streams if present)
        val cachedBhopalById = existingOrLive
            .filter { it.id.startsWith("bhopal_") }
            .associateBy { it.id }
        resolvedBhopal.forEach { bhopal ->
            val preferred = if (resolvedBhopal === bhopalStations) {
                cachedBhopalById[bhopal.id]?.let { cached ->
                    bhopal.copy(streamUrl = cached.streamUrl, bitrateLabel = cached.bitrateLabel)
                } ?: bhopal
            } else {
                bhopal
            }
            appendIfUnique(preferred)
        }

        // 3. Append all live / cached Radio Browser stations (skipping exact ID/name duplicates only)
        existingOrLive.forEach(::appendIfUnique)

        // 4. Preserve all user-added custom streams
        customs.forEach(::appendIfUnique)

        return merged.sortedWith(stationOrderComparator)
    }

    fun getDefaultStation(): RadioStation =
        stations.firstOrNull { it.id == "radio_mirchi_983" }
            ?: stations.firstOrNull { !it.isAmStation && abs(it.frequencyMhz - 98.3f) < 0.2f }
            ?: stations.first()

    fun findById(id: String): RadioStation? = stations.firstOrNull { it.id == id }

    fun findClosestStation(frequencyMhz: Float): RadioStation {
        val fmList = stations.filter { !it.isAmStation }.ifEmpty { stations }
        val snapped = FmBandConfig.snapFrequency(frequencyMhz)
        return fmList.minBy { abs(it.frequencyMhz - snapped) }
    }

    fun findExactOrNearbyStation(frequencyMhz: Float, toleranceMhz: Float = 0.45f): RadioStation? {
        val fmList = stations.filter { !it.isAmStation }
        if (fmList.isEmpty()) return null
        val snapped = FmBandConfig.snapFrequency(frequencyMhz)
        val closest = fmList.minBy { abs(it.frequencyMhz - snapped) }
        return if (abs(closest.frequencyMhz - snapped) <= toleranceMhz) closest else null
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

    fun nextStation(currentStationId: String?, currentFrequencyMhz: Float): RadioStation {
        val list = stations
        if (list.isEmpty()) return fallbackStations.first()
        if (currentStationId != null) {
            val idx = list.indexOfFirst { it.id == currentStationId }
            if (idx >= 0) return list[(idx + 1) % list.size]
        }
        val snapped = FmBandConfig.snapFrequency(currentFrequencyMhz)
        return list.firstOrNull { !it.isAmStation && it.frequencyMhz > snapped + 0.05f } ?: list.first()
    }

    fun previousStation(currentStationId: String?, currentFrequencyMhz: Float): RadioStation {
        val list = stations
        if (list.isEmpty()) return fallbackStations.first()
        if (currentStationId != null) {
            val idx = list.indexOfFirst { it.id == currentStationId }
            if (idx >= 0) return list[(idx - 1 + list.size) % list.size]
        }
        val snapped = FmBandConfig.snapFrequency(currentFrequencyMhz)
        return list.lastOrNull { !it.isAmStation && it.frequencyMhz < snapped - 0.05f } ?: list.last()
    }

    fun nextStation(currentFrequencyMhz: Float): RadioStation =
        nextStation(currentStationId = null, currentFrequencyMhz = currentFrequencyMhz)

    fun previousStation(currentFrequencyMhz: Float): RadioStation =
        previousStation(currentStationId = null, currentFrequencyMhz = currentFrequencyMhz)
}
