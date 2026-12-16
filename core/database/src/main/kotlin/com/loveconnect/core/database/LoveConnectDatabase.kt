package com.loveconnect.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.loveconnect.core.database.dao.CalendarDao
import com.loveconnect.core.database.dao.HealthDao
import com.loveconnect.core.database.dao.MessageDao
import com.loveconnect.core.database.dao.NotesTasksDao
import com.loveconnect.core.database.dao.PlacesDao
import com.loveconnect.core.database.dao.QuotesAndPokesDao
import com.loveconnect.core.database.dao.VaultDao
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
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(
    entities = [
        MessageEntity::class,
        VaultItemEntity::class,
        CalendarEventEntity::class,
        HealthDailyLogEntity::class,
        PillScheduleEntity::class,
        PillIntakeEntity::class,
        NoteEntity::class,
        TaskEntity::class,
        PlaceMemoryEntity::class,
        SavedQuoteEntity::class,
        PokeHistoryEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class LoveConnectDatabase : RoomDatabase() {
    abstract fun messageDao(): MessageDao
    abstract fun vaultDao(): VaultDao
    abstract fun calendarDao(): CalendarDao
    abstract fun healthDao(): HealthDao
    abstract fun notesTasksDao(): NotesTasksDao
    abstract fun placesDao(): PlacesDao
    abstract fun quotesAndPokesDao(): QuotesAndPokesDao

    companion object {
        private const val DB_NAME = "love_connect_encrypted.db"

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE pill_schedules ADD COLUMN urgentAlarmEnabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE pill_schedules ADD COLUMN snoozeMinutes INTEGER NOT NULL DEFAULT 15")
                db.execSQL("ALTER TABLE pill_schedules ADD COLUMN discreetNotification INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN editedAtEpochMs INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun build(context: Context, passphraseBytes: ByteArray): LoveConnectDatabase {
            System.loadLibrary("sqlcipher")
            val factory = SupportOpenHelperFactory(passphraseBytes)
            return Room.databaseBuilder(
                context.applicationContext,
                LoveConnectDatabase::class.java,
                DB_NAME,
            )
                .openHelperFactory(factory)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
        }
    }
}
