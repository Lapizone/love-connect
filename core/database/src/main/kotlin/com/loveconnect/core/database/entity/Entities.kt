package com.loveconnect.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "messages")
data class MessageEntity(
    @PrimaryKey val id: String,
    val senderUid: String,
    val isFromMe: Boolean,
    val msgType: String, // text, photo, video, voice, quote, game_invite, location
    val bodyText: String,
    val vaultItemId: String? = null,
    val viewOnce: Boolean = false,
    val viewedAtEpochMs: Long? = null,
    val replyToId: String? = null,
    val reaction: String? = null,
    val isSynced: Boolean = false,
    val createdAtEpochMs: Long,
    val editedAtEpochMs: Long = 0L,
)

@Entity(tableName = "vault_items")
data class VaultItemEntity(
    @PrimaryKey val id: String,
    val ownerUid: String,
    val scope: String, // SHARED, PRIVATE_MINE, FOR_PARTNER
    val albumName: String,
    val mimeType: String,
    val localEncryptedPath: String,
    val driveFileId: String? = null,
    val wrappedFileKeyB64: String,
    val caption: String = "",
    val placeId: String? = null,
    val durationMs: Long = 0L,
    val sizeBytes: Long = 0L,
    val isFavorite: Boolean = false,
    val unlockAtEpochMs: Long? = null, // Optional time-locked vault surprise
    val createdAtEpochMs: Long,
)

@Entity(tableName = "calendar_events")
data class CalendarEventEntity(
    @PrimaryKey val id: String,
    val title: String,
    val dateIso: String, // YYYY-MM-DD
    val timeLabel: String = "",
    val category: String, // DATE_NIGHT, MILESTONE, SHARED_EVENT, REMINDER
    val notes: String = "",
    val placeId: String? = null,
    val createdByUid: String,
    val createdAtEpochMs: Long,
)

/**
 * Unified daily health & intimacy record (strictly E2EE before cloud sync).
 * Stores period logging, flow level, symptoms, AND daily intimacy ("sex count") + session JSON.
 */
@Entity(tableName = "health_daily_logs")
data class HealthDailyLogEntity(
    @PrimaryKey val dateIso: String, // YYYY-MM-DD
    val isPeriodDay: Boolean = false,
    val flowLevel: String = "NONE",
    val symptomsCsv: String = "",
    val intimacyCount: Int = 0,
    val intimacySessionsJson: String = "[]",
    val notes: String = "",
    val sharingLevel: String = "FULL", // FULL, HINTS_ONLY, PRIVATE
    val updatedAtEpochMs: Long,
)

@Entity(tableName = "pill_schedules")
data class PillScheduleEntity(
    @PrimaryKey val id: String,
    val name: String,
    val packType: String, // PACK_21_7, PACK_24_4, PACK_28_CONTINUOUS, CUSTOM_DAILY
    val packStartDateIso: String,
    val reminderHour: Int,
    val reminderMinute: Int,
    val partnerBackupNudgeMinutes: Int = 45,
    val partnerBackupEnabled: Boolean = true,
    val pillsRemainingInStock: Int = 28,
    val urgentAlarmEnabled: Boolean = false,
    val snoozeMinutes: Int = 15,
    val discreetNotification: Boolean = false,
)

@Entity(tableName = "pill_intakes")
data class PillIntakeEntity(
    @PrimaryKey val dateIso: String, // YYYY-MM-DD
    val scheduleId: String,
    val taken: Boolean,
    val takenAtEpochMs: Long?,
    val note: String = "",
)

@Entity(tableName = "notes")
data class NoteEntity(
    @PrimaryKey val id: String,
    val title: String,
    val body: String,
    val isPinnedFridge: Boolean = false,
    val isPrivate: Boolean = false,
    val category: String = "Shared", // Shared, Letter, Wishlist, GiftStash, CheatSheet
    val unlockAtEpochMs: Long? = null, // Time-locked "Open When..." letter support
    val updatedAtEpochMs: Long,
)

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey val id: String,
    val title: String,
    val assignedTo: String, // ME, PARTNER, BOTH
    val dueDateIso: String? = null,
    val recurrence: String = "NONE", // NONE, DAILY, WEEKLY, MONTHLY
    val completed: Boolean = false,
    val thankedByPartner: Boolean = false,
    val createdAtEpochMs: Long,
)

@Entity(tableName = "places")
data class PlaceMemoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val city: String,
    val country: String,
    val category: String, // Cafe, Restaurant, Beach, Trip, Viewpoint, Home, HiddenGem
    val latitude: Double,
    val longitude: Double,
    val visitedDateIso: String,
    val isWishlist: Boolean = false,
    val rating: Int = 5,
    val memoryNote: String = "",
    val coverVaultItemId: String? = null,
    val createdAtEpochMs: Long,
)

@Entity(tableName = "saved_quotes")
data class SavedQuoteEntity(
    @PrimaryKey val id: String,
    val text: String,
    val voice: String,
    val source: String, // gemini, on_device, curated
    val isFavorite: Boolean = false,
    val createdAtEpochMs: Long,
)

@Entity(tableName = "poke_history")
data class PokeHistoryEntity(
    @PrimaryKey val id: String,
    val senderUid: String,
    val isFromMe: Boolean,
    val patternId: String,
    val whisperNote: String = "",
    val createdAtEpochMs: Long,
)
