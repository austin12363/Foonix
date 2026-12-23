package org.foonix.core.model

import kotlinx.serialization.Serializable

@Serializable
data class Playlist(
    val id: Long = 0L,
    val name: String,
    val index: Int = 0,
    val isAuto: Boolean = false,
    val isLocked: Boolean = false,
    val trackCount: Int = 0,
    val totalDurationMs: Long = 0L,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
)

@Serializable
data class AutoPlaylist(
    val playlistId: Long = 0L,
    val name: String,
    val query: String,
    val sortQuery: String = "",
    val limit: Int? = null,
    val forceSorted: Boolean = true,
    val lastEvaluatedMs: Long = 0L,
)

@Serializable
data class QueueItem(
    val queueId: Long = 0L,
    val track: Track,
    val playlistId: Long? = null,
    val playlistItemIndex: Int = -1,
    val addedAtMs: Long = 0L,
)
