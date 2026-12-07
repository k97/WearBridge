package com.wearos.ancsbridge.ams

import android.annotation.SuppressLint
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothStatusCodes
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

/** Snapshot of what the iPhone is playing, as reported by AMS. */
data class AmsState(
    val playerName: String = "",
    val playbackState: Int = AmsConstants.PLAYBACK_PAUSED,
    val playbackRate: Float = 0f,
    val elapsedSec: Float = 0f,
    /** SystemClock.elapsedRealtime() when elapsedSec was reported */
    val elapsedAt: Long = 0L,
    /** 0.0 to 1.0, or -1 if unknown */
    val volume: Float = -1f,
    val artist: String = "",
    val album: String = "",
    val title: String = "",
    val durationSec: Float = 0f,
    val supportedCommands: Set<Int> = emptySet()
) {
    val isPlaying: Boolean get() = playbackState == AmsConstants.PLAYBACK_PLAYING
}

/**
 * GATT client for the Apple Media Service. Shares the ANCS connection: the owner
 * forwards the relevant GATT callbacks here and performs the CCCD subscriptions.
 *
 * Flow: attach() → owner subscribes the returned characteristics →
 * onEntityUpdateSubscribed() registers for Track and Player attributes → state updates.
 */
@SuppressLint("MissingPermission")
class AmsClient(
    private val scope: CoroutineScope,
    private val gattProvider: () -> BluetoothGatt?
) {
    companion object {
        private const val TAG = "AmsClient"
        private const val WRITE_ATTEMPTS = 8
        private const val WRITE_TIMEOUT_MS = 3_000L
        private val REMOTE_COMMAND = AmsConstants.REMOTE_COMMAND_UUID.toString().uppercase()
        private val ENTITY_UPDATE = AmsConstants.ENTITY_UPDATE_UUID.toString().uppercase()
    }

    /** null while AMS is unavailable (disconnected, or the service is missing). */
    private val _state = MutableStateFlow<AmsState?>(null)
    val state: StateFlow<AmsState?> = _state.asStateFlow()

    private var remoteCommandChar: BluetoothGattCharacteristic? = null
    private var entityUpdateChar: BluetoothGattCharacteristic? = null

    // Only one GATT operation may be outstanding, and the ANCS code writes without a
    // queue, so AMS writes are serialized here and retried while the stack is busy.
    private val writeMutex = Mutex()
    private val writeResults = Channel<Int>(Channel.CONFLATED)

    /**
     * Look up the AMS characteristics after service discovery.
     * @return the characteristics the owner must subscribe to, in order (empty if no AMS).
     */
    fun attach(gatt: BluetoothGatt): List<BluetoothGattCharacteristic> {
        val service = gatt.getService(AmsConstants.AMS_SERVICE_UUID)
        if (service == null) {
            Log.i(TAG, "AMS service not found")
            return emptyList()
        }
        remoteCommandChar = service.getCharacteristic(AmsConstants.REMOTE_COMMAND_UUID)
        entityUpdateChar = service.getCharacteristic(AmsConstants.ENTITY_UPDATE_UUID)
        Log.i(TAG, "AMS service found (remoteCommand=${remoteCommandChar != null} entityUpdate=${entityUpdateChar != null})")
        // Entity Update last: once its CCCD is written the owner's descriptor queue is idle.
        return listOfNotNull(remoteCommandChar, entityUpdateChar)
    }

    /** Called by the owner once the Entity Update CCCD write has succeeded. */
    fun onEntityUpdateSubscribed() {
        val char = entityUpdateChar ?: return
        _state.value = AmsState()
        scope.launch {
            val track = byteArrayOf(
                AmsConstants.ENTITY_TRACK.toByte(),
                AmsConstants.TRACK_ATTR_ARTIST.toByte(),
                AmsConstants.TRACK_ATTR_ALBUM.toByte(),
                AmsConstants.TRACK_ATTR_TITLE.toByte(),
                AmsConstants.TRACK_ATTR_DURATION.toByte()
            )
            val player = byteArrayOf(
                AmsConstants.ENTITY_PLAYER.toByte(),
                AmsConstants.PLAYER_ATTR_NAME.toByte(),
                AmsConstants.PLAYER_ATTR_PLAYBACK_INFO.toByte(),
                AmsConstants.PLAYER_ATTR_VOLUME.toByte()
            )
            val trackOk = write(char, track)
            val playerOk = write(char, player)
            Log.i(TAG, "Registered for entity updates: track=$trackOk player=$playerOk")
        }
    }

    /** @return true if the characteristic belongs to AMS and was handled. */
    fun onCharacteristicChanged(uuid: String, data: ByteArray): Boolean {
        when (uuid) {
            ENTITY_UPDATE -> handleEntityUpdate(data)
            REMOTE_COMMAND -> {
                val commands = data.map { it.toInt() and 0xFF }.toSet()
                Log.d(TAG, "Supported commands: $commands")
                _state.update { (it ?: AmsState()).copy(supportedCommands = commands) }
            }
            else -> return false
        }
        return true
    }

    fun onCharacteristicWritten(uuid: UUID, status: Int) {
        if (uuid == AmsConstants.REMOTE_COMMAND_UUID || uuid == AmsConstants.ENTITY_UPDATE_UUID) {
            writeResults.trySend(status)
        }
    }

    fun sendCommand(command: Int) {
        val char = remoteCommandChar ?: run {
            Log.w(TAG, "sendCommand($command): AMS not available")
            return
        }
        scope.launch {
            val ok = write(char, byteArrayOf(command.toByte()))
            Log.i(TAG, "Remote command $command sent=$ok")
        }
    }

    /** Called on disconnect. */
    fun reset() {
        remoteCommandChar = null
        entityUpdateChar = null
        _state.value = null
    }

    private fun handleEntityUpdate(data: ByteArray) {
        if (data.size < 3) return
        val entity = data[0].toInt() and 0xFF
        val attribute = data[1].toInt() and 0xFF
        val value = String(data, 3, data.size - 3, Charsets.UTF_8)
        Log.d(TAG, "Entity update: entity=$entity attr=$attribute flags=${data[2]} value=\"$value\"")

        val now = SystemClock.elapsedRealtime()
        _state.update { current -> (current ?: AmsState()).withEntityUpdate(entity, attribute, value, now) }
    }

    private suspend fun write(characteristic: BluetoothGattCharacteristic, value: ByteArray): Boolean =
        writeMutex.withLock {
            repeat(WRITE_ATTEMPTS) { attempt ->
                val gatt = gattProvider() ?: return@withLock false
                writeResults.tryReceive() // drop a stale result from a timed-out write
                val rc = gatt.writeCharacteristic(
                    characteristic, value, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                )
                if (rc == BluetoothStatusCodes.SUCCESS) {
                    val status = withTimeoutOrNull(WRITE_TIMEOUT_MS) { writeResults.receive() }
                    if (status != BluetoothGatt.GATT_SUCCESS) {
                        Log.w(TAG, "Write to ${characteristic.uuid} failed: status=$status")
                    }
                    return@withLock status == BluetoothGatt.GATT_SUCCESS
                }
                // Stack busy with another GATT operation (e.g. an ANCS request) — back off
                delay(150L * (attempt + 1))
            }
            Log.w(TAG, "Write to ${characteristic.uuid} gave up after $WRITE_ATTEMPTS attempts")
            false
        }
}

/**
 * Applies one AMS Entity Update to the state. Unknown entities and attributes are ignored.
 * @param now SystemClock.elapsedRealtime() at which the update arrived.
 */
internal fun AmsState.withEntityUpdate(entity: Int, attribute: Int, value: String, now: Long): AmsState =
    when (entity) {
        AmsConstants.ENTITY_TRACK -> when (attribute) {
            AmsConstants.TRACK_ATTR_ARTIST -> copy(artist = value)
            AmsConstants.TRACK_ATTR_ALBUM -> copy(album = value)
            AmsConstants.TRACK_ATTR_TITLE -> copy(title = value)
            AmsConstants.TRACK_ATTR_DURATION -> copy(durationSec = value.toFloatOrNull() ?: 0f)
            else -> this
        }
        AmsConstants.ENTITY_PLAYER -> when (attribute) {
            AmsConstants.PLAYER_ATTR_NAME -> copy(playerName = value)
            AmsConstants.PLAYER_ATTR_VOLUME -> copy(volume = value.toFloatOrNull() ?: volume)
            AmsConstants.PLAYER_ATTR_PLAYBACK_INFO -> {
                // "PlaybackState,PlaybackRate,ElapsedTime"; any field may be empty
                val parts = value.split(',')
                copy(
                    playbackState = parts.getOrNull(0)?.toIntOrNull() ?: AmsConstants.PLAYBACK_PAUSED,
                    playbackRate = parts.getOrNull(1)?.toFloatOrNull() ?: 0f,
                    elapsedSec = parts.getOrNull(2)?.toFloatOrNull() ?: 0f,
                    elapsedAt = now
                )
            }
            else -> this
        }
        else -> this
    }
