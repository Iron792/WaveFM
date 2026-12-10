package com.ironic7.wavefm.data

import android.util.Log
import com.ironic7.wavefm.model.FmBandConfig
import com.ironic7.wavefm.model.RadioBand
import com.ironic7.wavefm.model.RadioStation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Zero-bloat Radio Browser API client using standard HttpURLConnection + org.json.JSONArray.
 * Fetches live Indian radio stations from the primary mirror with automatic fallback mirror
 * and resolves verified active streams for curated regional stations (e.g. Bhopal).
 */
object IndianRadioApiClient {

    private const val TAG = "IndianRadioApiClient"
    private const val USER_AGENT = "WaveFM/1.0"
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 10_000

    private val MIRROR_HOSTS = listOf(
        "https://de1.api.radio-browser.info",
        "https://at1.api.radio-browser.info",
    )

    private val ENDPOINTS = MIRROR_HOSTS.map { host ->
        "$host/json/stations/bycountrycodeexact/IN?hidebroken=true&order=clickcount&reverse=true&limit=200"
    }

    private val BHOPAL_SEARCH_ENDPOINTS = MIRROR_HOSTS.map { host ->
        "$host/json/stations/search?countrycode=IN&name=bhopal&hidebroken=true&order=clickcount&reverse=true&limit=20"
    }

    private val FREQ_REGEX = Regex("""\b(8[7-9]|9\d|10[0-8])\.\d\b""")

    private val KNOWN_INDIAN_CITIES = listOf(
        "Mumbai", "New Delhi", "Delhi", "Bengaluru", "Bangalore", "Chennai",
        "Kolkata", "Hyderabad", "Pune", "Bhopal", "Indore", "Jaipur",
        "Ahmedabad", "Lucknow", "Chandigarh", "Kochi", "Cochin", "Patna",
        "Surat", "Nagpur", "Goa", "Varanasi", "Amritsar", "Guwahati",
        "Srinagar", "Coimbatore", "Thiruvananthapuram", "Madurai", "Visakhapatnam",
        "Kanpur", "Agra", "Ranchi", "Raipur", "Dehradun", "Mysuru", "Mangalore",
        "Vadodara", "Rajkot", "Ludhiana", "Jalandhar", "Shimla", "Udaipur", "Jodhpur",
    )

    private val UNSUPPORTED_URL_PATTERNS = listOf(".pls", ".asx", ".ram", ".wma", ".wmv", ".ogg.m3u")

    internal data class LiveStreamCandidate(
        val name: String,
        val tags: String,
        val state: String,
        val streamUrl: String,
        val bitrateLabel: String,
        val clickCount: Int,
    )

    internal data class LiveIndianFetchResult(
        val stations: List<RadioStation>,
        val streamCandidates: List<LiveStreamCandidate>,
    )

    suspend fun fetchLiveIndianStations(): List<RadioStation> =
        fetchLiveIndianDirectory().stations

    internal suspend fun fetchLiveIndianDirectory(): LiveIndianFetchResult = withContext(Dispatchers.IO) {
        var primaryJson: String? = null
        for (endpoint in ENDPOINTS) {
            primaryJson = fetchJsonString(endpoint)
            if (primaryJson != null) break
        }
        if (primaryJson == null) {
            return@withContext LiveIndianFetchResult(emptyList(), emptyList())
        }

        val stations = parseRadioBrowserJson(primaryJson)
        val candidates = parseStreamCandidates(primaryJson).toMutableList()

        // Also run a lightweight Bhopal-specific search on countrycode=IN to catch regional
        // stations (Akashvani Bhopal, Gyan Vani, Bhopal FM) that may sit outside top-100 clicks.
        for (endpoint in BHOPAL_SEARCH_ENDPOINTS) {
            val bhopalJson = fetchJsonString(endpoint) ?: continue
            val bhopalCandidates = parseStreamCandidates(bhopalJson)
            if (bhopalCandidates.isNotEmpty()) {
                candidates.addAll(bhopalCandidates)
                break
            }
        }

        LiveIndianFetchResult(
            stations = stations,
            streamCandidates = candidates,
        )
    }

    /**
     * On-demand lightweight fetch for a specific Indian State or Union Territory:
     * queries `search?countrycode=IN&state=<STATE>&hidebroken=true&limit=30`, with
     * automatic fallback to `name`/`tag` matching the state or its primary language.
     */
    suspend fun fetchStationsForState(stateName: String): List<RadioStation> = withContext(Dispatchers.IO) {
        if (stateName == IndianStates.ALL_STATES || stateName == IndianStates.NATIONAL) {
            return@withContext emptyList()
        }
        val hint = IndianStates.searchHints[stateName]
        val encodedState = urlEncode(hint?.apiStateQuery ?: stateName)

        val collected = LinkedHashMap<String, RadioStation>()

        fun mergeParsed(json: String?) {
            if (json.isNullOrBlank()) return
            parseRadioBrowserJson(json, forcedState = stateName).forEach { station ->
                collected.putIfAbsent(station.streamUrl.lowercase(Locale.US), station)
            }
        }

        // 1. Primary query by Radio Browser `state` parameter
        mergeParsed(fetchFirstMirror("/json/stations/search?countrycode=IN&state=$encodedState&hidebroken=true&order=clickcount&reverse=true&limit=30"))

        // 2. Fallback query by state/city name if sparse
        if (collected.size < 4 && hint != null) {
            val encodedName = urlEncode(hint.fallbackName)
            mergeParsed(fetchFirstMirror("/json/stations/search?countrycode=IN&name=$encodedName&hidebroken=true&order=clickcount&reverse=true&limit=25"))
        }

        // 3. Fallback query by primary regional language tag if still sparse
        if (collected.size < 4 && hint != null && hint.fallbackTag != "hindi" && hint.fallbackTag != "english") {
            val encodedTag = urlEncode(hint.fallbackTag)
            mergeParsed(fetchFirstMirror("/json/stations/search?countrycode=IN&tag=$encodedTag&hidebroken=true&order=clickcount&reverse=true&limit=25"))
        }

        collected.values.toList()
    }

    private fun fetchFirstMirror(pathAndQuery: String): String? {
        for (host in MIRROR_HOSTS) {
            val result = fetchJsonString("$host$pathAndQuery")
            if (result != null) return result
        }
        return null
    }

    private fun urlEncode(value: String): String =
        runCatching { URLEncoder.encode(value, "UTF-8") }.getOrDefault(value.replace(" ", "%20"))

    /**
     * Dynamically matches verified active Radio Browser `url_resolved` streams (MP3/AAC/HLS)
     * to curated Indian fallback stations by brand/tags while preserving reliable defaults.
     */
    internal fun resolveFallbackStreams(
        fallbackStations: List<RadioStation>,
        candidates: List<LiveStreamCandidate>,
    ): List<RadioStation> {
        if (candidates.isEmpty()) return fallbackStations
        return fallbackStations.map { station ->
            val bestMatch = findBestCandidateForCuratedStation(station.id, candidates)
            if (bestMatch != null) {
                station.copy(
                    streamUrl = bestMatch.streamUrl,
                    bitrateLabel = bestMatch.bitrateLabel,
                )
            } else {
                station
            }
        }
    }

    private fun findBestCandidateForCuratedStation(
        stationId: String,
        candidates: List<LiveStreamCandidate>,
    ): LiveStreamCandidate? {
        var bestCandidate: LiveStreamCandidate? = null
        var bestScore = 0
        for (candidate in candidates) {
            val score = scoreCuratedFallbackCandidate(stationId, candidate)
            if (score > bestScore) {
                bestScore = score
                bestCandidate = candidate
            }
        }
        return bestCandidate
    }

    private fun scoreCuratedFallbackCandidate(
        stationId: String,
        candidate: LiveStreamCandidate,
    ): Int {
        val name = candidate.name.lowercase(Locale.US)
        val combined = "${candidate.name} ${candidate.tags} ${candidate.state}".lowercase(Locale.US)
        val clickBonus = (candidate.clickCount.coerceAtMost(5_000) / 500)
        return when (stationId) {
            "radio_city_911" -> {
                if (!name.containsAny("radio city", "radiocity")) return 0
                var score = 100 + clickBonus
                if (combined.contains("hindi") || combined.contains("91.1")) score += 40
                if (combined.containsAny("tamil", "telugu", "kannada", "malayalam", "punjabi")) score -= 30
                score
            }
            "big_fm_927" -> {
                if (!name.containsAny("big fm", "big 92.7", "92.7 big", "bigfm")) return 0
                100 + clickBonus + if (combined.contains("92.7") || combined.contains("hindi")) 30 else 0
            }
            "red_fm_935" -> {
                if (!name.containsAny("red fm", "redfm", "93.5 red")) return 0
                100 + clickBonus + if (combined.contains("93.5") || combined.contains("hindi")) 30 else 0
            }
            "air_fm_rainbow" -> {
                if (!combined.containsAny("fm rainbow", "air rainbow")) return 0
                100 + clickBonus + if (combined.contains("delhi")) 30 else 0
            }
            "radio_mirchi_983" -> {
                if (!name.containsAny("radio mirchi", "mirchi 98.3", "mirchi")) return 0
                var score = 100 + clickBonus
                if (combined.contains("98.3")) score += 35
                if (combined.contains("hindi") || combined.contains("bollywood")) score += 25
                if (combined.containsAny("tamil", "telugu", "malayalam", "kannada", "bengali")) score -= 40
                score
            }
            "air_fm_gold" -> {
                if (!combined.containsAny("fm gold", "air gold")) return 0
                100 + clickBonus + if (combined.contains("delhi")) 30 else 0
            }
            "vividh_bharati" -> {
                if (!combined.containsAny("vividh bharati", "vividhbharati", "vividh bharti")) return 0
                100 + clickBonus + if (candidate.streamUrl.contains(".m3u8", ignoreCase = true)) 15 else 0
            }
            "air_bhopal" -> {
                if (!combined.containsAny("akashvani", "all india radio", "air bhopal")) return 0
                if (!combined.contains("bhopal")) return 0
                140 + clickBonus
            }
            else -> 0
        }
    }

    /**
     * Dynamically matches verified active Radio Browser `url_resolved` streams (MP3/AAC/HLS)
     * to curated Bhopal stations by station name/tags/state while preserving reliable fallbacks.
     */
    internal fun resolveBhopalStreams(
        bhopalStations: List<RadioStation>,
        candidates: List<LiveStreamCandidate>,
    ): List<RadioStation> {
        if (candidates.isEmpty()) return bhopalStations
        return bhopalStations.map { station ->
            val bestMatch = findBestCandidateForBhopalStation(station.id, candidates)
            if (bestMatch != null) {
                station.copy(
                    streamUrl = bestMatch.streamUrl,
                    bitrateLabel = bestMatch.bitrateLabel,
                )
            } else {
                station
            }
        }
    }

    private fun findBestCandidateForBhopalStation(
        stationId: String,
        candidates: List<LiveStreamCandidate>,
    ): LiveStreamCandidate? {
        var bestCandidate: LiveStreamCandidate? = null
        var bestScore = 0

        for (candidate in candidates) {
            val score = scoreBhopalCandidate(stationId, candidate)
            if (score > bestScore) {
                bestScore = score
                bestCandidate = candidate
            }
        }
        return bestCandidate
    }

    private fun scoreBhopalCandidate(
        stationId: String,
        candidate: LiveStreamCandidate,
    ): Int {
        val name = candidate.name.lowercase(Locale.US)
        val combined = "${candidate.name} ${candidate.tags} ${candidate.state}".lowercase(Locale.US)
        val hasBhopal = combined.contains("bhopal") || combined.contains("madhya pradesh")
        val clickBonus = (candidate.clickCount.coerceAtMost(5_000) / 500)

        return when (stationId) {
            "bhopal_big_927" -> {
                val matchesBrand = name.containsAny("big fm", "big 92.7", "92.7 big", "bigfm") ||
                    combined.containsAny("big fm", "big 92.7")
                if (!matchesBrand) return 0
                var score = 100 + clickBonus
                if (hasBhopal) score += 80
                if (combined.contains("92.7")) score += 30
                if (combined.contains("hindi") || combined.contains("bollywood")) score += 15
                score
            }

            "bhopal_red_935" -> {
                val matchesBrand = name.containsAny("red fm", "redfm", "93.5 red") ||
                    combined.containsAny("red fm", "93.5 red")
                if (!matchesBrand) return 0
                var score = 100 + clickBonus
                if (hasBhopal) score += 80
                if (combined.contains("93.5")) score += 30
                if (combined.contains("hindi") || combined.contains("bollywood")) score += 15
                score
            }

            "bhopal_my_fm_943" -> {
                val matchesBrand = name.containsAny("my fm", "myfm", "94.3 my") ||
                    combined.containsAny("my fm", "94.3 my", "jiyo dil se")
                if (!matchesBrand) return 0
                var score = 100 + clickBonus
                if (hasBhopal) score += 80
                if (combined.contains("94.3")) score += 30
                score
            }

            "bhopal_mirchi_983" -> {
                val matchesBrand = name.containsAny("radio mirchi", "mirchi 98.3", "mirchi")
                if (!matchesBrand) return 0
                var score = 100 + clickBonus
                if (hasBhopal) score += 80
                if (combined.contains("98.3")) score += 35
                if (combined.contains("hindi") || combined.contains("bollywood")) score += 20
                // Prefer Hindi Mirchi over regional Mirchi variants for Bhopal
                if (combined.containsAny("tamil", "telugu", "malayalam", "kannada", "bengali", "punjabi")) {
                    score -= 40
                }
                score
            }

            "bhopal_vividh_bharati_1035" -> {
                val matchesBrand = combined.containsAny("vividh bharati", "vividhbharati", "vividh bharti")
                if (!matchesBrand) return 0
                var score = 100 + clickBonus
                if (hasBhopal) score += 80
                if (combined.containsAny("akashvani", "all india radio", "air")) score += 25
                if (candidate.streamUrl.contains(".m3u8", ignoreCase = true)) score += 15
                score
            }

            "bhopal_gyan_vani_1042" -> {
                val matchesBrand = combined.containsAny("gyan vani", "gyanvani", "ignou")
                if (!matchesBrand) return 0
                var score = 100 + clickBonus
                if (hasBhopal) score += 80
                if (combined.contains("104.2")) score += 30
                score
            }

            "bhopal_akashvani_1593" -> {
                val matchesAkashvani = combined.containsAny("akashvani", "all india radio", "air bhopal")
                if (!matchesAkashvani) return 0
                if (!hasBhopal && !name.contains("bhopal")) return 0
                var score = 140 + clickBonus
                if (name.contains("bhopal")) score += 50
                if (combined.contains("1593") || combined.contains("am")) score += 30
                if (candidate.streamUrl.contains(".m3u8", ignoreCase = true)) score += 15
                score
            }

            else -> 0
        }
    }

    internal fun parseStreamCandidates(jsonText: String): List<LiveStreamCandidate> {
        val rawArray = runCatching { JSONArray(jsonText) }.getOrNull() ?: return emptyList()
        val result = ArrayList<LiveStreamCandidate>(rawArray.length())
        for (i in 0 until rawArray.length()) {
            val item = rawArray.optJSONObject(i) ?: continue
            if (item.optInt("lastcheckok", 1) == 0) continue

            val rawName = item.optString("name", "").trim().replace(Regex("\\s+"), " ")
            if (rawName.length < 2) continue

            val resolvedUrl = item.optString("url_resolved", "").trim()
                .ifEmpty { item.optString("url", "").trim() }
            val codec = item.optString("codec", "").trim().uppercase(Locale.US)
            val isHls = item.optInt("hls", 0) == 1

            if (!isSupportedAudioStream(resolvedUrl, codec, isHls)) continue

            val bitrate = item.optInt("bitrate", 0)
            result += LiveStreamCandidate(
                name = rawName,
                tags = item.optString("tags", ""),
                state = item.optString("state", ""),
                streamUrl = resolvedUrl,
                bitrateLabel = buildBitrateLabel(bitrate, codec, isHls, resolvedUrl),
                clickCount = item.optInt("clickcount", 0),
            )
        }
        return result
    }

    private fun fetchJsonString(endpointUrl: String): String? {
        var connection: HttpURLConnection? = null
        return try {
            val url = URL(endpointUrl)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json")
            }

            val code = connection.responseCode
            if (code !in 200..299) {
                Log.w(TAG, "Radio Browser mirror $endpointUrl returned HTTP $code")
                return null
            }

            BufferedReader(InputStreamReader(connection.inputStream, Charsets.UTF_8)).use { reader ->
                reader.readText()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to fetch stations from $endpointUrl: ${e.message}")
            null
        } finally {
            connection?.disconnect()
        }
    }

    internal fun parseRadioBrowserJson(
        jsonText: String,
        forcedState: String? = null,
    ): List<RadioStation> {
        val rawArray = runCatching { JSONArray(jsonText) }.getOrNull() ?: return emptyList()

        data class RawStation(
            val id: String,
            val name: String,
            val streamUrl: String,
            val genre: String,
            val location: String,
            val bitrateLabel: String,
            val language: String,
            val state: String,
            val explicitFreq: Float?,
        )

        val candidates = mutableListOf<RawStation>()
        val seenUrls = HashSet<String>()
        val seenNames = HashSet<String>()

        for (i in 0 until rawArray.length()) {
            val item = rawArray.optJSONObject(i) ?: continue
            if (item.optInt("lastcheckok", 1) == 0) continue

            val rawName = item.optString("name", "").trim()
                .replace(Regex("\\s+"), " ")
            if (rawName.length < 2) continue

            val resolvedUrl = item.optString("url_resolved", "").trim()
                .ifEmpty { item.optString("url", "").trim() }
            val codec = item.optString("codec", "").trim().uppercase(Locale.US)
            val isHls = item.optInt("hls", 0) == 1

            if (!isSupportedAudioStream(resolvedUrl, codec, isHls)) continue

            val normalizedUrl = resolvedUrl.lowercase(Locale.US)
            val normalizedName = rawName.lowercase(Locale.US)
            if (!seenUrls.add(normalizedUrl) || !seenNames.add(normalizedName)) continue

            val tags = item.optString("tags", "")
            val rawState = item.optString("state", "")
            val rawLanguage = item.optString("language", "")
            val bitrate = item.optInt("bitrate", 0)

            val uuid = item.optString("stationuuid", "")
                .ifBlank { "in_${normalizedName.hashCode().toUInt()}" }
            val genre = classifyIndianGenre(rawName, tags, rawLanguage)
            val location = formatIndianLocation(rawState, rawName, tags)
            val language = formatLanguage(rawLanguage, tags, rawName)
            val normalizedState = forcedState ?: IndianStates.normalizeIndianState(
                rawState = rawState,
                name = rawName,
                tags = tags,
                language = rawLanguage,
                location = location,
            )
            val resolvedLocation = if (location == "India" && normalizedState != IndianStates.NATIONAL) {
                "$normalizedState, IN"
            } else {
                location
            }
            val bitrateLabel = buildBitrateLabel(bitrate, codec, isHls, resolvedUrl)
            val explicitFreq = extractFrequency(rawName) ?: extractFrequency(tags)

            candidates += RawStation(
                id = uuid,
                name = rawName,
                streamUrl = resolvedUrl,
                genre = genre,
                location = resolvedLocation,
                bitrateLabel = bitrateLabel,
                language = language,
                state = normalizedState,
                explicitFreq = explicitFreq,
            )
        }

        if (candidates.isEmpty()) return emptyList()

        // Assign explicit FM frequencies first, then distribute remaining stations evenly across 88.1–107.9 MHz
        val usedSteps = HashSet<Int>()
        val assigned = arrayOfNulls<RadioStation>(candidates.size)
        val needsFreqIndices = mutableListOf<Int>()

        candidates.forEachIndexed { index, raw ->
            val explicit = raw.explicitFreq?.let { FmBandConfig.snapFrequency(it) }
            if (explicit != null && explicit in 88.0f..108.0f) {
                val step = FmBandConfig.frequencyToStep(explicit)
                if (usedSteps.add(step)) {
                    assigned[index] = RadioStation(
                        id = raw.id,
                        name = raw.name,
                        frequencyMhz = explicit,
                        streamUrl = raw.streamUrl,
                        genre = raw.genre,
                        location = raw.location,
                        bitrateLabel = raw.bitrateLabel,
                        language = raw.language,
                        state = raw.state,
                    )
                    return@forEachIndexed
                }
            }
            needsFreqIndices += index
        }

        // Evenly space unassigned stations deterministically from 88.1 to 107.9 MHz
        val minStep = FmBandConfig.frequencyToStep(88.1f)
        val maxStep = FmBandConfig.frequencyToStep(107.9f)
        val span = (maxStep - minStep).coerceAtLeast(1)
        val count = needsFreqIndices.size.coerceAtLeast(1)

        needsFreqIndices.forEachIndexed { pos, candidateIndex ->
            val raw = candidates[candidateIndex]
            val idealStep = minStep + ((pos + 0.5f) * span / count).roundToInt()
            val freeStep = findNearestFreeStep(idealStep, minStep, maxStep, usedSteps)
            usedSteps.add(freeStep)
            val freq = FmBandConfig.stepToFrequency(freeStep)

            assigned[candidateIndex] = RadioStation(
                id = raw.id,
                name = raw.name,
                frequencyMhz = freq,
                streamUrl = raw.streamUrl,
                genre = raw.genre,
                location = raw.location,
                bitrateLabel = raw.bitrateLabel,
                language = raw.language,
                state = raw.state,
            )
        }

        return assigned.filterNotNull().sortedBy { it.frequencyMhz }
    }

    fun serializeStations(stations: List<RadioStation>): String {
        val array = JSONArray()
        stations.forEach { station ->
            val obj = JSONObject().apply {
                put("id", station.id)
                put("name", station.name)
                put("frequencyMhz", station.frequencyMhz.toDouble())
                put("streamUrl", station.streamUrl)
                put("genre", station.genre)
                put("location", station.location)
                put("bitrateLabel", station.bitrateLabel)
                put("language", station.language)
                put("state", station.state)
                if (!station.subtitleOverride.isNullOrBlank()) {
                    put("subtitleOverride", station.subtitleOverride)
                }
                if (station.band == RadioBand.AM) {
                    put("band", RadioBand.AM.name)
                }
                if (station.frequencyKhz != null) {
                    put("frequencyKhz", station.frequencyKhz)
                }
            }
            array.put(obj)
        }
        return array.toString()
    }

    fun deserializeCachedStations(jsonText: String): List<RadioStation> {
        val array = runCatching { JSONArray(jsonText) }.getOrNull() ?: return emptyList()
        val result = ArrayList<RadioStation>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val id = obj.optString("id", "").ifBlank { continue }
            val name = obj.optString("name", "").ifBlank { continue }
            val url = obj.optString("streamUrl", "").ifBlank { continue }
            val freq = FmBandConfig.snapFrequency(obj.optDouble("frequencyMhz", 98.3).toFloat())
            val band = if (obj.optString("band", "FM").equals("AM", ignoreCase = true)) {
                RadioBand.AM
            } else {
                RadioBand.FM
            }
            val khz = obj.optInt("frequencyKhz", -1).takeIf { it > 0 }
            val subtitleOverride = obj.optString("subtitleOverride", "").ifBlank { null }
            val location = obj.optString("location", "India, IN").ifBlank { "India, IN" }
            val language = obj.optString("language", "Hindi").ifBlank { "Hindi" }
            val rawState = obj.optString("state", "").trim()
            val resolvedState = if (rawState.isNotEmpty() &&
                (rawState == IndianStates.NATIONAL || IndianStates.isValidRegion(rawState))
            ) {
                rawState
            } else {
                IndianStates.normalizeIndianState(
                    rawState = rawState,
                    name = name,
                    tags = "",
                    language = language,
                    location = location,
                )
            }
            result += RadioStation(
                id = id,
                name = name,
                frequencyMhz = freq,
                streamUrl = url,
                genre = obj.optString("genre", "Bollywood").ifBlank { "Bollywood" },
                location = location,
                bitrateLabel = obj.optString("bitrateLabel", "Live Audio"),
                language = language,
                subtitleOverride = subtitleOverride,
                band = band,
                frequencyKhz = khz,
                state = resolvedState,
            )
        }
        return result.sortedWith(StationRepository.stationOrderComparator)
    }

    internal fun isSupportedAudioStream(url: String, codec: String, isHls: Boolean): Boolean {
        if (url.isBlank()) return false
        val lowerUrl = url.lowercase(Locale.US)
        if (!lowerUrl.startsWith("http://") && !lowerUrl.startsWith("https://")) return false
        if (UNSUPPORTED_URL_PATTERNS.any { lowerUrl.contains(it) }) return false

        if (isHls || lowerUrl.contains(".m3u8")) return true

        val supportedCodecs = setOf("MP3", "AAC", "AAC+", "HE-AAC", "MPEG", "OGG", "OPUS", "")
        if (codec !in supportedCodecs && !codec.contains("AAC") && !codec.contains("MP3")) {
            return false
        }
        return true
    }

    internal fun classifyIndianGenre(name: String, tags: String, language: String): String {
        val combined = "$name $tags $language".lowercase(Locale.US)
        return when {
            combined.containsAny(
                "devotional", "bhakti", "gurbani", "shabad", "kirtan", "spiritual",
                "mantra", "bhajan", "krishna", "shiva", "hanuman", "quran", "islamic",
                "christian", "gospel", "vedic", "sai baba", "harmandir",
            ) -> "Devotional"

            combined.containsAny(
                "news", "talk", "akashvani", "all india radio", "air news",
                "fm gold", "sports", "cricket", "bbc", "current affairs",
            ) -> "News"

            combined.containsAny(
                "retro", "oldies", "classic", "evergreen", "70s", "80s", "90s",
                "vividh bharati", "kishore", "rafi", "lata", "mukesh", "ghazal",
                "purani jeans", "golden era",
            ) -> "Retro"

            combined.containsAny(
                "chill", "lounge", "ambient", "lofi", "lo-fi", "romantic", "love",
                "ishq", "sufi", "acoustic", "soft", "instrumental", "classical",
                "carnatic", "hindustani", "relax", "meditation",
            ) -> "Chill"

            combined.containsAny(
                "indie", "english", "rock", "edm", "electronic", "jazz",
                "hiphop", "hip-hop", "alternative", "international", "club", "dance",
            ) -> "Indie"

            combined.containsAny(
                "punjabi", "tamil", "telugu", "malayalam", "kannada", "bengali",
                "marathi", "gujarati", "bhojpuri", "assamese", "odia", "urdu",
                "kerala", "chennai", "kolkata", "hyderabad", "punjab", "regional",
            ) -> "Regional"

            else -> "Bollywood"
        }
    }

    private fun formatIndianLocation(state: String, name: String, tags: String): String {
        val searchSpace = "$state $name $tags"
        val matchedCity = KNOWN_INDIAN_CITIES.firstOrNull { city ->
            searchSpace.contains(city, ignoreCase = true)
        }
        if (matchedCity != null) {
            val normalizedCity = if (matchedCity.equals("Bangalore", ignoreCase = true)) {
                "Bengaluru"
            } else if (matchedCity.equals("Cochin", ignoreCase = true)) {
                "Kochi"
            } else {
                matchedCity
            }
            return "$normalizedCity, IN"
        }

        val cleanState = state.trim()
            .replace(Regex(",?\\s*India$", RegexOption.IGNORE_CASE), "")
            .trim()
        if (cleanState.isNotEmpty() && cleanState.length <= 24) {
            val titleState = cleanState.split(" ")
                .filter { it.isNotBlank() }
                .joinToString(" ") { part ->
                    part.replaceFirstChar { ch ->
                        if (ch.isLowerCase()) ch.titlecase(Locale.US) else ch.toString()
                    }
                }
            return "$titleState, IN"
        }

        return "India"
    }

    private fun formatLanguage(rawLanguage: String, tags: String, name: String): String {
        val cleaned = rawLanguage.split(",", ";")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString(", ") { part ->
                part.replaceFirstChar { ch ->
                    if (ch.isLowerCase()) ch.titlecase(Locale.US) else ch.toString()
                }
            }
        if (cleaned.isNotBlank()) return cleaned

        val combined = "$name $tags".lowercase(Locale.US)
        return when {
            combined.contains("punjabi") -> "Punjabi"
            combined.contains("tamil") -> "Tamil"
            combined.contains("telugu") -> "Telugu"
            combined.contains("malayalam") -> "Malayalam"
            combined.contains("kannada") -> "Kannada"
            combined.contains("bengali") -> "Bengali"
            combined.contains("marathi") -> "Marathi"
            combined.contains("gujarati") -> "Gujarati"
            combined.contains("english") -> "English"
            else -> "Hindi"
        }
    }

    private fun buildBitrateLabel(bitrate: Int, codec: String, isHls: Boolean, url: String): String {
        val format = when {
            isHls || url.contains(".m3u8", ignoreCase = true) -> "HLS"
            codec.isNotBlank() -> codec
            else -> "Live"
        }
        return if (bitrate > 0) "$bitrate kbps $format" else "$format Stream"
    }

    private fun extractFrequency(text: String): Float? {
        val match = FREQ_REGEX.find(text) ?: return null
        return match.value.toFloatOrNull()?.takeIf { it in FmBandConfig.MIN_FREQ_MHZ..FmBandConfig.MAX_FREQ_MHZ }
    }

    private fun findNearestFreeStep(
        idealStep: Int,
        minStep: Int,
        maxStep: Int,
        usedSteps: Set<Int>,
    ): Int {
        val clamped = idealStep.coerceIn(minStep, maxStep)
        if (clamped !in usedSteps) return clamped
        for (offset in 1..(maxStep - minStep)) {
            val up = clamped + offset
            if (up <= maxStep && up !in usedSteps) return up
            val down = clamped - offset
            if (down >= minStep && down !in usedSteps) return down
        }
        return clamped
    }

    private fun String.containsAny(vararg keywords: String): Boolean =
        keywords.any { this.contains(it) }
}
