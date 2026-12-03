package com.example.data

import com.example.model.FmBandConfig
import com.example.model.RadioStation
import kotlin.math.abs

/**
 * Lightweight in-memory directory of reliable public HTTPS internet radio streams
 * mapped cleanly across the 87.5–108.0 MHz FM band.
 */
object StationRepository {

    val stations: List<RadioStation> = listOf(
        RadioStation(
            id = "kexp",
            name = "KEXP Seattle",
            frequencyMhz = 88.5f,
            streamUrl = "https://kexp-mp3-128.streamguys1.com/kexp128.mp3",
            genre = "Indie",
            location = "Seattle, US",
            bitrateLabel = "128 kbps MP3",
        ),
        RadioStation(
            id = "jazz24",
            name = "Jazz24",
            frequencyMhz = 89.9f,
            streamUrl = "https://live.wostreaming.net/direct/ppm-jazz24aac-ibc1",
            genre = "Jazz",
            location = "Tacoma, US",
            bitrateLabel = "AAC Live",
        ),
        RadioStation(
            id = "groovesalad",
            name = "Groove Salad",
            frequencyMhz = 91.5f,
            streamUrl = "https://ice1.somafm.com/groovesalad-128-mp3",
            genre = "Ambient",
            location = "San Francisco, US",
            bitrateLabel = "128 kbps MP3",
        ),
        RadioStation(
            id = "wnyc",
            name = "WNYC 93.9 FM",
            frequencyMhz = 93.9f,
            streamUrl = "https://fm939.wnyc.org/wnycfm",
            genre = "News",
            location = "New York, US",
            bitrateLabel = "Live FM",
        ),
        RadioStation(
            id = "radioparadise",
            name = "Radio Paradise",
            frequencyMhz = 95.7f,
            streamUrl = "https://stream.radioparadise.com/aac-128",
            genre = "Eclectic",
            location = "California, US",
            bitrateLabel = "128 kbps AAC",
        ),
        RadioStation(
            id = "lush",
            name = "SomaFM Lush",
            frequencyMhz = 98.3f,
            streamUrl = "https://ice1.somafm.com/lush-128-mp3",
            genre = "Chill",
            location = "San Francisco, US",
            bitrateLabel = "128 kbps MP3",
        ),
        RadioStation(
            id = "swissjazz",
            name = "Radio Swiss Jazz",
            frequencyMhz = 100.1f,
            streamUrl = "https://stream.srg-ssr.ch/m/rsj/mp3_128",
            genre = "Jazz",
            location = "Basel, CH",
            bitrateLabel = "128 kbps MP3",
        ),
        RadioStation(
            id = "indiepop",
            name = "Indie Pop Rocks!",
            frequencyMhz = 102.3f,
            streamUrl = "https://ice1.somafm.com/indiepop-128-mp3",
            genre = "Indie",
            location = "San Francisco, US",
            bitrateLabel = "128 kbps MP3",
        ),
        RadioStation(
            id = "swissclassic",
            name = "Radio Swiss Classic",
            frequencyMhz = 104.5f,
            streamUrl = "https://stream.srg-ssr.ch/m/rsc_de/mp3_128",
            genre = "Classical",
            location = "Basel, CH",
            bitrateLabel = "128 kbps MP3",
        ),
        RadioStation(
            id = "defcon",
            name = "DEF CON Radio",
            frequencyMhz = 106.1f,
            streamUrl = "https://ice1.somafm.com/defcon-128-mp3",
            genre = "Electronic",
            location = "Las Vegas, US",
            bitrateLabel = "128 kbps MP3",
        ),
        RadioStation(
            id = "spacestation",
            name = "Space Station Soma",
            frequencyMhz = 107.5f,
            streamUrl = "https://ice1.somafm.com/spacestation-128-mp3",
            genre = "Ambient",
            location = "San Francisco, US",
            bitrateLabel = "128 kbps MP3",
        ),
    )

    val defaultFavoriteIds: Set<String> = setOf("lush", "groovesalad", "jazz24", "radioparadise")

    val genres: List<String> = stations.map { it.genre }.distinct().sorted()

    fun getDefaultStation(): RadioStation =
        stations.firstOrNull { it.id == "lush" } ?: stations.first()

    fun findById(id: String): RadioStation? = stations.firstOrNull { it.id == id }

    fun findClosestStation(frequencyMhz: Float): RadioStation {
        val snapped = FmBandConfig.snapFrequency(frequencyMhz)
        return stations.minBy { abs(it.frequencyMhz - snapped) }
    }

    fun findExactOrNearbyStation(frequencyMhz: Float, toleranceMhz: Float = 0.45f): RadioStation? {
        val closest = findClosestStation(frequencyMhz)
        return if (abs(closest.frequencyMhz - frequencyMhz) <= toleranceMhz) closest else null
    }

    fun nextStation(currentFrequencyMhz: Float): RadioStation {
        val snapped = FmBandConfig.snapFrequency(currentFrequencyMhz)
        return stations.firstOrNull { it.frequencyMhz > snapped + 0.05f } ?: stations.first()
    }

    fun previousStation(currentFrequencyMhz: Float): RadioStation {
        val snapped = FmBandConfig.snapFrequency(currentFrequencyMhz)
        return stations.lastOrNull { it.frequencyMhz < snapped - 0.05f } ?: stations.last()
    }
}
