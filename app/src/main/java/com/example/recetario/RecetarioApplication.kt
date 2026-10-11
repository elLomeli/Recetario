package com.example.recetario

import android.app.Application
import com.example.recetario.core.ai.TranscriptionModelConfig
import com.example.recetario.core.ai.appCheckProviderFactory
import com.google.firebase.Firebase
import com.google.firebase.appcheck.appCheck
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class RecetarioApplication : Application() {

    @Inject
    lateinit var transcriptionModelConfig: TranscriptionModelConfig

    override fun onCreate() {
        super.onCreate()
        Firebase.appCheck.installAppCheckProviderFactory(appCheckProviderFactory())
        transcriptionModelConfig.refresh()
    }
}
