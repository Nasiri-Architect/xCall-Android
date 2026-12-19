// app/src/main/java/com/example/di/DatabaseModule.kt
package com.example.di

import android.content.Context
import androidx.room.Room
import com.example.core.data.db.CallLogDao
import com.example.core.data.db.ContactDao
import com.example.core.data.db.ContactRequestDao
import com.example.core.data.db.HamAvaDatabase
import com.example.core.data.db.MessageDao
import com.example.core.data.db.OutboxDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): HamAvaDatabase =
        Room.databaseBuilder(
            context,
            HamAvaDatabase::class.java,
            HamAvaDatabase.DB_NAME,
        ).build()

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
}
