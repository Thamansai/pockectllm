package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.example.data.model.DownloadStatus
import com.example.data.model.ModelSource

class RoomConverters {
    @TypeConverter
    fun fromModelSource(value: ModelSource): String = value.name

    @TypeConverter
    fun toModelSource(value: String): ModelSource =
        runCatching { ModelSource.valueOf(value) }.getOrDefault(ModelSource.CURATED)

    @TypeConverter
    fun fromDownloadStatus(value: DownloadStatus): String = value.name

    @TypeConverter
    fun toDownloadStatus(value: String): DownloadStatus =
        runCatching { DownloadStatus.valueOf(value) }.getOrDefault(DownloadStatus.AVAILABLE)
}

@Database(
    entities = [
        LocalModelEntity::class,
        ChatSessionEntity::class,
        ChatMessageEntity::class,
        PromptPresetEntity::class,
        ServerLogEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(RoomConverters::class)
abstract class PocketLmDatabase : RoomDatabase() {
    abstract fun localModelDao(): LocalModelDao
    abstract fun chatDao(): ChatDao
    abstract fun presetDao(): PresetDao
    abstract fun serverLogDao(): ServerLogDao

    companion object {
        @Volatile
        private var INSTANCE: PocketLmDatabase? = null

        fun getInstance(context: Context): PocketLmDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    PocketLmDatabase::class.java,
                    "pocketlm_studio.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
