package com.example.recetario.core.ai

import com.example.recetario.core.ai.domain.TranscriptionPrompt
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.FirebaseAIException
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import javax.inject.Inject

class GeminiRecipeTranscriber @Inject constructor(
    private val modelConfig: TranscriptionModelConfig,
) : RecipeTranscriber {

    override suspend fun transcribe(jpegPages: List<ByteArray>): String {
        require(jpegPages.isNotEmpty())
        val model = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = modelConfig.modelName(),
            generationConfig = generationConfig {
                responseMimeType = JSON_MIME_TYPE
                responseSchema = TranscriptionSchema.schema
                temperature = GEMINI_3_RECOMMENDED_TEMPERATURE
            },
            systemInstruction = content { text(TranscriptionPrompt.systemInstruction) },
        )
        val request = content {
            jpegPages.forEach { inlineData(it, JPEG_MIME_TYPE) }
            text(TranscriptionPrompt.userPrompt(jpegPages.size))
        }
        val response = try {
            model.generateContent(request)
        } catch (e: FirebaseAIException) {
            throw e.toAiFailure()
        }
        return response.text?.takeIf { it.isNotBlank() } ?: throw AiFailure.EmptyResponse()
    }

    private companion object {
        const val JSON_MIME_TYPE = "application/json"
        const val JPEG_MIME_TYPE = "image/jpeg"
        const val GEMINI_3_RECOMMENDED_TEMPERATURE = 1.0f
    }
}
