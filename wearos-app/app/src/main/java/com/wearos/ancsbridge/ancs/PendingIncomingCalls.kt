package com.wearos.ancsbridge.ancs

/**
 * Tracks incoming calls that were reported to Telecom but whose Connection Telecom has
 * not created yet.
 *
 * Telecom binds the ConnectionService asynchronously — it has been seen to take 17 seconds
 * on a Pixel Watch. A short call can end inside that window, when there is no Connection
 * to end yet. Without this record the Connection is then created afterwards and rings
 * forever, and a ringing Telecom call holds a FULL_WAKE_LOCK that keeps the screen on.
 */
class PendingIncomingCalls {
    private var pendingUid: Long = NONE
    private val endedBeforeCreate = mutableSetOf<Long>()

    /** A call was handed to Telecom; its Connection does not exist yet. */
    fun onReported(uid: Long) {
        pendingUid = uid
    }

    /** Telecom refused the call, so no Connection will be created for it. */
    fun onReportFailed() {
        pendingUid = NONE
    }

    /**
     * The call ended. If its Connection has not been created yet, remember to cancel it.
     * @return the uid of the call that will be cancelled on creation, or null if none was pending.
     */
    fun onCallEnded(): Long? {
        val uid = pendingUid.takeIf { it != NONE } ?: return null
        endedBeforeCreate.add(uid)
        pendingUid = NONE
        return uid
    }

    /**
     * Telecom is creating the Connection for [uid].
     * @return true if that call already ended and the Connection must be cancelled.
     */
    fun shouldCancelOnCreate(uid: Long): Boolean {
        if (pendingUid == uid) pendingUid = NONE
        return endedBeforeCreate.remove(uid)
    }

    private companion object {
        const val NONE = -1L
    }
}
