// app/src/main/java/com/example/core/data/db/HamAvaDatabase.kt
package com.example.core.data.db

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        ContactEntity::class,
        ContactRequestEntity::class,
        MessageEntity::class,
        CallLogEntity::class,
        PendingOutboxEntity::class,
        PendingEventAckEntity::class,
        GroupEntity::class,
        GroupMessageEntity::class,
        StoryEntity::class,
    ],
    version = 4,
    exportSchema = false,
)
abstract class HamAvaDatabase : RoomDatabase() {
    abstract fun contactDao(): ContactDao
    abstract fun contactRequestDao(): ContactRequestDao
    abstract fun messageDao(): MessageDao
    abstract fun callLogDao(): CallLogDao
    abstract fun outboxDao(): OutboxDao
    abstract fun groupDao(): GroupDao
    abstract fun groupMessageDao(): GroupMessageDao
    abstract fun storyDao(): StoryDao

    companion object {
        const val DB_NAME = "hamava.db"
    }
}
