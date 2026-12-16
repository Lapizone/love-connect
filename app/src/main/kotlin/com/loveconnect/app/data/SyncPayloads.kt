package com.loveconnect.app.data

import kotlinx.serialization.Serializable

@Serializable
internal data class SyncedCalendarEventDto(
    val id: String,
    val title: String,
    val dateIso: String,
    val timeLabel: String = "",
    val category: String = "SHARED_EVENT",
    val notes: String = "",
    val createdByUid: String = "",
    val deleted: Boolean = false,
    val createdAtEpochMs: Long,
)

@Serializable
internal data class SyncedNoteDto(
    val id: String,
    val title: String,
    val body: String,
    val isPinnedFridge: Boolean = false,
    val category: String = "Shared",
    val unlockAtEpochMs: Long? = null,
    val deleted: Boolean = false,
    val updatedAtEpochMs: Long,
)

@Serializable
internal data class SyncedTaskDto(
    val id: String,
    val title: String,
    val assignedTo: String = "BOTH",
    val dueDateIso: String? = null,
    val recurrence: String = "NONE",
    val completed: Boolean = false,
    val thankedByPartner: Boolean = false,
    val createdAtEpochMs: Long,
)

@Serializable
internal data class SyncedPlaceDto(
    val id: String,
    val name: String,
    val city: String,
    val country: String = "",
    val category: String = "Date",
    val latitude: Double,
    val longitude: Double,
    val visitedDateIso: String,
    val isWishlist: Boolean = false,
    val rating: Int = 5,
    val memoryNote: String = "",
    val createdAtEpochMs: Long,
    val deleted: Boolean = false,
)

@Serializable
internal data class SyncedHealthLogDto(
    val dateIso: String,
    val isPeriodDay: Boolean = false,
    val flowLevel: String = "NONE",
    val symptomsCsv: String = "",
    val intimacyCount: Int = 0,
    val intimacySessionsJson: String = "[]",
    val notes: String = "",
    val updatedAtEpochMs: Long,
)

@Serializable
internal data class MoodEntryDto(
    val mood: String,
    val updatedAtEpochMs: Long = 0L,
)

@Serializable
internal data class SyncedMoodStateDto(
    val byUid: Map<String, MoodEntryDto> = emptyMap(),
)

@Serializable
internal data class AvatarEntryDto(
    val blobId: String,
    val updatedAtEpochMs: Long = 0L,
)

@Serializable
internal data class SyncedAvatarStateDto(
    val byUid: Map<String, AvatarEntryDto> = emptyMap(),
)

@Serializable
internal data class SyncedWidgetPhotoDto(
    val blobId: String,
    val senderUid: String,
    val senderName: String,
    val caption: String = "",
    val overlayText: String = "",
    val filterId: String = "normal",
    val createdAtEpochMs: Long = 0L,
    val heartCount: Int = 0,
    val vaultItemId: String = "",
)

@Serializable
internal data class SyncedChatReactionsDto(
    val reactions: Map<String, String> = emptyMap(),
    val updatedByUid: String = "",
    val updatedAtEpochMs: Long = 0L,
)

@Serializable
internal data class SyncedPillPackDto(
    val scheduleName: String = "Daily pill pack",
    val packType: String = "PACK_21_7",
    val packStartDateIso: String = "",
    val reminderHour: Int = 21,
    val reminderMinute: Int = 0,
    val partnerBackupNudgeMinutes: Int = 45,
    val partnerBackupEnabled: Boolean = true,
    val urgentAlarmEnabled: Boolean = false,
    val snoozeMinutes: Int = 15,
    val discreetNotification: Boolean = false,
    val intakesByDateIso: Map<String, Boolean> = emptyMap(),
    val updatedByUid: String = "",
    val updatedAtEpochMs: Long = 0L,
)

@Serializable
internal data class SyncedBloomStateDto(
    val points: Int = 12,
    val lastUpdatedByUid: String = "",
    val updatedAtEpochMs: Long = 0L,
)

@Serializable
internal data class SyncedDirectionalWidgetsDto(
    val bySenderUid: Map<String, SyncedWidgetPhotoDto> = emptyMap(),
)

@Serializable
internal data class SyncedPinnedMessagesDto(
    val pinnedIds: List<String> = emptyList(),
    val updatedByUid: String = "",
    val updatedAtEpochMs: Long = 0L,
)

@Serializable
internal data class SyncedBirthdaysDto(
    val byUid: Map<String, String> = emptyMap(),
    val updatedAtEpochMs: Long = 0L,
)
