package com.example.recetario

import android.app.Application
import com.example.recetario.core.ai.TranscriptionModelConfig
import com.example.recetario.core.ai.appCheckProviderFactory
import com.example.recetario.core.data.ApplicationScope
import com.example.recetario.core.data.RecipeRepository
import com.google.firebase.Firebase
import com.google.firebase.appcheck.appCheck
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@HiltAndroidApp
class RecetarioApplication : Application() {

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
    }
}
