package com.example.recetario.core.data.model

import java.time.Instant

enum class ScanError(val key: String) {
    DeviceNotVerified("dispositivo_no_verificado"),
    NotConfigured("sin_configurar"),
    NoFreeTier("sin_cuota_gratuita"),
    Rejected("rechazado"),
    Unreadable("ilegible"),
    PagesMissing("paginas_faltantes");

    companion object {
        fun fromKey(key: String?): ScanError? = entries.firstOrNull { it.key == key }
    }
}

data class ScanJob(
    val id: Long,
    val state: ScanJobState,
    val pages: List<StoredFile>,
    val resultJson: String? = null,
    val error: ScanError? = null,
    val retryAt: Instant? = null,
    val createdAt: Instant = Instant.EPOCH,
)
