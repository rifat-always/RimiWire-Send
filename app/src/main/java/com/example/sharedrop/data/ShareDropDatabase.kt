package com.example.sharedrop.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        TransferEntity::class,
        TransferFileEntity::class,
        DeviceEntity::class,
        SessionEntity::class,
        GroupEntity::class,
        GroupMemberEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class ShareDropDatabase : RoomDatabase() {
    abstract fun transferDao(): TransferDao
    abstract fun deviceDao(): DeviceDao
    abstract fun sessionDao(): SessionDao
    abstract fun groupDao(): GroupDao

    companion object {
        @Volatile
        private var INSTANCE: ShareDropDatabase? = null

        fun getInstance(context: Context): ShareDropDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ShareDropDatabase::class.java,
                    "sharedrop.db"
                ).fallbackToDestructiveMigration(dropAllTables = false)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
