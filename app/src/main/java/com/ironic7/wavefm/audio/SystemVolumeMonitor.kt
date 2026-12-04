package com.ironic7.wavefm.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

/**
 * Bidirectionally synchronizes an inline Compose volume slider with Android's
 * AudioManager.STREAM_MUSIC, including live hardware volume button presses.
 */
class SystemVolumeMonitor(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val _volumeFraction = MutableStateFlow(readCurrentFraction())
    val volumeFraction: StateFlow<Float> = _volumeFraction.asStateFlow()

    private var isStarted = false

    private val volumeObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            _volumeFraction.value = readCurrentFraction()
        }
    }

    private val volumeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == VOLUME_CHANGED_ACTION) {
                val streamType = intent.getIntExtra(EXTRA_VOLUME_STREAM_TYPE, AudioManager.STREAM_MUSIC)
                if (streamType == AudioManager.STREAM_MUSIC) {
                    _volumeFraction.value = readCurrentFraction()
                }
            }
        }
    }

    fun start() {
        if (isStarted) return
        isStarted = true
        _volumeFraction.value = readCurrentFraction()
        runCatching {
            appContext.contentResolver.registerContentObserver(
                Settings.System.CONTENT_URI,
                true,
                volumeObserver,
            )
        }
        runCatching {
            ContextCompat.registerReceiver(
                appContext,
                volumeReceiver,
                IntentFilter(VOLUME_CHANGED_ACTION),
                ContextCompat.RECEIVER_EXPORTED,
            )
        }
    }

    fun setVolumeFraction(fraction: Float) {
        val clamped = fraction.coerceIn(0f, 1f)
        _volumeFraction.value = clamped
        val manager = audioManager ?: return
        runCatching {
            val max = manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val targetIndex = (clamped * max).roundToInt().coerceIn(0, max)
            val current = manager.getStreamVolume(AudioManager.STREAM_MUSIC)
            if (targetIndex != current) {
                manager.setStreamVolume(AudioManager.STREAM_MUSIC, targetIndex, 0)
            }
        }
    }

    fun stop() {
        if (!isStarted) return
        isStarted = false
        runCatching { appContext.contentResolver.unregisterContentObserver(volumeObserver) }
        runCatching { appContext.unregisterReceiver(volumeReceiver) }
    }

    private fun readCurrentFraction(): Float {
        val manager = audioManager ?: return 0.7f
        return runCatching {
            val max = manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val current = manager.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(0, max)
            current.toFloat() / max.toFloat()
        }.getOrDefault(0.7f)
    }

    companion object {
        private const val VOLUME_CHANGED_ACTION = "android.media.VOLUME_CHANGED_ACTION"
        private const val EXTRA_VOLUME_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE"
    }
}
