package com.example.zoya.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "zoya_logs")
data class ZoyaLogEntity(
    @PrimaryKey val id: String = java.util.UUID.randomUUID().toString(),
    val sender: String,
    val text: String,
    val toolName: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "zoya_conversations")
data class ZoyaConversationEntity(
    @PrimaryKey val id: String = java.util.UUID.randomUUID().toString(),
    val sender: String, // "USER" or "ZOYA"
    val text: String,
    val mode: String = "OFFLINE", // "ONLINE" or "OFFLINE"
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "zoya_preferences")
data class ZoyaPreferenceEntity(
    @PrimaryKey val key: String,
    val value: String,
    val category: String = "USER_PREF", // "USER_PREF" or "MEMORY_FACT"
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "zoya_reminders")
data class ZoyaReminderEntity(
    @PrimaryKey val id: String = java.util.UUID.randomUUID().toString(),
    val title: String,
    val scheduledTime: Long = System.currentTimeMillis(),
    val isCompleted: Boolean = false
)

@Dao
interface ZoyaDao {
    // Logs
    @Query("SELECT * FROM zoya_logs ORDER BY timestamp DESC LIMIT 100")
    fun getAllLogs(): Flow<List<ZoyaLogEntity>>

    @Insert
    suspend fun insertLog(log: ZoyaLogEntity)

    @Query("DELETE FROM zoya_logs")
    suspend fun clearLogs()

    // Conversations Memory
    @Query("SELECT * FROM zoya_conversations ORDER BY timestamp ASC LIMIT 200")
    fun getAllConversations(): Flow<List<ZoyaConversationEntity>>

    @Insert
    suspend fun insertConversation(conversation: ZoyaConversationEntity)

    @Query("DELETE FROM zoya_conversations")
    suspend fun clearConversations()

    // User Preferences & Memory Facts
    @Query("SELECT * FROM zoya_preferences")
    fun getAllPreferences(): Flow<List<ZoyaPreferenceEntity>>

    @Query("SELECT * FROM zoya_preferences WHERE key = :key LIMIT 1")
    suspend fun getPreference(key: String): ZoyaPreferenceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun setPreference(pref: ZoyaPreferenceEntity)

    @Query("DELETE FROM zoya_preferences WHERE key = :key")
    suspend fun deletePreference(key: String)

    // Reminders
    @Query("SELECT * FROM zoya_reminders ORDER BY scheduledTime ASC")
    fun getAllReminders(): Flow<List<ZoyaReminderEntity>>

    @Insert
    suspend fun insertReminder(reminder: ZoyaReminderEntity)

    @Query("DELETE FROM zoya_reminders WHERE id = :id")
    suspend fun deleteReminder(id: String)
}

@Database(
    entities = [
        ZoyaLogEntity::class,
        ZoyaConversationEntity::class,
        ZoyaPreferenceEntity::class,
        ZoyaReminderEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class ZoyaDatabase : RoomDatabase() {
    abstract fun zoyaDao(): ZoyaDao

    companion object {
        @Volatile
        private var INSTANCE: ZoyaDatabase? = null

        fun getDatabase(context: Context): ZoyaDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    ZoyaDatabase::class.java,
                    "zoya_database"
                ).fallbackToDestructiveMigration().build()
                INSTANCE = instance
                instance
            }
        }
    }
}
