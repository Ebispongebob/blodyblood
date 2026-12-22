package com.blodyblood.app.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import com.blodyblood.app.data.local.BlodyDatabase
import com.blodyblood.app.data.local.FamilyMemberDao
import com.blodyblood.app.data.local.GlucoseRecordDao
import com.blodyblood.app.data.local.ReminderDao
import com.blodyblood.app.data.repository.FamilyMemberRepository
import com.blodyblood.app.data.repository.FamilyMemberRepositoryImpl
import com.blodyblood.app.data.repository.GlucoseRepository
import com.blodyblood.app.data.repository.GlucoseRepositoryImpl
import com.blodyblood.app.data.repository.PostMealTimerRepository
import com.blodyblood.app.data.repository.PostMealTimerRepositoryImpl
import com.blodyblood.app.data.repository.ReminderRepository
import com.blodyblood.app.data.repository.ReminderRepositoryImpl
import com.blodyblood.app.data.repository.SettingsRepository
import com.blodyblood.app.data.repository.SettingsRepositoryImpl
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Named
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): BlodyDatabase =
        Room.databaseBuilder(context, BlodyDatabase::class.java, "blodyblood.db")
            .addMigrations(BlodyDatabase.MIGRATION_1_2, BlodyDatabase.MIGRATION_2_3, BlodyDatabase.MIGRATION_3_4)
            .build()

    @Provides
    fun provideGlucoseRecordDao(db: BlodyDatabase): GlucoseRecordDao = db.glucoseRecordDao()

    @Provides
    fun provideReminderDao(db: BlodyDatabase): ReminderDao = db.reminderDao()

    @Provides
    fun provideFamilyMemberDao(db: BlodyDatabase): FamilyMemberDao = db.familyMemberDao()

    @Provides
    @Singleton
    fun providePreferencesDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            produceFile = { context.preferencesDataStoreFile("user_settings") },
        )

    @Provides
    @Singleton
    @Named(PostMealTimerRepositoryImpl.DATASTORE_NAME)
    fun providePostMealTimerDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            produceFile = { context.preferencesDataStoreFile(PostMealTimerRepositoryImpl.DATASTORE_NAME) },
        )
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds
    @Singleton
    abstract fun bindGlucoseRepository(impl: GlucoseRepositoryImpl): GlucoseRepository

    @Binds
    @Singleton
    abstract fun bindReminderRepository(impl: ReminderRepositoryImpl): ReminderRepository

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(impl: SettingsRepositoryImpl): SettingsRepository

    @Binds
    @Singleton
    abstract fun bindPostMealTimerRepository(impl: PostMealTimerRepositoryImpl): PostMealTimerRepository

    @Binds
    @Singleton
    abstract fun bindFamilyMemberRepository(impl: FamilyMemberRepositoryImpl): FamilyMemberRepository
}
