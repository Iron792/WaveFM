package com.ironic7.wavefm.data

import android.util.Log
import com.ironic7.wavefm.model.FmBandConfig
import com.ironic7.wavefm.model.RadioStation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Zero-bloat Radio Browser API client using standard HttpURLConnection + org.json.JSONArray.
 * Fetches live Indian radio stations from the primary mirror with automatic fallback mirror.
 */
object IndianRadioApiClient {

    private const val TAG = "IndianRadioApiClient"
    private const val USER_AGENT = "WaveFM/1.0"
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 10_000

    private val ENDPOINTS = listOf(
        "https://de1.api.radio-browser.info/json/stations/bycountrycodeexact/IN?hidebroken=true&order=clickcount&reverse=true&limit=60",
        "https://at1.api.radio-browser.info/json/stations/bycountrycodeexact/IN?hidebroken=true&order=clickcount&reverse=true&limit=60",
    )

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

    suspend fun fetchLiveIndianStations(): List<RadioStation> = withContext(Dispatchers.IO) {
        for (endpoint in ENDPOINTS) {
            val rawJson = fetchJsonString(endpoint) ?: continue
            val parsed = parseRadioBrowserJson(rawJson)
            if (parsed.isNotEmpty()) {
                return@withContext parsed
            }
        }
        emptyList()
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

    internal fun parseRadioBrowserJson(jsonText: String): List<RadioStation> {
        val rawArray = runCatching { JSONArray(jsonText) }.getOrNull() ?: return emptyList()

        data class RawStation(
            val id: String,
            val name: String,
            val streamUrl: String,
            val genre: String,
            val location: String,
            val bitrateLabel: String,
            val language: String,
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
            val state = item.optString("state", "")
            val rawLanguage = item.optString("language", "")
            val bitrate = item.optInt("bitrate", 0)

            val uuid = item.optString("stationuuid", "")
                .ifBlank { "in_${normalizedName.hashCode().toUInt()}" }
            val genre = classifyIndianGenre(rawName, tags, rawLanguage)
            val location = formatIndianLocation(state, rawName, tags)
            val language = formatLanguage(rawLanguage, tags, rawName)
            val bitrateLabel = buildBitrateLabel(bitrate, codec, isHls, resolvedUrl)
            val explicitFreq = extractFrequency(rawName) ?: extractFrequency(tags)

            candidates += RawStation(
                id = uuid,
                name = rawName,
                streamUrl = resolvedUrl,
                genre = genre,
                location = location,
                bitrateLabel = bitrateLabel,
                language = language,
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
            result += RadioStation(
                id = id,
                name = name,
                frequencyMhz = freq,
                streamUrl = url,
                genre = obj.optString("genre", "Bollywood").ifBlank { "Bollywood" },
                location = obj.optString("location", "India, IN").ifBlank { "India, IN" },
                bitrateLabel = obj.optString("bitrateLabel", "Live Audio"),
                language = obj.optString("language", "Hindi").ifBlank { "Hindi" },
            )
        }
        return result.sortedBy { it.frequencyMhz }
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
