package com.wearos.ancsbridge.ancs

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.telecom.Connection
import android.telecom.DisconnectCause
import android.telecom.TelecomManager
import android.util.Log

/**
 * Represents a single incoming call from ANCS within the Telecom framework.
 *
 * When the user answers or declines via the system call UI (which can show
 * over charging screen, lock screen, etc.), the corresponding ANCS action
 * is sent back to the iPhone via BLE.
 */
@SuppressLint("MissingPermission")
class AncsCallConnection(
    private val notificationUid: Long,
    private val onAnswer: (Long) -> Unit,
    private val onReject: (Long) -> Unit
) : Connection() {

    companion object {
        private const val TAG = "AncsCallConnection"

        // A ringing Telecom call holds a FULL_WAKE_LOCK (screen forced on), so it must
        // never outlive the real call. iPhone calls go to voicemail well before this;
        // it is only a safety net for a REMOVED event that never arrives.
        private const val MAX_RING_MS = 90_000L
    }

    private val handler = Handler(Looper.getMainLooper())
    private val ringTimeout = Runnable {
        if (state == STATE_RINGING) {
            Log.w(TAG, "Ring timeout, ending stale call uid=$notificationUid")
            endCall()
        }
    }

    init {
        connectionProperties = PROPERTY_SELF_MANAGED
        connectionCapabilities = CAPABILITY_SUPPORT_HOLD or CAPABILITY_HOLD
        handler.postDelayed(ringTimeout, MAX_RING_MS)
    }

    override fun onStateChanged(state: Int) {
        if (state != STATE_RINGING) handler.removeCallbacks(ringTimeout)
    }

    override fun onAnswer() {
        Log.i(TAG, "Call answered via system UI, uid=$notificationUid")
        setActive()
        onAnswer(notificationUid)
        // Disconnect after a brief moment — we can't actually hold the audio call
        destroy()
    }

    override fun onReject() {
        Log.i(TAG, "Call rejected via system UI, uid=$notificationUid")
        setDisconnected(DisconnectCause(DisconnectCause.REJECTED))
        onReject(notificationUid)
        destroy()
    }

    override fun onDisconnect() {
        Log.i(TAG, "Call disconnected, uid=$notificationUid")
        setDisconnected(DisconnectCause(DisconnectCause.LOCAL))
        destroy()
    }

    /**
     * Update the caller display name after ANCS attributes arrive.
     */
    fun updateCallerName(name: String) {
        setCallerDisplayName(name, TelecomManager.PRESENTATION_ALLOWED)
    }

    /**
     * End the call externally (e.g., when ANCS sends REMOVE event).
     */
    fun endCall() {
        handler.removeCallbacks(ringTimeout)
        if (state == STATE_DISCONNECTED) return
        setDisconnected(DisconnectCause(DisconnectCause.REMOTE))
        destroy()
    }
}
