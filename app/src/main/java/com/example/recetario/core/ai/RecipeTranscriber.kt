package com.example.recetario.core.ai

interface RecipeTranscriber {
    suspend fun transcribe(jpegPages: List<ByteArray>): String
}
