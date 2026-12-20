package com.loveconnect.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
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
import kotlinx.coroutines.flow.Flow

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages ORDER BY createdAtEpochMs ASC")
    fun observeAll(): Flow<List<MessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(message: MessageEntity)

    @Query("UPDATE messages SET reaction = :reaction WHERE id = :id")
    suspend fun setReaction(id: String, reaction: String?)

    @Query("UPDATE messages SET bodyText = :bodyText, editedAtEpochMs = :editedAt WHERE id = :id")
    suspend fun updateBodyText(id: String, bodyText: String, editedAt: Long)

    @Query("UPDATE messages SET viewedAtEpochMs = :viewedAt WHERE id = :id")
    suspend fun markViewed(id: String, viewedAt: Long)

    @Query("UPDATE messages SET isSynced = 1 WHERE id = :id")
    suspend fun markSynced(id: String)

    @Query("SELECT * FROM messages WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): MessageEntity?

    @Query("DELETE FROM messages WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface VaultDao {
    @Query("SELECT * FROM vault_items WHERE scope = :scope ORDER BY createdAtEpochMs DESC")
    fun observeByScope(scope: String): Flow<List<VaultItemEntity>>

    @Query("SELECT * FROM vault_items ORDER BY createdAtEpochMs DESC")
    fun observeAll(): Flow<List<VaultItemEntity>>

    @Query("SELECT * FROM vault_items WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): VaultItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: VaultItemEntity)

    @Query("UPDATE vault_items SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: String, favorite: Boolean)

    @Query("DELETE FROM vault_items WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface CalendarDao {
    @Query("SELECT * FROM calendar_events ORDER BY dateIso ASC")
    fun observeAll(): Flow<List<CalendarEventEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(event: CalendarEventEntity)

    @Query("DELETE FROM calendar_events WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface HealthDao {
    @Query("SELECT * FROM health_daily_logs ORDER BY dateIso DESC")
    fun observeAllLogs(): Flow<List<HealthDailyLogEntity>>

    @Query("SELECT * FROM health_daily_logs WHERE dateIso = :dateIso LIMIT 1")
    suspend fun getByDate(dateIso: String): HealthDailyLogEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLog(log: HealthDailyLogEntity)

    @Query("SELECT * FROM pill_schedules LIMIT 1")
    fun observePillSchedule(): Flow<PillScheduleEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPillSchedule(schedule: PillScheduleEntity)

    @Query("SELECT * FROM pill_intakes ORDER BY dateIso DESC")
    fun observePillIntakes(): Flow<List<PillIntakeEntity>>

    @Query("SELECT * FROM pill_intakes")
    suspend fun getAllPillIntakesOnce(): List<PillIntakeEntity>

    @Query("SELECT * FROM pill_schedules LIMIT 1")
    suspend fun getPillScheduleOnce(): PillScheduleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPillIntake(intake: PillIntakeEntity)

    @Query("DELETE FROM pill_intakes")
    suspend fun clearAllPillIntakes()

    @Query("UPDATE health_daily_logs SET isPeriodDay = 0, flowLevel = 'NONE' WHERE isPeriodDay = 1")
    suspend fun clearAllPeriodDays()
}

@Dao
interface NotesTasksDao {
    @Query("SELECT * FROM notes ORDER BY isPinnedFridge DESC, updatedAtEpochMs DESC")
    fun observeNotes(): Flow<List<NoteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNote(note: NoteEntity)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun deleteNote(id: String)

    @Query("SELECT * FROM tasks ORDER BY completed ASC, createdAtEpochMs DESC")
    fun observeTasks(): Flow<List<TaskEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTask(task: TaskEntity)

    @Query("UPDATE tasks SET completed = :completed WHERE id = :id")
    suspend fun setTaskCompleted(id: String, completed: Boolean)

    @Query("UPDATE tasks SET thankedByPartner = 1 WHERE id = :id")
    suspend fun markTaskThanked(id: String)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteTask(id: String)
}

@Dao
interface PlacesDao {
    @Query("SELECT * FROM places ORDER BY visitedDateIso DESC")
    fun observeAll(): Flow<List<PlaceMemoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(place: PlaceMemoryEntity)

    @Query("DELETE FROM places WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface QuotesAndPokesDao {
    @Query("SELECT * FROM saved_quotes ORDER BY createdAtEpochMs DESC")
    fun observeQuotes(): Flow<List<SavedQuoteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertQuote(quote: SavedQuoteEntity)

    @Query("UPDATE saved_quotes SET isFavorite = :favorite WHERE id = :id")
    suspend fun setQuoteFavorite(id: String, favorite: Boolean)

    @Query("SELECT * FROM poke_history ORDER BY createdAtEpochMs DESC LIMIT 40")
    fun observePokes(): Flow<List<PokeHistoryEntity>>

    @Query("SELECT COUNT(*) FROM poke_history")
    fun observeTotalPokeCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPoke(poke: PokeHistoryEntity)
}
