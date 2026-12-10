package com.ironic7.wavefm.audio

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Metadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.metadata.icy.IcyInfo
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.ironic7.wavefm.MainActivity
import com.ironic7.wavefm.R
import com.ironic7.wavefm.data.StationRepository
import com.ironic7.wavefm.data.WaveFmPreferencesRepository
import com.ironic7.wavefm.model.RadioStation
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Upgraded Media3 MediaSessionService with:
 * - Full Previous / Play-Pause / Next station transport controls via ForwardingPlayer
 * - Custom Favorite (Heart) CommandButton in the notification via setCustomLayout
 * - Rich dynamically generated genre-tinted square Canvas artwork for colorful notifications
 * - Live ICY stream title metadata mirrored to the notification subtitle in real time
 * - Audio focus + ACTION_AUDIO_BECOMING_NOISY headset disconnect auto-pause
 */
class WaveFmPlaybackService : MediaSessionService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var preferencesRepository: WaveFmPreferencesRepository

    private var exoPlayer: ExoPlayer? = null
    private var mediaSession: MediaSession? = null
    private var favoriteStationIds: Set<String> = StationRepository.defaultFavoriteIds
    private var lastAppliedIcyTitle: String? = null
    private var lastIcyNotificationUpdateAtMs: Long = 0L

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        preferencesRepository = WaveFmPreferencesRepository(applicationContext)

        val defaultProvider = DefaultMediaNotificationProvider.Builder(this)
            .build()
            .apply {
                setSmallIcon(R.drawable.ic_notification_radio)
            }
        setMediaNotificationProvider(SilentUpdateMediaNotificationProvider(defaultProvider))

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val httpDataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 WaveFM/1.0")
            .setDefaultRequestProperties(mapOf("Icy-MetaData" to "1"))
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(10_000)
            .setReadTimeoutMs(15_000)

        val dataSourceFactory = DefaultDataSource.Factory(this, httpDataSourceFactory)
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)

        val hasWakeLockPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.WAKE_LOCK,
        ) == PackageManager.PERMISSION_GRANTED

        val playerBuilder = ExoPlayer.Builder(this)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)

        if (hasWakeLockPermission) {
            playerBuilder.setWakeMode(C.WAKE_MODE_NETWORK)
        }

        val internalPlayer = playerBuilder.build()
        exoPlayer = internalPlayer

        val radioPlayer = WaveFmForwardingPlayer(internalPlayer)

        internalPlayer.addListener(
            object : Player.Listener {
                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    lastAppliedIcyTitle = null
                    updateNotificationFavoriteButton()
                }

                override fun onMetadata(metadata: Metadata) {
                    for (i in 0 until metadata.length()) {
                        val entry = metadata.get(i)
                        if (entry is IcyInfo) {
                            val title = entry.title?.trim()?.takeIf { it.isNotBlank() }
                            if (title != null) {
                                updateLiveNotificationMetadata(title)
                            }
                        }
                    }
                }

                override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
                    val liveTitle = mediaMetadata.title?.toString()?.trim()?.takeIf { it.isNotBlank() }
                    val currentStation = currentActiveStation()
                    if (liveTitle != null && currentStation != null && liveTitle != currentStation.name) {
                        updateLiveNotificationMetadata(liveTitle)
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    Log.w(TAG, "ExoPlayer stream error: ${error.errorCodeName}", error)
                }
            }
        )

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val callback = object : MediaSession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
            ): MediaSession.ConnectionResult {
                val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                    .buildUpon()
                    .add(COMMAND_TOGGLE_FAVORITE)
                    .build()
                val playerCommands = MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS
                    .buildUpon()
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                    .add(Player.COMMAND_SEEK_TO_NEXT)
                    .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                    .build()
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(sessionCommands)
                    .setAvailablePlayerCommands(playerCommands)
                    .setCustomLayout(listOf(buildFavoriteCommandButton(isCurrentStationFavorite())))
                    .build()
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle,
            ): ListenableFuture<SessionResult> {
                if (customCommand.customAction == ACTION_TOGGLE_FAVORITE) {
                    val stationId = exoPlayer?.currentMediaItem?.mediaId
                        ?: StationRepository.activeQueue.value.firstOrNull()?.id
                        ?: StationRepository.getDefaultStation().id
                    serviceScope.launch(Dispatchers.IO) {
                        preferencesRepository.toggleFavoriteStation(stationId)
                    }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                return super.onCustomCommand(session, controller, customCommand, args)
            }
        }

        mediaSession = MediaSession.Builder(this, radioPlayer)
            .setSessionActivity(sessionActivityPendingIntent)
            .setCallback(callback)
            .build()

        // Keep notification favorite heart and active regional queue synced with DataStore preferences
        serviceScope.launch {
            preferencesRepository.preferencesFlow.collectLatest { prefs ->
                favoriteStationIds = prefs.favoriteStationIds
                if (StationRepository.selectedRegion.value != prefs.selectedRegion) {
                    StationRepository.setSelectedRegion(prefs.selectedRegion)
                }
                updateNotificationFavoriteButton()
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = exoPlayer
        if (player == null || !player.playWhenReady || player.playbackState == Player.STATE_ENDED) {
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        serviceScope.cancel()
        runCatching {
            mediaSession?.release()
            exoPlayer?.release()
        }
        mediaSession = null
        exoPlayer = null
        super.onDestroy()
    }

    private fun currentActiveStation(): RadioStation? {
        val mediaId = exoPlayer?.currentMediaItem?.mediaId ?: return null
        return StationRepository.findById(mediaId)
    }

    private fun isCurrentStationFavorite(): Boolean {
        val mediaId = exoPlayer?.currentMediaItem?.mediaId ?: return false
        return mediaId in favoriteStationIds
    }

    private fun updateNotificationFavoriteButton() {
        val session = mediaSession ?: return
        val button = buildFavoriteCommandButton(isCurrentStationFavorite())
        runCatching {
            session.setCustomLayout(listOf(button))
        }
    }

    private fun buildFavoriteCommandButton(isFavorite: Boolean): CommandButton {
        return CommandButton.Builder()
            .setDisplayName(if (isFavorite) "Remove favorite" else "Favorite")
            .setIconResId(if (isFavorite) R.drawable.ic_favorite_filled else R.drawable.ic_favorite_border)
            .setSessionCommand(COMMAND_TOGGLE_FAVORITE)
            .build()
    }

    private fun updateLiveNotificationMetadata(icyTitle: String) {
        if (icyTitle == lastAppliedIcyTitle) return
        val now = SystemClock.elapsedRealtime()
        if (lastAppliedIcyTitle != null && now - lastIcyNotificationUpdateAtMs < ICY_NOTIFICATION_THROTTLE_MS) {
            return
        }
        val player = exoPlayer ?: return
        val currentItem = player.currentMediaItem ?: return
        val station = currentActiveStation() ?: return
        if (icyTitle.equals(station.name, ignoreCase = true)) return

        lastAppliedIcyTitle = icyTitle
        lastIcyNotificationUpdateAtMs = now

        val artworkBytes = StationArtworkGenerator.generateArtworkPngBytes(
            frequencyLabel = station.displayFrequencyNumber,
            genre = station.genre,
            stationName = station.name,
            unitCaption = station.bandBadgeLabel,
        )

        val updatedMetadata = currentItem.mediaMetadata.buildUpon()
            .setTitle(station.name)
            .setArtist(icyTitle)
            .setSubtitle(icyTitle)
            .setStation(station.name)
            .setGenre(station.genre)
            .setArtworkData(artworkBytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
            .build()

        val updatedItem = currentItem.buildUpon()
            .setMediaMetadata(updatedMetadata)
            .build()

        runCatching {
            if (player.mediaItemCount > 0) {
                player.replaceMediaItem(0, updatedItem)
            }
        }
    }

    private fun playStationDirectly(station: RadioStation) {
        val player = exoPlayer ?: return
        lastAppliedIcyTitle = null
        val item = buildStationMediaItem(station)
        runCatching {
            player.setMediaItem(item)
            player.prepare()
            player.play()
        }
    }

    /**
     * Wraps ExoPlayer so Previous/Next station buttons are ALWAYS advertised as available
     * in Android's MediaStyle notification and smoothly jump across stations in StationRepository.
     */
    @UnstableApi
    private inner class WaveFmForwardingPlayer(player: Player) : ForwardingPlayer(player) {

        override fun getAvailableCommands(): Player.Commands {
            return super.getAvailableCommands()
                .buildUpon()
                .add(COMMAND_SEEK_TO_PREVIOUS)
                .add(COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                .add(COMMAND_SEEK_TO_NEXT)
                .add(COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                .add(COMMAND_PLAY_PAUSE)
                .build()
        }

        override fun isCommandAvailable(command: Int): Boolean {
            return when (command) {
                COMMAND_SEEK_TO_PREVIOUS,
                COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                COMMAND_SEEK_TO_NEXT,
                COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                COMMAND_PLAY_PAUSE,
                -> true
                else -> super.isCommandAvailable(command)
            }
        }

        override fun hasPreviousMediaItem(): Boolean =
            StationRepository.activeQueue.value.isNotEmpty()

        override fun hasNextMediaItem(): Boolean =
            StationRepository.activeQueue.value.isNotEmpty()

        override fun seekToPrevious() {
            val active = currentActiveStation()
            val prev = StationRepository.previousInQueue(active?.id) ?: return
            playStationDirectly(prev)
        }

        override fun seekToPreviousMediaItem() {
            seekToPrevious()
        }

        override fun seekToNext() {
            val active = currentActiveStation()
            val next = StationRepository.nextInQueue(active?.id) ?: return
            playStationDirectly(next)
        }

        override fun seekToNextMediaItem() {
            seekToNext()
        }
    }

    @UnstableApi
    private class SilentUpdateMediaNotificationProvider(
        private val delegate: DefaultMediaNotificationProvider,
    ) : MediaNotification.Provider {

        override fun createNotification(
            mediaSession: MediaSession,
            customLayout: ImmutableList<CommandButton>,
            actionFactory: MediaNotification.ActionFactory,
            onNotificationChangedCallback: MediaNotification.Provider.Callback,
        ): MediaNotification {
            val wrappedCallback = MediaNotification.Provider.Callback { updated ->
                markOnlyAlertOnce(updated)
                onNotificationChangedCallback.onNotificationChanged(updated)
            }
            val mediaNotification = delegate.createNotification(
                mediaSession,
                customLayout,
                actionFactory,
                wrappedCallback,
            )
            markOnlyAlertOnce(mediaNotification)
            return mediaNotification
        }

        override fun handleCustomCommand(
            session: MediaSession,
            action: String,
            extras: Bundle,
        ): Boolean = delegate.handleCustomCommand(session, action, extras)

        private fun markOnlyAlertOnce(mediaNotification: MediaNotification) {
            // Equivalent to NotificationCompat.Builder.setOnlyAlertOnce(true)
            mediaNotification.notification.flags =
                mediaNotification.notification.flags or Notification.FLAG_ONLY_ALERT_ONCE
        }
    }

    companion object {
        private const val TAG = "WaveFmPlaybackService"
        private const val ICY_NOTIFICATION_THROTTLE_MS = 1_500L
        const val ACTION_TOGGLE_FAVORITE = "com.ironic7.wavefm.TOGGLE_FAVORITE"
        val COMMAND_TOGGLE_FAVORITE = SessionCommand(ACTION_TOGGLE_FAVORITE, Bundle.EMPTY)

        fun buildStationMediaItem(station: RadioStation): MediaItem {
            val artworkBytes = StationArtworkGenerator.generateArtworkPngBytes(
                frequencyLabel = station.displayFrequencyNumber,
                genre = station.genre,
                stationName = station.name,
                unitCaption = station.bandBadgeLabel,
            )
            val metadata = MediaMetadata.Builder()
                .setTitle(station.name)
                .setArtist(station.displaySubtitle)
                .setSubtitle("${station.displayFrequencyNumber} ${station.displayFrequencyUnit} • ${station.genre}")
                .setStation(station.name)
                .setGenre(station.genre)
                .setArtworkData(artworkBytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
                .build()

            return MediaItem.Builder()
                .setMediaId(station.id)
                .setUri(station.streamUrl)
                .setMediaMetadata(metadata)
                .build()
        }
    }
}
