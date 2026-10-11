package com.example.recetario.core.ai

import com.google.firebase.Firebase
import com.google.firebase.remoteconfig.remoteConfig
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TranscriptionModelConfig @Inject constructor() {

    private val remoteConfig by lazy { Firebase.remoteConfig }

    fun refresh() {
        remoteConfig.setDefaultsAsync(mapOf(MODEL_KEY to DEFAULT_MODEL))
        remoteConfig.fetchAndActivate()
    }

    fun modelName(): String =
        remoteConfig.getString(MODEL_KEY).takeIf { modelNamePattern.matches(it) } ?: DEFAULT_MODEL

    companion object {
        const val MODEL_KEY = "transcription_model"
        const val DEFAULT_MODEL = "gemini-3.8-flash"
        private val modelNamePattern = Regex("""gemini-[a-z0-9.-]{1,48}""")
    }
}
