package com.example.audio

import android.content.ComponentName
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.StationRepository
import com.example.model.FmBandConfig
import com.example.model.PlaybackState
import com.example.model.RadioControllerState
import com.example.model.RadioMode
import com.example.model.RadioStation
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Unified playback controller delegating transparently between Online Media3 streaming
 * and Offline wired-headset FM hardware tuning.
 */
interface RadioController {
    val state: StateFlow<RadioControllerState>

    fun connect()
    fun switchMode(mode: RadioMode)
    fun selectStation(station: RadioStation, autoPlay: Boolean = true)
    fun scrubFrequency(frequencyMhz: Float)
    fun commitFrequency(frequencyMhz: Float)
    fun stepFrequency(deltaSteps: Int)
    fun togglePlayPause()
    fun play()
    fun pause()
    fun previousOrSeekDown()
    fun nextOrSeekUp()
    fun retryOnlineStream()
    fun release()
}

class UnifiedRadioController(
    context: Context,
    private val fmTuner: FallbackFmHardwareTuner = FallbackFmHardwareTuner(context),
) : RadioController {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var pendingOnlinePlayStation: RadioStation? = null
    private var isReleased = false

    private val initialStation = StationRepository.getDefaultStation()

    private val _state = MutableStateFlow(
        RadioControllerState(
            mode = RadioMode.ONLINE,
            playbackState = PlaybackState.STOPPED,
            frequencyMhz = initialStation.frequencyMhz,
            currentStation = initialStation,
            offlineStatus = fmTuner.state.value.status,
        )
    )
    override val state: StateFlow<RadioControllerState> = _state.asStateFlow()

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (_state.value.mode != RadioMode.ONLINE) return
            val controller = mediaController ?: return
            _state.update { current ->
                current.copy(
                    playbackState = mapPlayerState(controller.playbackState, isPlaying),
                    errorMessage = if (isPlaying) null else current.errorMessage,
                )
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (_state.value.mode != RadioMode.ONLINE) return
            val controller = mediaController ?: return
            _state.update { current ->
                current.copy(
                    playbackState = mapPlayerState(playbackState, controller.isPlaying),
                    errorMessage = if (playbackState == Player.STATE_READY) null else current.errorMessage,
                )
            }
        }

        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
            if (_state.value.mode != RadioMode.ONLINE) return
            val streamTitle = mediaMetadata.title?.toString()?.takeIf { it.isNotBlank() }
            val stationName = _state.value.currentStation?.name
            val resolvedTitle = streamTitle?.takeIf { it != stationName }
            _state.update { it.copy(liveMetadataTitle = resolvedTitle) }
        }

        override fun onPlayerError(error: PlaybackException) {
            if (_state.value.mode != RadioMode.ONLINE) return
            Log.w(TAG, "Online playback error: ${error.errorCodeName}", error)
            _state.update { current ->
                current.copy(
                    playbackState = PlaybackState.ERROR,
                    errorMessage = mapPlaybackError(error),
                    errorEventId = current.errorEventId + 1L,
                )
            }
        }
    }

    init {
        scope.launch {
            fmTuner.antennaConnectedFlow.collectLatest { connected ->
                fmTuner.onAntennaChanged(connected)
            }
        }
        scope.launch {
            fmTuner.state.collectLatest { fmState ->
                _state.update { current ->
                    if (current.mode == RadioMode.OFFLINE) {
                        current.copy(
                            frequencyMhz = fmState.frequencyMhz,
                            playbackState = fmState.playbackState,
                            offlineStatus = fmState.status,
                            liveMetadataTitle = null,
                            errorMessage = null,
                        )
                    } else {
                        current.copy(offlineStatus = fmState.status)
                    }
                }
            }
        }
    }

    override fun connect() {
        runOnMain {
            if (isReleased || controllerFuture != null) return@runOnMain
            runCatching {
                val sessionToken = SessionToken(
                    appContext,
                    ComponentName(appContext, WaveFmPlaybackService::class.java),
                )
                val future = MediaController.Builder(appContext, sessionToken).buildAsync()
                controllerFuture = future
                future.addListener(
                    {
                        handleControllerConnected(future)
                    },
                    ContextCompat.getMainExecutor(appContext),
                )
            }.onFailure { throwable ->
                Log.e(TAG, "Failed to initiate MediaController connection", throwable)
                controllerFuture = null
                val hadPendingPlay = pendingOnlinePlayStation != null
                pendingOnlinePlayStation = null
                if (hadPendingPlay && _state.value.mode == RadioMode.ONLINE) {
                    _state.update {
                        it.copy(
                            playbackState = PlaybackState.ERROR,
                            errorMessage = "Station temporarily offline",
                            errorEventId = it.errorEventId + 1L,
                        )
                    }
                }
            }
        }
    }

    private fun handleControllerConnected(future: ListenableFuture<MediaController>) {
        val controller = runCatching { future.get() }.getOrElse { throwable ->
            Log.e(TAG, "MediaController connection failed", throwable)
            controllerFuture = null
            val hadPending = pendingOnlinePlayStation != null
            pendingOnlinePlayStation = null
            if (hadPending && _state.value.mode == RadioMode.ONLINE) {
                _state.update {
                    it.copy(
                        playbackState = PlaybackState.ERROR,
                        errorMessage = "Station temporarily offline",
                        errorEventId = it.errorEventId + 1L,
                    )
                }
            }
            return
        }

        if (isReleased) {
            runCatching { MediaController.releaseFuture(future) }
            return
        }

        mediaController = controller
        controller.addListener(playerListener)

        // Check queued play request first if user tapped Play while controller was connecting
        val queued = pendingOnlinePlayStation
        if (queued != null && _state.value.mode == RadioMode.ONLINE) {
            pendingOnlinePlayStation = null
            startOnlineStreamOnMain(queued)
            return
        }

        // Otherwise sync with any already-running background playback session
        val activeMediaId = controller.currentMediaItem?.mediaId
        val activeStation = activeMediaId?.let { StationRepository.findById(it) }
        if (activeStation != null &&
            (controller.isPlaying || controller.playbackState == Player.STATE_BUFFERING)
        ) {
            _state.update { current ->
                current.copy(
                    mode = RadioMode.ONLINE,
                    currentStation = activeStation,
                    frequencyMhz = activeStation.frequencyMhz,
                    playbackState = mapPlayerState(controller.playbackState, controller.isPlaying),
                    errorMessage = null,
                )
            }
        }
    }

    override fun switchMode(mode: RadioMode) {
        runOnMain {
            if (_state.value.mode == mode) return@runOnMain

            if (mode == RadioMode.OFFLINE) {
                pendingOnlinePlayStation = null
                runCatching { mediaController?.pause() }
                fmTuner.refreshAntennaState()
                fmTuner.tune(_state.value.frequencyMhz)
                val fmState = fmTuner.state.value
                _state.update { current ->
                    current.copy(
                        mode = RadioMode.OFFLINE,
                        playbackState = fmState.playbackState,
                        frequencyMhz = fmState.frequencyMhz,
                        liveMetadataTitle = null,
                        errorMessage = null,
                        offlineStatus = fmState.status,
                    )
                }
            } else {
                fmTuner.pause()
                val matchedStation = StationRepository.findClosestStation(_state.value.frequencyMhz)
                _state.update { current ->
                    current.copy(
                        mode = RadioMode.ONLINE,
                        currentStation = matchedStation,
                        frequencyMhz = matchedStation.frequencyMhz,
                        playbackState = PlaybackState.STOPPED,
                        errorMessage = null,
                    )
                }
            }
        }
    }

    override fun selectStation(station: RadioStation, autoPlay: Boolean) {
        runOnMain {
            if (_state.value.mode == RadioMode.OFFLINE) {
                fmTuner.pause()
            }
            _state.update { current ->
                current.copy(
                    mode = RadioMode.ONLINE,
                    currentStation = station,
                    frequencyMhz = station.frequencyMhz,
                    liveMetadataTitle = null,
                    errorMessage = null,
                    playbackState = if (autoPlay) PlaybackState.BUFFERING else PlaybackState.STOPPED,
                )
            }
            if (autoPlay) {
                startOnlineStreamOnMain(station)
            } else {
                pendingOnlinePlayStation = null
                runCatching { mediaController?.pause() }
            }
        }
    }

    override fun scrubFrequency(frequencyMhz: Float) {
        runOnMain {
            val snapped = FmBandConfig.snapFrequency(frequencyMhz)
            if (_state.value.mode == RadioMode.OFFLINE) {
                fmTuner.tune(snapped)
            } else {
                val nearby = StationRepository.findExactOrNearbyStation(snapped, toleranceMhz = 0.35f)
                _state.update { current ->
                    current.copy(
                        frequencyMhz = snapped,
                        currentStation = nearby ?: current.currentStation,
                    )
                }
            }
        }
    }

    override fun commitFrequency(frequencyMhz: Float) {
        runOnMain {
            val snapped = FmBandConfig.snapFrequency(frequencyMhz)
            if (_state.value.mode == RadioMode.OFFLINE) {
                fmTuner.tune(snapped)
            } else {
                val wasActive = _state.value.isPlaying || _state.value.isBuffering
                val closest = StationRepository.findClosestStation(snapped)
                selectStation(closest, autoPlay = wasActive)
            }
        }
    }

    override fun stepFrequency(deltaSteps: Int) {
        runOnMain {
            val currentStep = FmBandConfig.frequencyToStep(_state.value.frequencyMhz)
            val nextFreq = FmBandConfig.stepToFrequency(currentStep + deltaSteps)
            if (_state.value.mode == RadioMode.OFFLINE) {
                fmTuner.tune(nextFreq)
            } else {
                val nearby = StationRepository.findExactOrNearbyStation(nextFreq, toleranceMhz = 0.15f)
                val wasActive = _state.value.isPlaying || _state.value.isBuffering
                _state.update { current ->
                    current.copy(
                        frequencyMhz = nextFreq,
                        currentStation = nearby ?: current.currentStation,
                    )
                }
                if (nearby != null && wasActive && mediaController?.currentMediaItem?.mediaId != nearby.id) {
                    startOnlineStreamOnMain(nearby)
                }
            }
        }
    }

    override fun togglePlayPause() {
        runOnMain {
            val current = _state.value
            if (current.isPlaying || current.isBuffering) {
                pause()
            } else {
                play()
            }
        }
    }

    override fun play() {
        runOnMain {
            val current = _state.value
            if (current.mode == RadioMode.OFFLINE) {
                fmTuner.play()
                return@runOnMain
            }

            val station = current.currentStation
                ?: StationRepository.findClosestStation(current.frequencyMhz)
            val controller = mediaController

            if (controller != null &&
                controller.isConnected &&
                controller.currentMediaItem?.mediaId == station.id &&
                current.playbackState != PlaybackState.ERROR
            ) {
                runCatching {
                    if (controller.playbackState == Player.STATE_IDLE) {
                        controller.prepare()
                    }
                    controller.play()
                }.onFailure { throwable ->
                    Log.e(TAG, "Failed to resume online playback", throwable)
                    startOnlineStreamOnMain(station)
                }
            } else {
                startOnlineStreamOnMain(station)
            }
        }
    }

    override fun pause() {
        runOnMain {
            if (_state.value.mode == RadioMode.OFFLINE) {
                fmTuner.pause()
            } else {
                pendingOnlinePlayStation = null
                runCatching { mediaController?.pause() }
                _state.update {
                    it.copy(
                        playbackState = PlaybackState.PAUSED,
                        errorMessage = null,
                    )
                }
            }
        }
    }

    override fun previousOrSeekDown() {
        runOnMain {
            val current = _state.value
            if (current.mode == RadioMode.OFFLINE) {
                fmTuner.seekDown()
            } else {
                val prev = StationRepository.previousStation(current.frequencyMhz)
                selectStation(prev, autoPlay = current.isPlaying || current.isBuffering)
            }
        }
    }

    override fun nextOrSeekUp() {
        runOnMain {
            val current = _state.value
            if (current.mode == RadioMode.OFFLINE) {
                fmTuner.seekUp()
            } else {
                val next = StationRepository.nextStation(current.frequencyMhz)
                selectStation(next, autoPlay = current.isPlaying || current.isBuffering)
            }
        }
    }

    override fun retryOnlineStream() {
        runOnMain {
            if (_state.value.mode != RadioMode.ONLINE) return@runOnMain
            val station = _state.value.currentStation ?: StationRepository.getDefaultStation()
            startOnlineStreamOnMain(station)
        }
    }

    override fun release() {
        runOnMain {
            isReleased = true
            pendingOnlinePlayStation = null
            runCatching { mediaController?.removeListener(playerListener) }
            controllerFuture?.let { future ->
                runCatching { MediaController.releaseFuture(future) }
            }
            controllerFuture = null
            mediaController = null
            fmTuner.release()
            scope.cancel()
        }
    }

    private fun startOnlineStreamOnMain(station: RadioStation) {
        _state.update {
            it.copy(
                currentStation = station,
                frequencyMhz = station.frequencyMhz,
                playbackState = PlaybackState.BUFFERING,
                errorMessage = null,
            )
        }

        val controller = mediaController
        if (controller == null || !controller.isConnected) {
            // Queue the play request cleanly until MediaController finishes async connection
            pendingOnlinePlayStation = station
            if (controller != null && !controller.isConnected) {
                runCatching { controller.removeListener(playerListener) }
                mediaController = null
                controllerFuture?.let { runCatching { MediaController.releaseFuture(it) } }
                controllerFuture = null
            }
            connect()
            return
        }

        val metadata = MediaMetadata.Builder()
            .setTitle(station.name)
            .setArtist("${station.frequencyLabel} MHz • ${station.genre}")
            .setStation(station.name)
            .setGenre(station.genre)
            .build()

        val mediaItem = MediaItem.Builder()
            .setMediaId(station.id)
            .setUri(station.streamUrl)
            .setMediaMetadata(metadata)
            .build()

        runCatching {
            controller.setMediaItem(mediaItem)
            controller.prepare()
            controller.play()
        }.onFailure { throwable ->
            Log.e(TAG, "Failed to start online stream for ${station.name}", throwable)
            _state.update {
                it.copy(
                    playbackState = PlaybackState.ERROR,
                    errorMessage = "Station temporarily offline",
                    errorEventId = it.errorEventId + 1L,
                )
            }
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private fun mapPlayerState(playerState: Int, isPlaying: Boolean): PlaybackState = when {
        isPlaying -> PlaybackState.PLAYING
        playerState == Player.STATE_BUFFERING -> PlaybackState.BUFFERING
        playerState == Player.STATE_READY -> PlaybackState.PAUSED
        else -> PlaybackState.STOPPED
    }

    private fun mapPlaybackError(error: PlaybackException): String = when (error.errorCode) {
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        -> "Station temporarily offline"

        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
        -> "Station temporarily offline"

        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        PlaybackException.ERROR_CODE_DECODING_FAILED,
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        -> "Station temporarily offline"

        else -> "Station temporarily offline"
    }

    companion object {
        private const val TAG = "UnifiedRadioController"
    }
}
