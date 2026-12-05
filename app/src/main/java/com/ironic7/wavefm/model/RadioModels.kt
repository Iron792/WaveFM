package com.ironic7.wavefm.model

import androidx.compose.runtime.Immutable
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Zero-dependency @Immutable wrappers so Compose treats collection fields
 * in UI state as strongly stable and skips unnecessary recompositions.
 */
@Immutable
data class ImmutableList<T>(val items: List<T> = emptyList())

@Immutable
data class ImmutableSet<T>(val items: Set<T> = emptySet()) {
    operator fun contains(element: T): Boolean = element in items
}

@Immutable
data class ImmutableMap<K, V>(val entries: Map<K, V> = emptyMap()) {
    operator fun get(key: K): V? = entries[key]
}

enum class RadioMode {
    ONLINE,
    OFFLINE,
}

enum class PlaybackState {
    STOPPED,
    BUFFERING,
    PLAYING,
    PAUSED,
    SEEKING,
    ERROR,
}

enum class FmStatusReason {
    READY,
    ANTENNA_REQUIRED,
    HARDWARE_UNSUPPORTED,
}

object FmBandConfig {
    const val MIN_FREQ_MHZ: Float = 87.5f
    const val MAX_FREQ_MHZ: Float = 108.0f
    const val STEP_MHZ: Float = 0.1f
    const val TOTAL_STEPS: Int = 205 // (108.0 - 87.5) / 0.1

    fun snapFrequency(frequencyMhz: Float): Float {
        val clamped = frequencyMhz.coerceIn(MIN_FREQ_MHZ, MAX_FREQ_MHZ)
        return (clamped * 10f).roundToInt() / 10f
    }

    fun stepToFrequency(stepIndex: Int): Float {
        val clampedStep = stepIndex.coerceIn(0, TOTAL_STEPS)
        return (875 + clampedStep) / 10f
    }

    fun frequencyToStep(frequencyMhz: Float): Int {
        val snapped = snapFrequency(frequencyMhz)
        return ((snapped * 10f).roundToInt() - 875).coerceIn(0, TOTAL_STEPS)
    }

    fun formatFrequency(frequencyMhz: Float): String =
        String.format(Locale.US, "%.1f", snapFrequency(frequencyMhz))
}

enum class RadioBand {
    FM,
    AM,
}

@Immutable
data class RadioStation(
    val id: String,
    val name: String,
    val frequencyMhz: Float,
    val streamUrl: String,
    val genre: String,
    val location: String,
    val bitrateLabel: String,
    val language: String = "Hindi",
    val subtitleOverride: String? = null,
    val band: RadioBand = RadioBand.FM,
    val frequencyKhz: Int? = null,
    val state: String = "National",
) {
    val isAmStation: Boolean
        get() = band == RadioBand.AM && frequencyKhz != null

    val frequencyLabel: String
        get() = if (isAmStation) {
            "$frequencyKhz kHz"
        } else {
            FmBandConfig.formatFrequency(frequencyMhz)
        }

    val displayFrequencyNumber: String
        get() = if (isAmStation) {
            frequencyKhz.toString()
        } else {
            FmBandConfig.formatFrequency(frequencyMhz)
        }

    val displayFrequencyUnit: String
        get() = if (isAmStation) "kHz" else "MHz"

    val bandBadgeLabel: String
        get() = if (isAmStation) "AM • kHz" else "FM • MHz"

    /**
     * Clean subtitle that preserves explicit curated subtitles, formats regional stations as
     * "Language/Genre • City, State" (or "Regional • State, IN" when city is unavailable),
     * and replaces generic locations with primary language or "Live".
     */
    val displaySubtitle: String
        get() {
            subtitleOverride?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }

            val cleanedCity = location.trim()
                .removeSuffix(", IN")
                .removeSuffix(",IN")
                .trim()
            val hasSpecificLocation = cleanedCity.isNotEmpty() &&
                !cleanedCity.equals("India", ignoreCase = true) &&
                !cleanedCity.equals("IN", ignoreCase = true) &&
                !cleanedCity.equals("Custom", ignoreCase = true)

            val hasSpecificState = state.isNotBlank() &&
                !state.equals("National", ignoreCase = true)

            if (genre.equals("Regional", ignoreCase = true) && hasSpecificState) {
                val primaryLang = language.split(",").firstOrNull()?.trim()
                    ?.takeIf { it.isNotBlank() && !it.equals("Custom", ignoreCase = true) }
                val prefix = primaryLang ?: "Regional"
                val cityPart = cleanedCity.substringBefore(",").trim()
                val hasDistinctCity = hasSpecificLocation &&
                    cityPart.isNotEmpty() &&
                    !cityPart.equals(state, ignoreCase = true) &&
                    !cleanedCity.equals(state, ignoreCase = true)
                return if (hasDistinctCity) {
                    "$prefix • $cityPart, $state"
                } else {
                    "$prefix • $state, IN"
                }
            }

            if (hasSpecificLocation) {
                return "$genre • $location"
            }

            val primaryLang = language.trim()
                .takeIf { it.isNotBlank() && !it.equals("Custom", ignoreCase = true) }
            return if (primaryLang != null) "$genre • $primaryLang" else "$genre • Live"
        }
}

@Immutable
data class OfflineHardwareStatus(
    val isHardwareSupported: Boolean = false,
    val isHeadsetAntennaConnected: Boolean = false,
    val signalStrengthPercent: Int = 0,
    val reason: FmStatusReason = FmStatusReason.ANTENNA_REQUIRED,
)

@Immutable
data class RadioControllerState(
    val mode: RadioMode = RadioMode.ONLINE,
    val playbackState: PlaybackState = PlaybackState.STOPPED,
    val frequencyMhz: Float = 98.3f,
    val currentStation: RadioStation? = null,
    val liveMetadataTitle: String? = null,
    val audioQualitySpec: String? = null,
    val errorMessage: String? = null,
    val errorEventId: Long = 0L,
    val offlineStatus: OfflineHardwareStatus = OfflineHardwareStatus(),
) {
    val isPlaying: Boolean
        get() = playbackState == PlaybackState.PLAYING

    val isBuffering: Boolean
        get() = playbackState == PlaybackState.BUFFERING || playbackState == PlaybackState.SEEKING

    val isCurrentStationAm: Boolean
        get() = mode == RadioMode.ONLINE && currentStation?.isAmStation == true

    val isFmSliderEnabled: Boolean
        get() = !isCurrentStationAm

    val formattedFrequency: String
        get() = if (isCurrentStationAm) {
            currentStation!!.displayFrequencyNumber
        } else {
            FmBandConfig.formatFrequency(frequencyMhz)
        }
}
