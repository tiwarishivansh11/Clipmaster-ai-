package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        VideoProjectEntity::class,
        MediaAssetEntity::class,
        AiClipSuggestionEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class ClipMasterDatabase : RoomDatabase() {
    abstract fun dao(): ClipMasterDao

    companion object {
        @Volatile
        private var INSTANCE: ClipMasterDatabase? = null

        fun getInstance(context: Context): ClipMasterDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ClipMasterDatabase::class.java,
                    "clipmaster_db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
