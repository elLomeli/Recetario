package com.example.recetario

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.example.recetario.core.ai.TranscriptionModelConfig
import com.example.recetario.core.ai.appCheckProviderFactory
import com.example.recetario.core.backup.BackupScheduler
import com.example.recetario.core.data.ApplicationScope
import com.example.recetario.core.data.RecipeRepository
import com.example.recetario.core.data.ScanRepository
import com.example.recetario.core.data.UserPreferencesRepository
import com.example.recetario.core.image.RecipePhotoStore
import com.google.firebase.Firebase
import com.google.firebase.appcheck.appCheck
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@HiltAndroidApp
class RecetarioApplication : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var scanRepository: ScanRepository

    @Inject
    lateinit var photoStore: RecipePhotoStore

    @Inject
    lateinit var preferences: UserPreferencesRepository

    @Inject
    lateinit var backupScheduler: BackupScheduler

    @Inject
    lateinit var transcriptionModelConfig: TranscriptionModelConfig

    @Inject
    lateinit var recipeRepository: RecipeRepository

    @Inject
    @ApplicationScope
    lateinit var applicationScope: CoroutineScope

    override fun onCreate() {
        super.onCreate()
        Firebase.appCheck.installAppCheckProviderFactory(appCheckProviderFactory())
        transcriptionModelConfig.refresh()
        applicationScope.launch { recipeRepository.deleteOrphanFiles() }
        applicationScope.launch { scanRepository.resume() }
        applicationScope.launch { photoStore.deleteTemporaryFiles() }
        applicationScope.launch {
            if (preferences.preferences.first().backup.account != null) backupScheduler.scheduleDaily()
        }
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()
}
