package com.example.recetario.core.data.model

enum class ScanJobState(val key: String) {
    Pending("pendiente"),
    Processing("procesando"),
    WaitingQuota("esperando_cuota"),
    ReadyForReview("por_revisar"),
    Error("error");

    companion object {
        fun fromKey(key: String?): ScanJobState = entries.firstOrNull { it.key == key } ?: Pending
    }
}
