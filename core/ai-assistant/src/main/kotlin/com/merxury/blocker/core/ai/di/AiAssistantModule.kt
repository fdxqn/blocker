package com.merxury.blocker.core.ai.di

import android.content.Context
import androidx.room.Room
import com.merxury.blocker.core.ai.db.AiAssistantDatabase
import com.merxury.blocker.core.ai.db.ComponentAdviceDao
import com.merxury.blocker.core.ai.db.CrashGuardDao
import com.merxury.blocker.core.ai.db.RuntimeEventDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AiAssistantModule {

    @Provides
    @Singleton
    fun provideAiAssistantDatabase(
        @ApplicationContext context: Context,
    ): AiAssistantDatabase = Room.databaseBuilder(
        context,
        AiAssistantDatabase::class.java,
        "blocker_ai_assistant.db",
    ).fallbackToDestructiveMigration().build()

    @Provides
    fun provideComponentAdviceDao(db: AiAssistantDatabase): ComponentAdviceDao =
        db.componentAdviceDao()

    @Provides
    fun provideRuntimeEventDao(db: AiAssistantDatabase): RuntimeEventDao =
        db.runtimeEventDao()

    @Provides
    fun provideCrashGuardDao(db: AiAssistantDatabase): CrashGuardDao =
        db.crashGuardDao()

    @Provides
    @Singleton
    fun provideAiOkHttpClient(): OkHttpClient = OkHttpClient.Builder().build()
}
