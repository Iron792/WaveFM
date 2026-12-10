package com.ironic7.wavefm.audio

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.ironic7.wavefm.data.IndianStates
import com.ironic7.wavefm.data.StationRepository
import com.ironic7.wavefm.model.FmBandConfig
import com.ironic7.wavefm.model.PlaybackState
import com.ironic7.wavefm.model.RadioControllerState
import com.ironic7.wavefm.model.RadioMode
import com.ironic7.wavefm.model.RadioStation
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.ProtocolException
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

/**
 * Unified playback controller delegating transparently between Online Media3 streaming
 * and Offline wired-headset FM hardware tuning.
 */
interface RadioController {
    val state: StateFlow<RadioControllerState>

    fun connect()
    fun switchMode(mode: RadioMode)
    fun selectStation(station: RadioStation, autoPlay: Boolean = true)
    fun syncWithActiveRegion(region: String, queue: List<RadioStation>)
    fun scrubFrequency(frequencyMhz: Float)
    fun commitFrequency(frequencyMhz: Float)
    fun stepFrequency(deltaSteps: Int)
    fun togglePlayPause()
    fun play()
    fun pause()
    fun previousOrSeekDown()
    fun nextOrSeekUp()
    fun playRandomStation()
    fun setStreamVolume(volume: Float)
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
    private var pendingPreparedStation: RadioStation? = null
    private var streamPreflightJob: Job? = null
    private var isPlaybackIntended: Boolean = false
    private val failedStationIdsInCycle = LinkedHashSet<String>()
    private val verifiedStreamTimestamps = ConcurrentHashMap<String, Long>()
    private val deadStreamTimestamps = ConcurrentHashMap<String, Long>()
    private var isReleased = false
    private var isNoisyReceiverRegistered = false
    private var lastOfflineTuneAtMs = 0L
    private var lastMetadataUpdateAtMs = 0L

    private val initialStation = StationRepository.getDefaultStation()

    private val _state = MutableStateFlow(
        RadioControllerState(
            mode = RadioMode.ONLINE,
            playbackState = PlaybackState.STOPPED,
            frequencyMhz = initialStation.frequencyMhz,
            currentStation = initialStation,
            audioQualitySpec = initialStation.bitrateLabel,
            offlineStatus = fmTuner.state.value.status,
        )
    )
    override val state: StateFlow<RadioControllerState> = _state.asStateFlow()

    // Automatically pause playback if wired or Bluetooth headphones disconnect
    private val noisyAudioReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                pause()
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (_state.value.mode != RadioMode.ONLINE) return
            val transitionedStation = mediaItem?.mediaId?.let { StationRepository.findById(it) } ?: return
            val activeRegion = StationRepository.selectedRegion.value
            if (activeRegion != IndianStates.ALL_STATES &&
                !StationRepository.matchesRegion(transitionedStation, activeRegion)
            ) {
                return
            }
            _state.update { current ->
                if (current.currentStation?.id == transitionedStation.id) {
                    current
                } else {
                    current.copy(
                        currentStation = transitionedStation,
                        frequencyMhz = transitionedStation.frequencyMhz,
                        liveMetadataTitle = null,
                        audioQualitySpec = transitionedStation.bitrateLabel,
                        errorMessage = null,
                    )
                }
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (_state.value.mode != RadioMode.ONLINE) return
            val controller = mediaController ?: return
            if (isPlaying) {
                failedStationIdsInCycle.clear()
            }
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
            if (playbackState == Player.STATE_READY && controller.isPlaying) {
                failedStationIdsInCycle.clear()
            }
            _state.update { current ->
                current.copy(
                    playbackState = mapPlayerState(playbackState, controller.isPlaying),
                    errorMessage = if (playbackState == Player.STATE_READY) null else current.errorMessage,
                )
            }
        }

        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
            if (_state.value.mode != RadioMode.ONLINE) return
            val station = _state.value.currentStation
            val stationName = station?.name
            val stationFallbackSubtitle = station?.let { "${it.genre} • ${it.location}" }
            val stationDisplaySubtitle = station?.displaySubtitle

            val candidateTitle = mediaMetadata.title?.toString()?.trim()?.takeIf { it.isNotBlank() }
            val candidateArtist = mediaMetadata.artist?.toString()?.trim()?.takeIf { it.isNotBlank() }

            val resolvedLiveTrack = when {
                candidateTitle != null && !candidateTitle.equals(stationName, ignoreCase = true) -> candidateTitle
                candidateArtist != null &&
                    !candidateArtist.equals(stationFallbackSubtitle, ignoreCase = true) &&
                    !candidateArtist.equals(stationDisplaySubtitle, ignoreCase = true) &&
                    !candidateArtist.equals(stationName, ignoreCase = true) -> candidateArtist
                else -> null
            }

            if (resolvedLiveTrack != null) {
                val currentTitle = _state.value.liveMetadataTitle
                val now = SystemClock.elapsedRealtime()
                if (resolvedLiveTrack != currentTitle &&
                    (currentTitle == null || now - lastMetadataUpdateAtMs >= METADATA_THROTTLE_MS)
                ) {
                    lastMetadataUpdateAtMs = now
                    _state.update { it.copy(liveMetadataTitle = resolvedLiveTrack) }
                }
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            if (_state.value.mode != RadioMode.ONLINE) return
            val spec = extractAudioQualitySpec(tracks, _state.value.currentStation)
            if (spec != null) {
                _state.update { it.copy(audioQualitySpec = spec) }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            if (_state.value.mode != RadioMode.ONLINE) return
            Log.w(TAG, "Online playback error: ${error.errorCodeName}", error)

            val failedStation = _state.value.currentStation
            if (failedStation != null) {
                failedStationIdsInCycle.add(failedStation.id)
                if (isDefinitiveHttpMissingError(error)) {
                    deadStreamTimestamps[failedStation.streamUrl] = SystemClock.elapsedRealtime()
                    verifiedStreamTimestamps.remove(failedStation.streamUrl)
                }
            }

            // Never auto-start playback when the user has paused or has not initiated playback
            if (!isPlaybackIntended) {
                runCatching { mediaController?.pause() }
                _state.update { current ->
                    current.copy(
                        playbackState = PlaybackState.STOPPED,
                        errorMessage = null,
                    )
                }
                return
            }

            advanceToNextOrShowError(failedStation, error)
        }
    }

    init {
        registerNoisyReceiver()
        scope.launch {
            fmTuner.antennaConnectedFlow.collectLatest { connected ->
                fmTuner.onAntennaChanged(connected)
            }
        }
        scope.launch {
            fmTuner.state.collectLatest { fmState ->
                _state.update { current ->
                    if (current.mode == RadioMode.OFFLINE) {
                        val offlineStation = StationRepository.findOfflineFmStation(fmState.frequencyMhz)
                        current.copy(
                            frequencyMhz = fmState.frequencyMhz,
                            currentStation = offlineStation,
                            playbackState = fmState.playbackState,
                            offlineStatus = fmState.status,
                            audioQualitySpec = "FM • Hardware",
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
                    { handleControllerConnected(future) },
                    ContextCompat.getMainExecutor(appContext),
                )
            }.onFailure { throwable ->
                Log.e(TAG, "Failed to initiate MediaController connection", throwable)
                controllerFuture = null
                val hadPendingPlay = pendingOnlinePlayStation != null
                pendingOnlinePlayStation = null
                pendingPreparedStation = null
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
            pendingPreparedStation = null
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

        val queuedPlay = pendingOnlinePlayStation
        if (queuedPlay != null && _state.value.mode == RadioMode.ONLINE) {
            pendingOnlinePlayStation = null
            pendingPreparedStation = null
            startOnlineStreamOnMain(queuedPlay)
            return
        }

        val queuedPrepared = pendingPreparedStation
        if (queuedPrepared != null && _state.value.mode == RadioMode.ONLINE) {
            pendingPreparedStation = null
            prepareStationPausedOnMain(queuedPrepared)
            return
        }

        val activeMediaId = controller.currentMediaItem?.mediaId
        val activeStation = activeMediaId?.let { StationRepository.findById(it) }
        val activeRegion = StationRepository.selectedRegion.value
        if (activeStation != null &&
            (controller.isPlaying || controller.playbackState == Player.STATE_BUFFERING)
        ) {
            if (activeRegion != IndianStates.ALL_STATES &&
                !StationRepository.matchesRegion(activeStation, activeRegion)
            ) {
                syncWithActiveRegion(activeRegion, StationRepository.activeQueue.value)
                return
            }
            val liveSpec = extractAudioQualitySpec(controller.currentTracks, activeStation)
            _state.update { current ->
                current.copy(
                    mode = RadioMode.ONLINE,
                    currentStation = activeStation,
                    frequencyMhz = activeStation.frequencyMhz,
                    audioQualitySpec = liveSpec ?: activeStation.bitrateLabel,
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
                isPlaybackIntended = false
                streamPreflightJob?.cancel()
                streamPreflightJob = null
                pendingOnlinePlayStation = null
                pendingPreparedStation = null
                runCatching { mediaController?.pause() }
                fmTuner.refreshAntennaState()
                val targetFmFreq = if (_state.value.isCurrentStationAm) {
                    98.3f
                } else {
                    _state.value.frequencyMhz
                }
                fmTuner.tune(targetFmFreq)
                val fmState = fmTuner.state.value
                val offlineStation = StationRepository.findOfflineFmStation(fmState.frequencyMhz)
                _state.update { current ->
                    current.copy(
                        mode = RadioMode.OFFLINE,
                        playbackState = fmState.playbackState,
                        frequencyMhz = fmState.frequencyMhz,
                        currentStation = offlineStation,
                        audioQualitySpec = "FM • Hardware",
                        liveMetadataTitle = null,
                        errorMessage = null,
                        offlineStatus = fmState.status,
                    )
                }
            } else {
                fmTuner.pause()
                val queue = StationRepository.activeQueue.value
                val matchedStation = StationRepository.findClosestInQueue(_state.value.frequencyMhz, queue)
                    ?: queue.firstOrNull()
                if (matchedStation != null) {
                    selectStation(matchedStation, autoPlay = false)
                } else {
                    _state.update { current ->
                        current.copy(
                            mode = RadioMode.ONLINE,
                            playbackState = PlaybackState.STOPPED,
                            errorMessage = null,
                        )
                    }
                }
            }
        }
    }

    override fun selectStation(station: RadioStation, autoPlay: Boolean) {
        runOnMain {
            failedStationIdsInCycle.clear()
            if (_state.value.mode == RadioMode.OFFLINE) {
                fmTuner.pause()
            }
            _state.update { current ->
                current.copy(
                    mode = RadioMode.ONLINE,
                    currentStation = station,
                    frequencyMhz = station.frequencyMhz,
                    liveMetadataTitle = null,
                    audioQualitySpec = station.bitrateLabel,
                    errorMessage = null,
                    playbackState = if (autoPlay) PlaybackState.BUFFERING else PlaybackState.STOPPED,
                )
            }
            if (autoPlay) {
                pendingPreparedStation = null
                startOnlineStreamOnMain(station)
            } else {
                pendingOnlinePlayStation = null
                prepareStationPausedOnMain(station)
            }
        }
    }

    override fun syncWithActiveRegion(region: String, queue: List<RadioStation>) {
        runOnMain {
            failedStationIdsInCycle.clear()
            val current = _state.value
            if (current.mode != RadioMode.ONLINE) return@runOnMain

            if (queue.isEmpty()) {
                pendingOnlinePlayStation = null
                pendingPreparedStation = null
                runCatching { mediaController?.pause() }
                _state.update {
                    it.copy(
                        playbackState = PlaybackState.STOPPED,
                        errorMessage = null,
                    )
                }
                return@runOnMain
            }

            val currentStation = current.currentStation
            val isCurrentInQueue = currentStation != null && queue.any { it.id == currentStation.id }
            if (isCurrentInQueue) {
                return@runOnMain
            }

            val target = queue.first()
            val shouldAutoPlay = current.isPlaying || current.isBuffering
            selectStation(target, autoPlay = shouldAutoPlay)
        }
    }

    override fun scrubFrequency(frequencyMhz: Float) {
        runOnMain {
            val current = _state.value
            if (current.isCurrentStationAm) return@runOnMain
            val snapped = FmBandConfig.snapFrequency(frequencyMhz)
            if (snapped == current.frequencyMhz) return@runOnMain
            if (current.mode == RadioMode.OFFLINE) {
                val now = SystemClock.elapsedRealtime()
                if (now - lastOfflineTuneAtMs >= SCRUB_TUNE_THROTTLE_MS) {
                    lastOfflineTuneAtMs = now
                    fmTuner.tune(snapped)
                }
            } else {
                val nearby = StationRepository.findExactOrNearbyInQueue(snapped, toleranceMhz = 0.35f)
                _state.update { latest ->
                    latest.copy(
                        frequencyMhz = snapped,
                        currentStation = nearby ?: latest.currentStation,
                        audioQualitySpec = nearby?.bitrateLabel ?: latest.audioQualitySpec,
                    )
                }
            }
        }
    }

    override fun commitFrequency(frequencyMhz: Float) {
        runOnMain {
            if (_state.value.isCurrentStationAm) return@runOnMain
            val snapped = FmBandConfig.snapFrequency(frequencyMhz)
            if (_state.value.mode == RadioMode.OFFLINE) {
                // Gently snap onto nearby Bhopal FM frequencies (92.7, 93.5, 94.3, 98.3, 103.5, 104.2)
                val nearbyOffline = StationRepository.findOfflineFmStation(snapped, toleranceMhz = 0.12f)
                val finalFreq = if (nearbyOffline != null && nearbyOffline.id.startsWith("bhopal_")) {
                    nearbyOffline.frequencyMhz
                } else {
                    snapped
                }
                fmTuner.tune(finalFreq)
            } else {
                val wasActive = _state.value.isPlaying || _state.value.isBuffering
                val closest = StationRepository.findClosestInQueue(snapped) ?: return@runOnMain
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
                val nearby = StationRepository.findExactOrNearbyInQueue(nextFreq, toleranceMhz = 0.15f)
                val wasActive = _state.value.isPlaying || _state.value.isBuffering
                _state.update { current ->
                    current.copy(
                        frequencyMhz = nextFreq,
                        currentStation = nearby ?: current.currentStation,
                    )
                }
                if (nearby != null && wasActive && mediaController?.currentMediaItem?.mediaId != nearby.id) {
                    failedStationIdsInCycle.clear()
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

            val queue = StationRepository.activeQueue.value
            val currentStation = current.currentStation
            val station = when {
                currentStation != null && (queue.isEmpty() || queue.any { it.id == currentStation.id }) ->
                    currentStation
                else -> StationRepository.findClosestInQueue(current.frequencyMhz, queue)
                    ?: queue.firstOrNull()
                    ?: return@runOnMain
            }
            val controller = mediaController

            if (controller != null &&
                controller.isConnected &&
                controller.currentMediaItem?.mediaId == station.id &&
                controller.playbackState == Player.STATE_READY &&
                current.playbackState != PlaybackState.ERROR
            ) {
                isPlaybackIntended = true
                runCatching {
                    controller.volume = 1f
                    controller.play()
                }.onFailure { throwable ->
                    Log.e(TAG, "Failed to resume online playback", throwable)
                    startOnlineStreamOnMain(station)
                }
            } else {
                failedStationIdsInCycle.clear()
                startOnlineStreamOnMain(station)
            }
        }
    }

    override fun pause() {
        runOnMain {
            if (_state.value.mode == RadioMode.OFFLINE) {
                fmTuner.pause()
            } else {
                isPlaybackIntended = false
                streamPreflightJob?.cancel()
                streamPreflightJob = null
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
                val prev = StationRepository.previousInQueue(current.currentStation?.id)
                    ?: return@runOnMain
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
                val next = StationRepository.nextInQueue(current.currentStation?.id)
                    ?: return@runOnMain
                selectStation(next, autoPlay = current.isPlaying || current.isBuffering)
            }
        }
    }

    override fun playRandomStation() {
        runOnMain {
            val current = _state.value
            if (current.mode == RadioMode.OFFLINE) {
                val randomStep = Random.nextInt(0, FmBandConfig.TOTAL_STEPS + 1)
                fmTuner.tune(FmBandConfig.stepToFrequency(randomStep))
                return@runOnMain
            }

            // Strictly shuffle inside the active regional / category queue
            val queue = StationRepository.activeQueue.value
            if (queue.isEmpty()) return@runOnMain
            val pool = queue.filter { it.id != current.currentStation?.id }.ifEmpty { queue }
            val picked = pool[Random.nextInt(pool.size)]
            selectStation(picked, autoPlay = true)
        }
    }

    override fun setStreamVolume(volume: Float) {
        runOnMain {
            runCatching {
                mediaController?.volume = volume.coerceIn(0f, 1f)
            }
        }
    }

    override fun retryOnlineStream() {
        runOnMain {
            if (_state.value.mode != RadioMode.ONLINE) return@runOnMain
            failedStationIdsInCycle.clear()
            val queue = StationRepository.activeQueue.value
            val currentStation = _state.value.currentStation
            val station = when {
                currentStation != null && (queue.isEmpty() || queue.any { it.id == currentStation.id }) ->
                    currentStation
                else -> queue.firstOrNull() ?: return@runOnMain
            }
            startOnlineStreamOnMain(station)
        }
    }

    override fun release() {
        runOnMain {
            isReleased = true
            isPlaybackIntended = false
            streamPreflightJob?.cancel()
            streamPreflightJob = null
            pendingOnlinePlayStation = null
            pendingPreparedStation = null
            failedStationIdsInCycle.clear()
            unregisterNoisyReceiver()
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

    private fun findNextUntriedInQueue(
        queue: List<RadioStation>,
        currentStationId: String?,
    ): RadioStation? {
        if (queue.isEmpty()) return null
        val startIndex = if (currentStationId != null) {
            queue.indexOfFirst { it.id == currentStationId }
        } else {
            -1
        }
        val size = queue.size
        for (offset in 1..size) {
            val idx = if (startIndex >= 0) (startIndex + offset) % size else (offset - 1) % size
            val candidate = queue[idx]
            if (candidate.id !in failedStationIdsInCycle) {
                return candidate
            }
        }
        return null
    }

    private fun prepareStationPausedOnMain(station: RadioStation) {
        isPlaybackIntended = false
        streamPreflightJob?.cancel()
        streamPreflightJob = null
        val controller = mediaController
        if (controller == null || !controller.isConnected) {
            pendingPreparedStation = station
            connect()
            return
        }
        val mediaItem = WaveFmPlaybackService.buildStationMediaItem(station)
        runCatching {
            // Set metadata/item without opening a live network socket until the user presses Play
            controller.pause()
            controller.setMediaItem(mediaItem)
        }
    }

    private fun startOnlineStreamOnMain(station: RadioStation, clearError: Boolean = true) {
        isPlaybackIntended = true
        streamPreflightJob?.cancel()
        streamPreflightJob = null

        _state.update {
            it.copy(
                currentStation = station,
                frequencyMhz = station.frequencyMhz,
                audioQualitySpec = station.bitrateLabel,
                playbackState = PlaybackState.BUFFERING,
                errorMessage = if (clearError) null else it.errorMessage,
            )
        }

        val controller = mediaController
        if (controller == null || !controller.isConnected) {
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

        val now = SystemClock.elapsedRealtime()
        val deadAt = deadStreamTimestamps[station.streamUrl]
        if (deadAt != null && now - deadAt < DEAD_STREAM_TTL_MS) {
            failedStationIdsInCycle.add(station.id)
            advanceToNextOrShowError(station, error = null)
            return
        }

        val verifiedAt = verifiedStreamTimestamps[station.streamUrl]
        if (verifiedAt != null && now - verifiedAt < VERIFIED_STREAM_TTL_MS) {
            dispatchMediaItemToPlayer(controller, station)
            return
        }

        // Fast non-blocking HTTP pre-flight check catches HTTP 404/410 BEFORE ExoPlayer opens the URL
        streamPreflightJob = scope.launch {
            val isMissing = withContext(Dispatchers.IO) {
                isStreamEndpointMissing(station.streamUrl)
            }
            if (isReleased || !isPlaybackIntended || _state.value.mode != RadioMode.ONLINE) {
                return@launch
            }
            if (_state.value.currentStation?.id != station.id) {
                return@launch
            }
            if (isMissing) {
                deadStreamTimestamps[station.streamUrl] = SystemClock.elapsedRealtime()
                verifiedStreamTimestamps.remove(station.streamUrl)
                failedStationIdsInCycle.add(station.id)
                advanceToNextOrShowError(station, error = null)
                return@launch
            }

            verifiedStreamTimestamps[station.streamUrl] = SystemClock.elapsedRealtime()
            val activeController = mediaController
            if (activeController != null && activeController.isConnected) {
                dispatchMediaItemToPlayer(activeController, station)
            } else {
                pendingOnlinePlayStation = station
                connect()
            }
        }
    }

    private fun dispatchMediaItemToPlayer(controller: MediaController, station: RadioStation) {
        val mediaItem = WaveFmPlaybackService.buildStationMediaItem(station)
        runCatching {
            controller.volume = 1f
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

    private fun advanceToNextOrShowError(
        failedStation: RadioStation?,
        error: PlaybackException?,
    ) {
        val queue = StationRepository.activeQueue.value
        val nextCandidate = findNextUntriedInQueue(queue, failedStation?.id)
        if (nextCandidate != null && nextCandidate.id != failedStation?.id) {
            _state.update { current ->
                current.copy(
                    errorMessage = "Station offline — tuning next in queue",
                    errorEventId = current.errorEventId + 1L,
                )
            }
            startOnlineStreamOnMain(nextCandidate, clearError = false)
            return
        }

        // All stations in the active queue failed — stop gracefully and NEVER jump to another region
        isPlaybackIntended = false
        val activeRegion = StationRepository.selectedRegion.value
        val finalMessage = if (activeRegion != IndianStates.ALL_STATES) {
            "No reachable stations in $activeRegion"
        } else {
            error?.let(::mapPlaybackError) ?: "Station temporarily offline"
        }
        runCatching { mediaController?.pause() }
        _state.update { current ->
            current.copy(
                playbackState = PlaybackState.ERROR,
                errorMessage = finalMessage,
                errorEventId = current.errorEventId + 1L,
            )
        }
    }

    private fun isDefinitiveHttpMissingError(error: PlaybackException): Boolean {
        var cause: Throwable? = error.cause
        var depth = 0
        while (cause != null && depth < 6) {
            if (cause is HttpDataSource.InvalidResponseCodeException) {
                return cause.responseCode == 404 || cause.responseCode == 410
            }
            cause = cause.cause
            depth++
        }
        return false
    }

    /**
     * Returns true ONLY when the remote stream endpoint explicitly returns HTTP 404 or 410.
     * Shoutcast `ICY 200 OK` (ProtocolException) and timeouts return false so ExoPlayer can still attempt playback.
     */
    private fun isStreamEndpointMissing(streamUrl: String): Boolean {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(streamUrl).openConnection() as? HttpURLConnection)?.apply {
                requestMethod = "GET"
                connectTimeout = PREFLIGHT_CONNECT_TIMEOUT_MS
                readTimeout = PREFLIGHT_READ_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 WaveFM/1.0",
                )
                setRequestProperty("Range", "bytes=0-0")
            } ?: return false
            val code = connection.responseCode
            code == HttpURLConnection.HTTP_NOT_FOUND || code == HttpURLConnection.HTTP_GONE
        } catch (_: ProtocolException) {
            // Shoutcast servers often reply with "ICY 200 OK", which ExoPlayer parses natively
            false
        } catch (_: Throwable) {
            false
        } finally {
            connection?.disconnect()
        }
    }

    private fun extractAudioQualitySpec(tracks: Tracks, station: RadioStation?): String? {
        for (group in tracks.groups) {
            if (group.type == C.TRACK_TYPE_AUDIO && group.isSelected) {
                for (i in 0 until group.length) {
                    if (group.isTrackSelected(i)) {
                        val format = group.getTrackFormat(i)
                        val formatted = formatTrackSpec(format)
                        if (formatted != null) return formatted
                    }
                }
            }
        }
        return station?.bitrateLabel
    }

    @OptIn(UnstableApi::class)
    private fun formatTrackSpec(format: Format): String? {
        val rawCodecs = format.codecs
        val codec = when {
            format.sampleMimeType == MimeTypes.AUDIO_AAC ||
                rawCodecs?.contains("mp4a", ignoreCase = true) == true -> "AAC"
            format.sampleMimeType == MimeTypes.AUDIO_MPEG -> "MP3"
            format.sampleMimeType == MimeTypes.AUDIO_OPUS -> "OPUS"
            format.sampleMimeType == MimeTypes.AUDIO_VORBIS -> "OGG"
            format.sampleMimeType == MimeTypes.AUDIO_FLAC -> "FLAC"
            !rawCodecs.isNullOrBlank() -> rawCodecs.substringBefore('.').uppercase(Locale.US)
            else -> null
        }

        val rawBitrate = when {
            format.bitrate > 0 -> format.bitrate
            format.averageBitrate > 0 -> format.averageBitrate
            else -> Format.NO_VALUE
        }
        val bitrateStr = if (rawBitrate > 0) "${rawBitrate / 1000} kb/s" else null

        val sampleRateStr = if (format.sampleRate > 0) {
            val khz = format.sampleRate / 1000.0
            if (khz % 1.0 == 0.0) {
                String.format(Locale.US, "%.0f kHz", khz)
            } else {
                String.format(Locale.US, "%.1f kHz", khz)
            }
        } else {
            null
        }

        val parts = listOfNotNull(codec, bitrateStr, sampleRateStr)
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" • ")
    }

    private fun registerNoisyReceiver() {
        if (isNoisyReceiverRegistered) return
        runCatching {
            ContextCompat.registerReceiver(
                appContext,
                noisyAudioReceiver,
                IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            isNoisyReceiverRegistered = true
        }
    }

    private fun unregisterNoisyReceiver() {
        if (!isNoisyReceiverRegistered) return
        runCatching { appContext.unregisterReceiver(noisyAudioReceiver) }
        isNoisyReceiverRegistered = false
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

    private fun mapPlaybackError(error: PlaybackException): String = "Station temporarily offline"

    companion object {
        private const val TAG = "UnifiedRadioController"
        private const val SCRUB_TUNE_THROTTLE_MS = 32L
        private const val METADATA_THROTTLE_MS = 400L
        private const val PREFLIGHT_CONNECT_TIMEOUT_MS = 2_500
        private const val PREFLIGHT_READ_TIMEOUT_MS = 2_500
        private const val VERIFIED_STREAM_TTL_MS = 5L * 60L * 1000L
        private const val DEAD_STREAM_TTL_MS = 2L * 60L * 1000L
    }
}
