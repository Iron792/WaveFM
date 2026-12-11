package com.ironic7.wavefm.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.media.AudioManager
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Bidirectionally synchronizes inline Compose volume sliders with Android's
 * AudioManager.STREAM_MUSIC without ever blocking the Main thread on Binder IPC.
 *
 * - Reads happen asynchronously on [Dispatchers.IO].
 * - Writes during 60–144Hz slider drags immediately update [volumeFraction] in memory
 *   while coalescing and throttling [AudioManager.setStreamVolume] calls on [Dispatchers.IO].
 */
class SystemVolumeMonitor(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val _volumeFraction = MutableStateFlow(DEFAULT_VOLUME_FRACTION)
    val volumeFraction: StateFlow<Float> = _volumeFraction.asStateFlow()

    @Volatile
    private var isStarted = false

    @Volatile
    private var cachedMaxVolume: Int = DEFAULT_MAX_VOLUME

    @Volatile
    private var lastAppliedIndex: Int = -1

    @Volatile
    private var lastUserWriteElapsedMs: Long = 0L

    private var ioScope: CoroutineScope? = null
    private var pendingWrites: Channel<Float>? = null
    private var pendingReads: Channel<Unit>? = null

    private val volumeObserver = object : ContentObserver(null) {
        override fun onChange(selfChange: Boolean) {
            requestAsyncRefresh()
        }
    }

    private val volumeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == VOLUME_CHANGED_ACTION) {
                val streamType = intent.getIntExtra(EXTRA_VOLUME_STREAM_TYPE, AudioManager.STREAM_MUSIC)
                if (streamType == AudioManager.STREAM_MUSIC) {
                    requestAsyncRefresh()
                }
            }
        }
    }

    fun start() {
        if (isStarted) return
        isStarted = true

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val writeChannel = Channel<Float>(capacity = Channel.CONFLATED)
        val readChannel = Channel<Unit>(capacity = Channel.CONFLATED)
        ioScope = scope
        pendingWrites = writeChannel
        pendingReads = readChannel

        // Coalesced background AudioManager writer (~36ms throttle eliminates Binder IPC stutter)
        scope.launch {
            for (fraction in writeChannel) {
                applyVolumeOnIo(fraction)
                delay(WRITE_THROTTLE_MS)
            }
        }

        // Coalesced background AudioManager reader for initial sync + hardware volume keys
        scope.launch {
            refreshVolumeOnIo(force = true)
            for (@Suppress("UNUSED_VARIABLE") ignored in readChannel) {
                if (SystemClock.elapsedRealtime() - lastUserWriteElapsedMs >= ECHO_GUARD_MS) {
                    refreshVolumeOnIo(force = false)
                }
            }
        }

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
        lastUserWriteElapsedMs = SystemClock.elapsedRealtime()
        pendingWrites?.trySend(clamped)
    }

    fun stop() {
        if (!isStarted) return
        isStarted = false
        runCatching { appContext.contentResolver.unregisterContentObserver(volumeObserver) }
        runCatching { appContext.unregisterReceiver(volumeReceiver) }
        pendingWrites?.close()
        pendingReads?.close()
        pendingWrites = null
        pendingReads = null
        ioScope?.cancel()
        ioScope = null
    }

    private fun requestAsyncRefresh() {
        if (!isStarted) return
        pendingReads?.trySend(Unit)
    }

    private fun refreshVolumeOnIo(force: Boolean) {
        val manager = audioManager ?: return
        runCatching {
            val max = manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            cachedMaxVolume = max
            val current = manager.getStreamVolume(AudioManager.STREAM_MUSIC).coerceIn(0, max)
            if (force || current != lastAppliedIndex) {
                lastAppliedIndex = current
                _volumeFraction.value = current.toFloat() / max.toFloat()
            }
        }
    }

    private fun applyVolumeOnIo(clampedFraction: Float) {
        val manager = audioManager ?: return
        runCatching {
            val max = cachedMaxVolume.coerceAtLeast(1)
            val targetIndex = (clampedFraction * max).roundToInt().coerceIn(0, max)
            if (targetIndex != lastAppliedIndex) {
                val current = manager.getStreamVolume(AudioManager.STREAM_MUSIC)
                if (targetIndex != current) {
                    manager.setStreamVolume(AudioManager.STREAM_MUSIC, targetIndex, 0)
                }
                lastAppliedIndex = targetIndex
            }
        }
    }

    companion object {
        private const val VOLUME_CHANGED_ACTION = "android.media.VOLUME_CHANGED_ACTION"
        private const val EXTRA_VOLUME_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE"
        private const val DEFAULT_VOLUME_FRACTION = 0.7f
        private const val DEFAULT_MAX_VOLUME = 15
        private const val WRITE_THROTTLE_MS = 36L
        private const val ECHO_GUARD_MS = 220L
    }
}
