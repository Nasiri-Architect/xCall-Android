// app/src/main/java/com/example/di/DatabaseModule.kt
package com.example.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.core.data.db.CallLogDao
import com.example.core.data.db.ContactDao
import com.example.core.data.db.ContactRequestDao
import com.example.core.data.db.GroupDao
import com.example.core.data.db.GroupMessageDao
import com.example.core.data.db.HamAvaDatabase
import com.example.core.data.db.MessageDao
import com.example.core.data.db.OutboxDao
import com.example.core.data.db.StoryDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    private val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE messages ADD COLUMN is_edited INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE messages ADD COLUMN edited_at INTEGER")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS groups (
                    group_id TEXT NOT NULL PRIMARY KEY,
                    name TEXT NOT NULL,
                    description TEXT NOT NULL,
                    type TEXT NOT NULL,
                    owner_code TEXT NOT NULL,
                    member_codes_csv TEXT NOT NULL,
                    created_at INTEGER NOT NULL,
                    last_message_preview TEXT NOT NULL,
                    last_message_time INTEGER NOT NULL,
                    unread_count INTEGER NOT NULL
                )
                """.trimIndent(),
            )

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS group_messages (
                    local_id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    msg_id TEXT NOT NULL,
                    group_id TEXT NOT NULL,
                    sender_code TEXT NOT NULL,
                    kind TEXT NOT NULL,
                    text TEXT,
                    blob_id TEXT,
                    blob_key TEXT,
                    blob_nonce TEXT,
                    mime_type TEXT,
                    file_name TEXT,
                    size_bytes INTEGER,
                    duration_ms INTEGER,
                    local_file_path TEXT,
                    local_encrypted_blob_path TEXT,
                    timestamp INTEGER NOT NULL,
                    is_edited INTEGER NOT NULL,
                    is_outgoing INTEGER NOT NULL,
                    status TEXT NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_group_messages_msg_id ON group_messages(msg_id)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_group_messages_group_id_timestamp ON group_messages(group_id, timestamp)")

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS stories (
                    story_id TEXT NOT NULL PRIMARY KEY,
                    author_code TEXT NOT NULL,
                    text TEXT,
                    bg_color_hex TEXT NOT NULL,
                    blob_id TEXT,
                    blob_key TEXT,
                    blob_nonce TEXT,
                    mime_type TEXT,
                    local_file_path TEXT,
                    local_encrypted_blob_path TEXT,
                    created_at INTEGER NOT NULL,
                    expires_at INTEGER NOT NULL,
                    is_viewed INTEGER NOT NULL,
                    is_mine INTEGER NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS index_stories_author_code_created_at ON stories(author_code, created_at)")
        }
    }

    private val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE contact_requests ADD COLUMN sender_name TEXT")
            db.execSQL("ALTER TABLE contact_requests ADD COLUMN sender_bio TEXT")
            db.execSQL("ALTER TABLE contacts ADD COLUMN remote_name TEXT")
            db.execSQL("ALTER TABLE contacts ADD COLUMN remote_bio TEXT")
        }
    }

    internal val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE contacts ADD COLUMN remote_avatar_path TEXT")
            db.execSQL("ALTER TABLE contact_requests ADD COLUMN sender_avatar_path TEXT")
        }
    }

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): HamAvaDatabase =
        Room.databaseBuilder(
            context,
            HamAvaDatabase::class.java,
            HamAvaDatabase.DB_NAME,
        )
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
            .build()

    @Provides
    fun provideContactDao(db: HamAvaDatabase): ContactDao = db.contactDao()

    @Provides
    fun provideContactRequestDao(db: HamAvaDatabase): ContactRequestDao = db.contactRequestDao()

    @Provides
    fun provideMessageDao(db: HamAvaDatabase): MessageDao = db.messageDao()

    @Provides
    fun provideCallLogDao(db: HamAvaDatabase): CallLogDao = db.callLogDao()

    @Provides
    fun provideOutboxDao(db: HamAvaDatabase): OutboxDao = db.outboxDao()

    @Provides
    fun provideGroupDao(db: HamAvaDatabase): GroupDao = db.groupDao()

    @Provides
    fun provideGroupMessageDao(db: HamAvaDatabase): GroupMessageDao = db.groupMessageDao()

    @Provides
    fun provideStoryDao(db: HamAvaDatabase): StoryDao = db.storyDao()
}
