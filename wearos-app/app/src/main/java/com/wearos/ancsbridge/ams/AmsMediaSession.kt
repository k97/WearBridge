package com.wearos.ancsbridge.ams

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.DeviceInfo
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.wearos.ancsbridge.AncsApplication
import com.wearos.ancsbridge.R

/**
 * Exposes the iPhone's playback (from AMS) as a local Media3 session, so the watch's
 * system media controls show the track and drive play/pause/next/previous/volume.
 *
 * It has to be a Media3 session, not a platform MediaSession: Wear OS media controls
 * only enable volume for a remote session when it is Media3 and its player offers the
 * device-volume commands. A platform session with a VolumeProvider is reported as
 * "remote media session that doesn't support volume adjustment".
 */
@OptIn(UnstableApi::class)
class AmsMediaSession(
    private val context: Context,
    private val sendCommand: (Int) -> Unit
) {
    companion object {
        private const val TAG = "AmsMediaSession"
        const val NOTIFICATION_ID = 998
        private const val VOLUME_STEPS = 16 // iPhone volume has 16 steps

        // After a command from the watch, the iPhone needs a moment to report the new
        // state. Until then keep showing what the user asked for, not the stale report.
        private const val SETTLE_MS = 2_000L

        // The real queue lives on the iPhone. A previous/current/next placeholder
        // playlist is what makes Media3 accept "next" and "previous" at all.
        private const val INDEX_PREVIOUS = 0
        private const val INDEX_CURRENT = 1
        private const val INDEX_NEXT = 2
    }

    private val notificationManager = context.getSystemService(NotificationManager::class.java)

    /** Extra buttons offered to the watch's media controls, beyond transport and volume. */
    private data class ExtraAction(val action: String, val label: String, val iconRes: Int, val amsCommand: Int) {
        val sessionCommand = SessionCommand(action, Bundle.EMPTY)
        val button: CommandButton = CommandButton.Builder()
            .setDisplayName(label)
            .setIconResId(iconRes)
            .setSessionCommand(sessionCommand)
            .build()
    }

    private val extraActions = listOf(
        ExtraAction("wearbridge.LIKE", "Like", R.drawable.ic_thumb_up, AmsConstants.CMD_LIKE_TRACK),
        ExtraAction("wearbridge.DISLIKE", "Dislike", R.drawable.ic_thumb_down, AmsConstants.CMD_DISLIKE_TRACK),
        ExtraAction("wearbridge.BOOKMARK", "Save", R.drawable.ic_bookmark, AmsConstants.CMD_BOOKMARK_TRACK)
    )

    // Only the actions the app playing on the iPhone advertises. The iPhone accepts the
    // others too but the app ignores them (seen with YouTube Music), which would leave
    // buttons on the watch that do nothing.
    private var offeredActions: List<ExtraAction> = emptyList()

    private val sessionCallback = object : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                .apply { extraActions.forEach { add(it.sessionCommand) } }
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(commands)
                .setCustomLayout(offeredActions.map { it.button })
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            val extra = extraActions.firstOrNull { it.action == customCommand.customAction }
                ?: return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_NOT_SUPPORTED))
            Log.i(TAG, "Custom action ${extra.action} -> AMS command ${extra.amsCommand}")
            sendCommand(extra.amsCommand)
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }
    }
    private var player: AmsPlayer? = null
    private var session: MediaSession? = null

    /** Must be called on the main thread. */
    fun update(state: AmsState?) {
        // Nothing to control: AMS is gone, or no track is loaded on the iPhone.
        if (state == null || (state.title.isBlank() && !state.isPlaying)) {
            release()
            return
        }

        val player = player ?: AmsPlayer().also { player = it }
        player.setAmsState(state)

        val session = session ?: MediaSession.Builder(context, player)
            .setId("WearBridgeAms")
            .setCallback(sessionCallback)
            .build()
            .also {
                session = it
                Log.i(TAG, "Media session created")
            }

        val offered = extraActions.filter { it.amsCommand in state.supportedCommands }
        if (offered != offeredActions) {
            offeredActions = offered
            session.setCustomLayout(offered.map { it.button })
            Log.i(TAG, "Extra actions offered: ${offered.map { it.label }}")
        }

        val notification = Notification.Builder(context, AncsApplication.CHANNEL_MEDIA)
            .setSmallIcon(R.drawable.ic_music)
            .setContentTitle(displayTitle(state))
            .setContentText(state.artist.ifBlank { state.playerName })
            .setStyle(Notification.MediaStyle().setMediaSession(session.platformToken))
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setOngoing(state.isPlaying)
            .build()
        notificationManager.notify(NOTIFICATION_ID, notification)
    }

    fun release() {
        val current = session ?: return
        session = null
        current.release()
        player?.release()
        player = null
        offeredActions = emptyList()
        notificationManager.cancel(NOTIFICATION_ID)
        Log.i(TAG, "Media session released")
    }

    private fun displayTitle(state: AmsState): String =
        state.title.ifBlank { state.playerName.ifBlank { "iPhone" } }

    /** A Player with no audio of its own: state comes from AMS, commands go back to it. */
    private inner class AmsPlayer : SimpleBasePlayer(Looper.getMainLooper()) {

        private var ams = AmsState()

        // What the user last asked for from the watch, shown until the iPhone confirms
        private var pendingPlayWhenReady: Boolean? = null
        private var pendingPlayAt = 0L
        private var localVolume = 0
        private var localVolumeAt = 0L

        fun setAmsState(state: AmsState) {
            ams = state
            invalidateState()
        }

        override fun getState(): State {
            val now = SystemClock.elapsedRealtime()

            val playing = pendingPlayWhenReady
                ?.takeIf { now - pendingPlayAt < SETTLE_MS }
                ?: ams.isPlaying

            if (now - localVolumeAt >= SETTLE_MS && ams.volume >= 0f) {
                localVolume = Math.round(ams.volume * VOLUME_STEPS)
            }

            val metadata = MediaMetadata.Builder()
                .setTitle(displayTitle(ams))
                .setArtist(ams.artist)
                .setAlbumTitle(ams.album)
                .build()
            val current = MediaItemData.Builder("current")
                .setMediaItem(MediaItem.Builder().setMediaId("current").setMediaMetadata(metadata).build())
                .setMediaMetadata(metadata)
                .apply { if (ams.durationSec > 0f) setDurationUs((ams.durationSec * 1_000_000).toLong()) }
                .build()
            val playlist = listOf(MediaItemData.Builder("previous").build(), current, MediaItemData.Builder("next").build())

            // elapsedSec was reported at elapsedAt; advance it to "now" while playing
            val reportedMs = (ams.elapsedSec * 1000).toLong()
            val positionMs = if (ams.isPlaying && ams.elapsedAt > 0L) {
                reportedMs + ((now - ams.elapsedAt) * ams.playbackRate.coerceAtLeast(0f)).toLong()
            } else {
                reportedMs
            }

            return State.Builder()
                .setAvailableCommands(
                    Player.Commands.Builder().addAll(
                        Player.COMMAND_PLAY_PAUSE,
                        Player.COMMAND_SEEK_TO_NEXT,
                        Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                        Player.COMMAND_SEEK_TO_PREVIOUS,
                        Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                        Player.COMMAND_GET_CURRENT_MEDIA_ITEM,
                        Player.COMMAND_GET_TIMELINE,
                        Player.COMMAND_GET_METADATA,
                        Player.COMMAND_GET_DEVICE_VOLUME,
                        Player.COMMAND_SET_DEVICE_VOLUME_WITH_FLAGS,
                        Player.COMMAND_ADJUST_DEVICE_VOLUME_WITH_FLAGS
                    ).build()
                )
                .setPlaylist(playlist)
                .setCurrentMediaItemIndex(INDEX_CURRENT)
                .setContentPositionMs(
                    if (playing) PositionSupplier.getExtrapolating(positionMs, 1f)
                    else PositionSupplier.getConstant(positionMs)
                )
                .setPlaybackState(Player.STATE_READY)
                .setPlayWhenReady(playing, Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE)
                .setDeviceInfo(
                    DeviceInfo.Builder(DeviceInfo.PLAYBACK_TYPE_REMOTE)
                        .setMinVolume(0)
                        .setMaxVolume(VOLUME_STEPS)
                        .build()
                )
                .setDeviceVolume(localVolume.coerceIn(0, VOLUME_STEPS))
                .build()
        }

        override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
            sendCommand(if (playWhenReady) AmsConstants.CMD_PLAY else AmsConstants.CMD_PAUSE)
            pendingPlayWhenReady = playWhenReady
            pendingPlayAt = SystemClock.elapsedRealtime()
            return Futures.immediateVoidFuture()
        }

        override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> {
            when (mediaItemIndex) {
                INDEX_NEXT -> sendCommand(AmsConstants.CMD_NEXT_TRACK)
                // "Previous" late in a track is a seek to the start of the current item;
                // the iPhone applies that same rule itself when sent the previous command.
                INDEX_PREVIOUS, INDEX_CURRENT -> sendCommand(AmsConstants.CMD_PREVIOUS_TRACK)
            }
            return Futures.immediateVoidFuture()
        }

        override fun handleSetDeviceVolume(deviceVolume: Int, flags: Int): ListenableFuture<*> {
            stepVolume(deviceVolume.coerceIn(0, VOLUME_STEPS) - localVolume)
            return Futures.immediateVoidFuture()
        }

        override fun handleIncreaseDeviceVolume(flags: Int): ListenableFuture<*> {
            stepVolume(1)
            return Futures.immediateVoidFuture()
        }

        override fun handleDecreaseDeviceVolume(flags: Int): ListenableFuture<*> {
            stepVolume(-1)
            return Futures.immediateVoidFuture()
        }

        // Wear OS media controls unmute the device before changing its volume. AMS has
        // no mute command, so this is a no-op — but it must exist: SimpleBasePlayer
        // throws (crashing the app) for any advertised command without a handler.
        override fun handleSetDeviceMuted(muted: Boolean, flags: Int): ListenableFuture<*> =
            Futures.immediateVoidFuture()

        /** AMS only has step up/down commands, so a target volume becomes N steps. */
        private fun stepVolume(steps: Int) {
            val target = (localVolume + steps).coerceIn(0, VOLUME_STEPS)
            val delta = target - localVolume
            if (delta == 0) return
            val command = if (delta > 0) AmsConstants.CMD_VOLUME_UP else AmsConstants.CMD_VOLUME_DOWN
            repeat(kotlin.math.abs(delta)) { sendCommand(command) }
            localVolume = target
            localVolumeAt = SystemClock.elapsedRealtime()
        }
    }
}
