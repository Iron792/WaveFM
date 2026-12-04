package com.ironic7.wavefm.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import com.ironic7.wavefm.model.FmBandConfig
import com.ironic7.wavefm.model.FmStatusReason
import com.ironic7.wavefm.model.OfflineHardwareStatus
import com.ironic7.wavefm.model.PlaybackState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

@Immutable
data class FmHardwareState(
    val frequencyMhz: Float = 98.3f,
    val playbackState: PlaybackState = PlaybackState.STOPPED,
    val status: OfflineHardwareStatus = OfflineHardwareStatus(),
)

/**
 * Hardware abstraction for local over-the-air FM receiver chips using a 3.5mm wired
 * headset cable as the RF antenna.
 */
interface FmHardwareTuner {
    val state: StateFlow<FmHardwareState>

    fun isHardwareSupported(): Boolean
    fun tune(frequencyMhz: Float)
    fun play()
    fun pause()
    fun seekUp()
    fun seekDown()
    fun release()
}

/**
 * Observes wired 3.5mm headset / earphone plug state via ACTION_HEADSET_PLUG
 * and AudioManager output devices to detect an FM antenna cable.
 */
class HeadsetAntennaMonitor(private val context: Context) {

    private val _isWiredHeadsetConnected = MutableStateFlow(queryInitialWiredHeadsetState())
    val isWiredHeadsetConnected: StateFlow<Boolean> = _isWiredHeadsetConnected.asStateFlow()

    private var isRegistered = false

    private val headsetPlugReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            runCatching {
                if (intent?.action == Intent.ACTION_HEADSET_PLUG) {
                    val plugState = intent.getIntExtra("state", 0)
                    _isWiredHeadsetConnected.value = (plugState == 1) || queryInitialWiredHeadsetState()
                }
            }.onFailure { throwable ->
                Log.w(TAG, "Error processing ACTION_HEADSET_PLUG broadcast", throwable)
            }
        }
    }

    fun start() {
        if (isRegistered) return
        runCatching {
            val filter = IntentFilter(Intent.ACTION_HEADSET_PLUG)
            ContextCompat.registerReceiver(
                context,
                headsetPlugReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED,
            )
            isRegistered = true
            _isWiredHeadsetConnected.value = queryInitialWiredHeadsetState()
        }.onFailure { throwable ->
            Log.w(TAG, "Unable to register headset plug receiver", throwable)
        }
    }

    fun stop() {
        if (!isRegistered) return
        runCatching { context.unregisterReceiver(headsetPlugReceiver) }
        isRegistered = false
    }

    private fun queryInitialWiredHeadsetState(): Boolean {
        return runCatching {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                ?: return false
            val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            outputs.any { device ->
                device.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                    device.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES
            }
        }.getOrDefault(false)
    }

    companion object {
        private const val TAG = "HeadsetAntennaMonitor"
    }
}

/**
 * Safe fallback implementation of [FmHardwareTuner].
 *
 * Wraps all hardware and headset checks in try/catch so devices without an FM receiver
 * chip or without wired headphones plugged in fall back cleanly with UI status messaging.
 */
class FallbackFmHardwareTuner(
    context: Context,
) : FmHardwareTuner {

    private val appContext = context.applicationContext
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val antennaMonitor = HeadsetAntennaMonitor(appContext)
    @Volatile
    private var nativeChipDetected: Boolean = false

    private val _state = MutableStateFlow(
        FmHardwareState(
            frequencyMhz = 98.3f,
            playbackState = PlaybackState.STOPPED,
            status = buildStatus(antennaConnected = antennaMonitor.isWiredHeadsetConnected.value),
        )
    )
    override val state: StateFlow<FmHardwareState> = _state.asStateFlow()

    init {
        antennaMonitor.start()
        syncAntennaState()
        // Offload filesystem hardware probe to Dispatchers.IO for zero main-thread I/O on cold start
        ioScope.launch {
            nativeChipDetected = detectNativeFmChip()
            syncAntennaState()
        }
    }

    fun refreshAntennaState() {
        syncAntennaState()
    }

    val antennaConnectedFlow: StateFlow<Boolean>
        get() = antennaMonitor.isWiredHeadsetConnected

    override fun isHardwareSupported(): Boolean = nativeChipDetected

    override fun tune(frequencyMhz: Float) {
        try {
            val snapped = FmBandConfig.snapFrequency(frequencyMhz)
            val antennaPlugged = antennaMonitor.isWiredHeadsetConnected.value
            _state.update { current ->
                val updatedStatus = buildStatus(antennaPlugged)
                val nextPlayback = if (updatedStatus.reason == FmStatusReason.READY) {
                    current.playbackState
                } else {
                    PlaybackState.STOPPED
                }
                current.copy(
                    frequencyMhz = snapped,
                    playbackState = nextPlayback,
                    status = updatedStatus,
                )
            }
        } catch (e: Throwable) {
            Log.w(TAG, "FM hardware tune failed; falling back gracefully", e)
            emitHardwareUnavailable()
        }
    }

    override fun play() {
        try {
            val antennaPlugged = antennaMonitor.isWiredHeadsetConnected.value
            val updatedStatus = buildStatus(antennaPlugged)
            _state.update { current ->
                current.copy(
                    playbackState = if (updatedStatus.reason == FmStatusReason.READY) {
                        PlaybackState.PLAYING
                    } else {
                        PlaybackState.STOPPED
                    },
                    status = updatedStatus,
                )
            }
        } catch (e: Throwable) {
            Log.w(TAG, "FM hardware play failed; falling back gracefully", e)
            emitHardwareUnavailable()
        }
    }

    override fun pause() {
        try {
            val antennaPlugged = antennaMonitor.isWiredHeadsetConnected.value
            _state.update { current ->
                current.copy(
                    playbackState = PlaybackState.PAUSED,
                    status = buildStatus(antennaPlugged),
                )
            }
        } catch (e: Throwable) {
            Log.w(TAG, "FM hardware pause failed", e)
            emitHardwareUnavailable()
        }
    }

    override fun seekUp() {
        try {
            val currentStep = FmBandConfig.frequencyToStep(_state.value.frequencyMhz)
            val nextStep = if (currentStep + 2 > FmBandConfig.TOTAL_STEPS) 0 else currentStep + 2
            tune(FmBandConfig.stepToFrequency(nextStep))
        } catch (e: Throwable) {
            Log.w(TAG, "FM hardware seekUp failed", e)
            emitHardwareUnavailable()
        }
    }

    override fun seekDown() {
        try {
            val currentStep = FmBandConfig.frequencyToStep(_state.value.frequencyMhz)
            val prevStep = if (currentStep - 2 < 0) FmBandConfig.TOTAL_STEPS else currentStep - 2
            tune(FmBandConfig.stepToFrequency(prevStep))
        } catch (e: Throwable) {
            Log.w(TAG, "FM hardware seekDown failed", e)
            emitHardwareUnavailable()
        }
    }

    override fun release() {
        runCatching { antennaMonitor.stop() }
        ioScope.cancel()
    }

    fun onAntennaChanged(connected: Boolean) {
        try {
            _state.update { current ->
                val status = buildStatus(connected)
                current.copy(
                    playbackState = if (!connected && current.playbackState == PlaybackState.PLAYING) {
                        PlaybackState.STOPPED
                    } else {
                        current.playbackState
                    },
                    status = status,
                )
            }
        } catch (e: Throwable) {
            Log.w(TAG, "Error updating FM antenna status", e)
            emitHardwareUnavailable()
        }
    }

    private fun syncAntennaState() {
        onAntennaChanged(antennaMonitor.isWiredHeadsetConnected.value)
    }

    private fun emitHardwareUnavailable() {
        _state.update { current ->
            current.copy(
                playbackState = PlaybackState.STOPPED,
                status = OfflineHardwareStatus(
                    isHardwareSupported = false,
                    isHeadsetAntennaConnected = antennaMonitor.isWiredHeadsetConnected.value,
                    signalStrengthPercent = 0,
                    reason = FmStatusReason.HARDWARE_UNSUPPORTED,
                ),
            )
        }
    }

    private fun buildStatus(antennaConnected: Boolean): OfflineHardwareStatus {
        val reason = when {
            !antennaConnected -> FmStatusReason.ANTENNA_REQUIRED
            !nativeChipDetected -> FmStatusReason.HARDWARE_UNSUPPORTED
            else -> FmStatusReason.READY
        }
        return OfflineHardwareStatus(
            isHardwareSupported = nativeChipDetected,
            isHeadsetAntennaConnected = antennaConnected,
            signalStrengthPercent = if (reason == FmStatusReason.READY) 78 else 0,
            reason = reason,
        )
    }

    private fun detectNativeFmChip(): Boolean {
        val radioDeviceNodes = listOf("/dev/radio0", "/dev/fm", "/dev/fmradio")
        return radioDeviceNodes.any { path ->
            runCatching { File(path).exists() && File(path).canRead() }.getOrDefault(false)
        }
    }

    companion object {
        private const val TAG = "FallbackFmHardwareTuner"
    }
}
