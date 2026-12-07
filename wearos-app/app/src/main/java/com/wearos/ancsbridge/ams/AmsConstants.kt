package com.wearos.ancsbridge.ams

import java.util.UUID

/**
 * Apple Media Service (AMS) protocol constants.
 * Reference: https://developer.apple.com/library/archive/documentation/CoreBluetooth/Reference/AppleMediaService_Reference/Specification/Specification.html
 */
object AmsConstants {

    val AMS_SERVICE_UUID: UUID = UUID.fromString("89D3502B-0F36-433A-8EF4-C502AD55F8DC")

    /** Writable + notifiable. Write a RemoteCommandID; notifies the list of supported commands. */
    val REMOTE_COMMAND_UUID: UUID = UUID.fromString("9B3C81D8-57B1-4A8A-B8DF-0E56F7CA51C2")

    /** Writable + notifiable. Write [EntityID, AttributeID...] to register; notifies attribute changes. */
    val ENTITY_UPDATE_UUID: UUID = UUID.fromString("2F7CABCE-808D-411F-9A0C-BB92BA96C102")

    // RemoteCommandID
    const val CMD_PLAY = 0
    const val CMD_PAUSE = 1
    const val CMD_TOGGLE_PLAY_PAUSE = 2
    const val CMD_NEXT_TRACK = 3
    const val CMD_PREVIOUS_TRACK = 4
    const val CMD_VOLUME_UP = 5
    const val CMD_VOLUME_DOWN = 6
    const val CMD_LIKE_TRACK = 11
    const val CMD_DISLIKE_TRACK = 12
    const val CMD_BOOKMARK_TRACK = 13

    // EntityID
    const val ENTITY_PLAYER = 0
    const val ENTITY_QUEUE = 1
    const val ENTITY_TRACK = 2

    // PlayerAttributeID
    const val PLAYER_ATTR_NAME = 0
    /** CSV: "PlaybackState,PlaybackRate,ElapsedTime" */
    const val PLAYER_ATTR_PLAYBACK_INFO = 1
    /** Float string, 0.0 to 1.0 */
    const val PLAYER_ATTR_VOLUME = 2

    // TrackAttributeID
    const val TRACK_ATTR_ARTIST = 0
    const val TRACK_ATTR_ALBUM = 1
    const val TRACK_ATTR_TITLE = 2
    /** Float string, seconds */
    const val TRACK_ATTR_DURATION = 3

    // PlaybackState (first field of PLAYER_ATTR_PLAYBACK_INFO)
    const val PLAYBACK_PAUSED = 0
    const val PLAYBACK_PLAYING = 1
    const val PLAYBACK_REWINDING = 2
    const val PLAYBACK_FAST_FORWARDING = 3
}
