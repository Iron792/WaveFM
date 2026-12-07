package com.ironic7.wavefm.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.compose.runtime.Immutable
import com.ironic7.wavefm.model.FmBandConfig
import com.ironic7.wavefm.model.RadioMode
import com.ironic7.wavefm.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.waveFmDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "wavefm_preferences"
)

@Immutable
data class WaveFmUserPreferences(
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val amoledBlack: Boolean = true,
    val dynamicColor: Boolean = true,
    val favoriteStationIds: Set<String> = StationRepository.defaultFavoriteIds,
    val favoriteOfflineFrequencies: Set<String> = emptySet(),
    val lastMode: RadioMode = RadioMode.ONLINE,
    val lastFrequencyMhz: Float = 98.3f,
    val selectedRegion: String = IndianStates.ALL_STATES,
)

class WaveFmPreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val AMOLED_BLACK = booleanPreferencesKey("amoled_black")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val FAVORITE_STATIONS = stringSetPreferencesKey("favorite_station_ids")
        val FAVORITE_OFFLINE_FREQS = stringSetPreferencesKey("favorite_offline_freqs")
        val FAVORITES_INITIALIZED = booleanPreferencesKey("favorites_initialized")
        val LAST_MODE = stringPreferencesKey("last_mode")
        val LAST_FREQUENCY = floatPreferencesKey("last_frequency_mhz")
        val SELECTED_REGION = stringPreferencesKey("selected_region")
    }

    val preferencesFlow: Flow<WaveFmUserPreferences> = context.waveFmDataStore.data.map { prefs ->
        val rawTheme = prefs[Keys.THEME_MODE]
        val wasLegacyAmoled = rawTheme == "AMOLED"
        val themeMode = when {
            wasLegacyAmoled -> AppThemeMode.DARK
            rawTheme != null -> runCatching { AppThemeMode.valueOf(rawTheme) }.getOrDefault(AppThemeMode.DARK)
            else -> AppThemeMode.DARK
        }
        val amoledBlack = if (wasLegacyAmoled) true else (prefs[Keys.AMOLED_BLACK] ?: true)

        val dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: true

        val favoritesInitialized = prefs[Keys.FAVORITES_INITIALIZED] ?: false
        val favoriteStations = if (favoritesInitialized) {
            prefs[Keys.FAVORITE_STATIONS] ?: emptySet()
        } else {
            StationRepository.defaultFavoriteIds
        }

        val favoriteOfflineFreqs = prefs[Keys.FAVORITE_OFFLINE_FREQS] ?: emptySet()

        val lastMode = prefs[Keys.LAST_MODE]?.let { raw ->
            runCatching { RadioMode.valueOf(raw) }.getOrDefault(RadioMode.ONLINE)
        } ?: RadioMode.ONLINE

        val lastFrequency = FmBandConfig.snapFrequency(prefs[Keys.LAST_FREQUENCY] ?: 98.3f)

        val storedRegion = prefs[Keys.SELECTED_REGION] ?: IndianStates.ALL_STATES
        val selectedRegion = if (IndianStates.isValidRegion(storedRegion)) {
            storedRegion
        } else {
            IndianStates.ALL_STATES
        }

        WaveFmUserPreferences(
            themeMode = themeMode,
            amoledBlack = amoledBlack,
            dynamicColor = dynamicColor,
            favoriteStationIds = favoriteStations,
            favoriteOfflineFrequencies = favoriteOfflineFreqs,
            lastMode = lastMode,
            lastFrequencyMhz = lastFrequency,
            selectedRegion = selectedRegion,
        )
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.waveFmDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun setAmoledBlack(enabled: Boolean) {
        context.waveFmDataStore.edit { prefs ->
            prefs[Keys.AMOLED_BLACK] = enabled
        }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.waveFmDataStore.edit { prefs ->
            prefs[Keys.DYNAMIC_COLOR] = enabled
        }
    }

    suspend fun toggleFavoriteStation(stationId: String) {
        context.waveFmDataStore.edit { prefs ->
            val initialized = prefs[Keys.FAVORITES_INITIALIZED] ?: false
            val current = if (initialized) {
                prefs[Keys.FAVORITE_STATIONS] ?: emptySet()
            } else {
                StationRepository.defaultFavoriteIds
            }
            val updated = if (stationId in current) current - stationId else current + stationId
            prefs[Keys.FAVORITES_INITIALIZED] = true
            prefs[Keys.FAVORITE_STATIONS] = updated
        }
    }

    suspend fun toggleFavoriteOfflineFrequency(frequencyMhz: Float) {
        val formatted = FmBandConfig.formatFrequency(frequencyMhz)
        context.waveFmDataStore.edit { prefs ->
            val current = prefs[Keys.FAVORITE_OFFLINE_FREQS] ?: emptySet()
            prefs[Keys.FAVORITE_OFFLINE_FREQS] =
                if (formatted in current) current - formatted else current + formatted
        }
    }

    suspend fun saveLastSession(mode: RadioMode, frequencyMhz: Float) {
        context.waveFmDataStore.edit { prefs ->
            prefs[Keys.LAST_MODE] = mode.name
            prefs[Keys.LAST_FREQUENCY] = FmBandConfig.snapFrequency(frequencyMhz)
        }
    }

    suspend fun setSelectedRegion(region: String): String {
        val valid = if (IndianStates.isValidRegion(region)) region else IndianStates.ALL_STATES
        context.waveFmDataStore.edit { prefs ->
            prefs[Keys.SELECTED_REGION] = valid
        }
        return valid
    }
}
