package com.example.recetario.core.database

import android.content.Context
import androidx.room.Room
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
    fun provideDatabase(@ApplicationContext context: Context): RecetarioDatabase =
        Room.databaseBuilder(context, RecetarioDatabase::class.java, RecetarioDatabase.NAME)
            .addMigrations(MIGRATION_1_2)
            .addCallback(CreateDefaultCookbook)
            .build()

    @Provides
    fun provideRecipeDao(database: RecetarioDatabase): RecipeDao = database.recipeDao()

    @Provides
    fun provideScanDao(database: RecetarioDatabase): ScanDao = database.scanDao()
}
