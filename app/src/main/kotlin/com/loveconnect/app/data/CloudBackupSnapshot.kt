package com.loveconnect.app.data

import com.loveconnect.core.database.entity.CalendarEventEntity
import com.loveconnect.core.database.entity.HealthDailyLogEntity
import com.loveconnect.core.database.entity.MessageEntity
import com.loveconnect.core.database.entity.NoteEntity
import com.loveconnect.core.database.entity.PillIntakeEntity
import com.loveconnect.core.database.entity.PillScheduleEntity
import com.loveconnect.core.database.entity.PlaceMemoryEntity
import com.loveconnect.core.database.entity.PokeHistoryEntity
import com.loveconnect.core.database.entity.SavedQuoteEntity
import com.loveconnect.core.database.entity.TaskEntity
import com.loveconnect.core.database.entity.VaultItemEntity
import kotlinx.serialization.Serializable

data class CloudBackupResult(
    val backupFileId: String,
    val mediaUploadedNow: Int,
    val prunedMediaBlobs: Int,
    val prunedOldMessages: Int,
    val backedUpAtEpochMs: Long,
)

data class CloudRestoreResult(
    val messagesRestored: Int,
    val vaultItemsRestored: Int,
    val calendarRestored: Int,
    val notesRestored: Int,
    val healthLogsRestored: Int,
    val placesRestored: Int,
)

@Serializable
data class CloudBackupSnapshot(
    val version: Int = 1,
    val createdAtEpochMs: Long,
    val profile: ProfileBackupDto,
    val themeJson: String = "",
    val messages: List<MessageBackupDto> = emptyList(),
    val vaultItems: List<VaultItemBackupDto> = emptyList(),
    val calendarEvents: List<CalendarEventBackupDto> = emptyList(),
    val healthLogs: List<HealthLogBackupDto> = emptyList(),
    val pillSchedule: PillScheduleBackupDto? = null,
    val pillIntakes: List<PillIntakeBackupDto> = emptyList(),
    val notes: List<NoteBackupDto> = emptyList(),
    val tasks: List<TaskBackupDto> = emptyList(),
    val places: List<PlaceMemoryBackupDto> = emptyList(),
    val savedQuotes: List<SavedQuoteBackupDto> = emptyList(),
    val pokeHistory: List<PokeHistoryBackupDto> = emptyList(),
)

@Serializable
data class ProfileBackupDto(
    val myName: String = "You",
    val partnerName: String = "Partner",
    val relationshipStartIso: String = "2025-02-14",
    val monthEndPolicy: String = "LAST_DAY_OF_MONTH",
    val myBirthdayIso: String = "",
    val partnerBirthdayIso: String = "",
    val customReactionEmojisCsv: String = "",
    val pinnedMessageIdsCsv: String = "",
    val bloomPoints: Int = 12,
    val chatStreakJson: String = "",
    val couplePetJson: String = "",
    val dailyQuestionStreak: Int = 1,
    val dailyQuestionStateJson: String = "",
    val dailyQuestionHistoryJson: String = "",
    val loveCouponsJson: String = "",
    val dateWheelConfigJson: String = "",
    val savedGeofencesJson: String = "[]",
    val suppressOvulationOnPills: Boolean = true,
)

@Serializable
data class MessageBackupDto(
    val id: String,
    val senderUid: String,
    val isFromMe: Boolean,
    val msgType: String,
    val bodyText: String,
    val vaultItemId: String? = null,
    val viewOnce: Boolean = false,
    val viewedAtEpochMs: Long? = null,
    val replyToId: String? = null,
    val reaction: String? = null,
    val isSynced: Boolean = false,
    val createdAtEpochMs: Long,
    val editedAtEpochMs: Long = 0L,
) {
    fun toEntity() = MessageEntity(
        id = id,
        senderUid = senderUid,
        isFromMe = isFromMe,
        msgType = msgType,
        bodyText = bodyText,
        vaultItemId = vaultItemId,
        viewOnce = viewOnce,
        viewedAtEpochMs = viewedAtEpochMs,
        replyToId = replyToId,
        reaction = reaction,
        isSynced = isSynced,
        createdAtEpochMs = createdAtEpochMs,
        editedAtEpochMs = editedAtEpochMs,
    )

    companion object {
        fun from(e: MessageEntity) = MessageBackupDto(
            id = e.id,
            senderUid = e.senderUid,
            isFromMe = e.isFromMe,
            msgType = e.msgType,
            bodyText = e.bodyText,
            vaultItemId = e.vaultItemId,
            viewOnce = e.viewOnce,
            viewedAtEpochMs = e.viewedAtEpochMs,
            replyToId = e.replyToId,
            reaction = e.reaction,
            isSynced = e.isSynced,
            createdAtEpochMs = e.createdAtEpochMs,
            editedAtEpochMs = e.editedAtEpochMs,
        )
    }
}

@Serializable
data class VaultItemBackupDto(
    val id: String,
    val ownerUid: String,
    val scope: String,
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
    val unlockAtEpochMs: Long? = null,
    val createdAtEpochMs: Long,
) {
    fun toEntity() = VaultItemEntity(
        id = id,
        ownerUid = ownerUid,
        scope = scope,
        albumName = albumName,
        mimeType = mimeType,
        localEncryptedPath = localEncryptedPath,
        driveFileId = driveFileId,
        wrappedFileKeyB64 = wrappedFileKeyB64,
        caption = caption,
        placeId = placeId,
        durationMs = durationMs,
        sizeBytes = sizeBytes,
        isFavorite = isFavorite,
        unlockAtEpochMs = unlockAtEpochMs,
        createdAtEpochMs = createdAtEpochMs,
    )

    companion object {
        fun from(e: VaultItemEntity) = VaultItemBackupDto(
            id = e.id,
            ownerUid = e.ownerUid,
            scope = e.scope,
            albumName = e.albumName,
            mimeType = e.mimeType,
            localEncryptedPath = e.localEncryptedPath,
            driveFileId = e.driveFileId,
            wrappedFileKeyB64 = e.wrappedFileKeyB64,
            caption = e.caption,
            placeId = e.placeId,
            durationMs = e.durationMs,
            sizeBytes = e.sizeBytes,
            isFavorite = e.isFavorite,
            unlockAtEpochMs = e.unlockAtEpochMs,
            createdAtEpochMs = e.createdAtEpochMs,
        )
    }
}

@Serializable
data class CalendarEventBackupDto(
    val id: String,
    val title: String,
    val dateIso: String,
    val timeLabel: String = "",
    val category: String,
    val notes: String = "",
    val placeId: String? = null,
    val createdByUid: String,
    val createdAtEpochMs: Long,
) {
    fun toEntity() = CalendarEventEntity(
        id = id,
        title = title,
        dateIso = dateIso,
        timeLabel = timeLabel,
        category = category,
        notes = notes,
        placeId = placeId,
        createdByUid = createdByUid,
        createdAtEpochMs = createdAtEpochMs,
    )

    companion object {
        fun from(e: CalendarEventEntity) = CalendarEventBackupDto(
            id = e.id,
            title = e.title,
            dateIso = e.dateIso,
            timeLabel = e.timeLabel,
            category = e.category,
            notes = e.notes,
            placeId = e.placeId,
            createdByUid = e.createdByUid,
            createdAtEpochMs = e.createdAtEpochMs,
        )
    }
}

@Serializable
data class HealthLogBackupDto(
    val dateIso: String,
    val isPeriodDay: Boolean = false,
    val flowLevel: String = "NONE",
    val symptomsCsv: String = "",
    val intimacyCount: Int = 0,
    val intimacySessionsJson: String = "[]",
    val notes: String = "",
    val sharingLevel: String = "FULL",
    val updatedAtEpochMs: Long,
) {
    fun toEntity() = HealthDailyLogEntity(
        dateIso = dateIso,
        isPeriodDay = isPeriodDay,
        flowLevel = flowLevel,
        symptomsCsv = symptomsCsv,
        intimacyCount = intimacyCount,
        intimacySessionsJson = intimacySessionsJson,
        notes = notes,
        sharingLevel = sharingLevel,
        updatedAtEpochMs = updatedAtEpochMs,
    )

    companion object {
        fun from(e: HealthDailyLogEntity) = HealthLogBackupDto(
            dateIso = e.dateIso,
            isPeriodDay = e.isPeriodDay,
            flowLevel = e.flowLevel,
            symptomsCsv = e.symptomsCsv,
            intimacyCount = e.intimacyCount,
            intimacySessionsJson = e.intimacySessionsJson,
            notes = e.notes,
            sharingLevel = e.sharingLevel,
            updatedAtEpochMs = e.updatedAtEpochMs,
        )
    }
}

@Serializable
data class PillScheduleBackupDto(
    val id: String,
    val name: String,
    val packType: String,
    val packStartDateIso: String,
    val reminderHour: Int,
    val reminderMinute: Int,
    val partnerBackupNudgeMinutes: Int = 45,
    val partnerBackupEnabled: Boolean = true,
    val pillsRemainingInStock: Int = 28,
    val urgentAlarmEnabled: Boolean = false,
    val snoozeMinutes: Int = 15,
    val discreetNotification: Boolean = false,
) {
    fun toEntity() = PillScheduleEntity(
        id = id,
        name = name,
        packType = packType,
        packStartDateIso = packStartDateIso,
        reminderHour = reminderHour,
        reminderMinute = reminderMinute,
        partnerBackupNudgeMinutes = partnerBackupNudgeMinutes,
        partnerBackupEnabled = partnerBackupEnabled,
        pillsRemainingInStock = pillsRemainingInStock,
        urgentAlarmEnabled = urgentAlarmEnabled,
        snoozeMinutes = snoozeMinutes,
        discreetNotification = discreetNotification,
    )

    companion object {
        fun from(e: PillScheduleEntity) = PillScheduleBackupDto(
            id = e.id,
            name = e.name,
            packType = e.packType,
            packStartDateIso = e.packStartDateIso,
            reminderHour = e.reminderHour,
            reminderMinute = e.reminderMinute,
            partnerBackupNudgeMinutes = e.partnerBackupNudgeMinutes,
            partnerBackupEnabled = e.partnerBackupEnabled,
            pillsRemainingInStock = e.pillsRemainingInStock,
            urgentAlarmEnabled = e.urgentAlarmEnabled,
            snoozeMinutes = e.snoozeMinutes,
            discreetNotification = e.discreetNotification,
        )
    }
}

@Serializable
data class PillIntakeBackupDto(
    val dateIso: String,
    val scheduleId: String,
    val taken: Boolean,
    val takenAtEpochMs: Long? = null,
    val note: String = "",
) {
    fun toEntity() = PillIntakeEntity(
        dateIso = dateIso,
        scheduleId = scheduleId,
        taken = taken,
        takenAtEpochMs = takenAtEpochMs,
        note = note,
    )

    companion object {
        fun from(e: PillIntakeEntity) = PillIntakeBackupDto(
            dateIso = e.dateIso,
            scheduleId = e.scheduleId,
            taken = e.taken,
            takenAtEpochMs = e.takenAtEpochMs,
            note = e.note,
        )
    }
}

@Serializable
data class NoteBackupDto(
    val id: String,
    val title: String,
    val body: String,
    val isPinnedFridge: Boolean = false,
    val isPrivate: Boolean = false,
    val category: String = "Shared",
    val unlockAtEpochMs: Long? = null,
    val updatedAtEpochMs: Long,
) {
    fun toEntity() = NoteEntity(
        id = id,
        title = title,
        body = body,
        isPinnedFridge = isPinnedFridge,
        isPrivate = isPrivate,
        category = category,
        unlockAtEpochMs = unlockAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs,
    )

    companion object {
        fun from(e: NoteEntity) = NoteBackupDto(
            id = e.id,
            title = e.title,
            body = e.body,
            isPinnedFridge = e.isPinnedFridge,
            isPrivate = e.isPrivate,
            category = e.category,
            unlockAtEpochMs = e.unlockAtEpochMs,
            updatedAtEpochMs = e.updatedAtEpochMs,
        )
    }
}

@Serializable
data class TaskBackupDto(
    val id: String,
    val title: String,
    val assignedTo: String,
    val dueDateIso: String? = null,
    val recurrence: String = "NONE",
    val completed: Boolean = false,
    val thankedByPartner: Boolean = false,
    val createdAtEpochMs: Long,
) {
    fun toEntity() = TaskEntity(
        id = id,
        title = title,
        assignedTo = assignedTo,
        dueDateIso = dueDateIso,
        recurrence = recurrence,
        completed = completed,
        thankedByPartner = thankedByPartner,
        createdAtEpochMs = createdAtEpochMs,
    )

    companion object {
        fun from(e: TaskEntity) = TaskBackupDto(
            id = e.id,
            title = e.title,
            assignedTo = e.assignedTo,
            dueDateIso = e.dueDateIso,
            recurrence = e.recurrence,
            completed = e.completed,
            thankedByPartner = e.thankedByPartner,
            createdAtEpochMs = e.createdAtEpochMs,
        )
    }
}

@Serializable
data class PlaceMemoryBackupDto(
    val id: String,
    val name: String,
    val city: String,
    val country: String,
    val category: String,
    val latitude: Double,
    val longitude: Double,
    val visitedDateIso: String,
    val isWishlist: Boolean = false,
    val rating: Int = 5,
    val memoryNote: String = "",
    val coverVaultItemId: String? = null,
    val createdAtEpochMs: Long,
) {
    fun toEntity() = PlaceMemoryEntity(
        id = id,
        name = name,
        city = city,
        country = country,
        category = category,
        latitude = latitude,
        longitude = longitude,
        visitedDateIso = visitedDateIso,
        isWishlist = isWishlist,
        rating = rating,
        memoryNote = memoryNote,
        coverVaultItemId = coverVaultItemId,
        createdAtEpochMs = createdAtEpochMs,
    )

    companion object {
        fun from(e: PlaceMemoryEntity) = PlaceMemoryBackupDto(
            id = e.id,
            name = e.name,
            city = e.city,
            country = e.country,
            category = e.category,
            latitude = e.latitude,
            longitude = e.longitude,
            visitedDateIso = e.visitedDateIso,
            isWishlist = e.isWishlist,
            rating = e.rating,
            memoryNote = e.memoryNote,
            coverVaultItemId = e.coverVaultItemId,
            createdAtEpochMs = e.createdAtEpochMs,
        )
    }
}

@Serializable
data class SavedQuoteBackupDto(
    val id: String,
    val text: String,
    val voice: String,
    val source: String,
    val isFavorite: Boolean = false,
    val createdAtEpochMs: Long,
) {
    fun toEntity() = SavedQuoteEntity(
        id = id,
        text = text,
        voice = voice,
        source = source,
        isFavorite = isFavorite,
        createdAtEpochMs = createdAtEpochMs,
    )

    companion object {
        fun from(e: SavedQuoteEntity) = SavedQuoteBackupDto(
            id = e.id,
            text = e.text,
            voice = e.voice,
            source = e.source,
            isFavorite = e.isFavorite,
            createdAtEpochMs = e.createdAtEpochMs,
        )
    }
}

@Serializable
data class PokeHistoryBackupDto(
    val id: String,
    val senderUid: String,
    val isFromMe: Boolean,
    val patternId: String,
    val whisperNote: String = "",
    val createdAtEpochMs: Long,
) {
    fun toEntity() = PokeHistoryEntity(
        id = id,
        senderUid = senderUid,
        isFromMe = isFromMe,
        patternId = patternId,
        whisperNote = whisperNote,
        createdAtEpochMs = createdAtEpochMs,
    )

    companion object {
        fun from(e: PokeHistoryEntity) = PokeHistoryBackupDto(
            id = e.id,
            senderUid = e.senderUid,
            isFromMe = e.isFromMe,
            patternId = e.patternId,
            whisperNote = e.whisperNote,
            createdAtEpochMs = e.createdAtEpochMs,
        )
    }
}
