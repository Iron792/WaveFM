package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.FmBandConfig
import com.example.model.RadioMode
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.waveFmDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "wavefm_preferences"
)

data class WaveFmUserPreferences(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val favoriteStationIds: Set<String> = StationRepository.defaultFavoriteIds,
    val favoriteOfflineFrequencies: Set<String> = emptySet(),
    val lastMode: RadioMode = RadioMode.ONLINE,
    val lastFrequencyMhz: Float = 98.3f,
)

class WaveFmPreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val FAVORITE_STATIONS = stringSetPreferencesKey("favorite_station_ids")
        val FAVORITE_OFFLINE_FREQS = stringSetPreferencesKey("favorite_offline_freqs")
        val FAVORITES_INITIALIZED = booleanPreferencesKey("favorites_initialized")
        val LAST_MODE = stringPreferencesKey("last_mode")
        val LAST_FREQUENCY = floatPreferencesKey("last_frequency_mhz")
    }

    val preferencesFlow: Flow<WaveFmUserPreferences> = context.waveFmDataStore.data.map { prefs ->
        val themeMode = prefs[Keys.THEME_MODE]?.let { raw ->
            runCatching { AppThemeMode.valueOf(raw) }.getOrDefault(AppThemeMode.SYSTEM)
        } ?: AppThemeMode.SYSTEM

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

        WaveFmUserPreferences(
            themeMode = themeMode,
            dynamicColor = dynamicColor,
            favoriteStationIds = favoriteStations,
            favoriteOfflineFrequencies = favoriteOfflineFreqs,
            lastMode = lastMode,
            lastFrequencyMhz = lastFrequency,
        )
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.waveFmDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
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
}
