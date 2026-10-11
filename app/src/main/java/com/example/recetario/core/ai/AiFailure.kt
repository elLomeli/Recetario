package com.example.recetario.core.ai

import com.example.recetario.core.quota.domain.QuotaErrorClassifier
import com.example.recetario.core.quota.domain.QuotaLimit
import com.google.firebase.ai.type.APINotConfiguredException
import com.google.firebase.ai.type.ContentBlockedException
import com.google.firebase.ai.type.FirebaseAIException
import com.google.firebase.ai.type.InvalidAPIKeyException
import com.google.firebase.ai.type.PromptBlockedException
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.ResponseStoppedException
import com.google.firebase.ai.type.ServiceDisabledException
import com.google.firebase.ai.type.UnsupportedUserLocationException

sealed class AiFailure(cause: Throwable? = null) : Exception(cause) {
    class Quota(val limit: QuotaLimit, cause: Throwable? = null) : AiFailure(cause)
    class DeviceNotVerified(cause: Throwable? = null) : AiFailure(cause)
    class NotConfigured(cause: Throwable? = null) : AiFailure(cause)
    class Rejected(cause: Throwable? = null) : AiFailure(cause)
    class Temporary(cause: Throwable? = null) : AiFailure(cause)
    class EmptyResponse : AiFailure()
}

private val appCheckPattern = Regex("""app\s*check|attestation""", RegexOption.IGNORE_CASE)

fun FirebaseAIException.toAiFailure(): AiFailure = when (this) {
    is QuotaExceededException -> AiFailure.Quota(QuotaErrorClassifier.classify(message), this)
    is PromptBlockedException, is ResponseStoppedException, is ContentBlockedException -> AiFailure.Rejected(this)
    is InvalidAPIKeyException, is ServiceDisabledException, is APINotConfiguredException,
    is UnsupportedUserLocationException -> AiFailure.NotConfigured(this)
    else -> if (appCheckPattern.containsMatchIn(message.orEmpty())) {
        AiFailure.DeviceNotVerified(this)
    } else {
        AiFailure.Temporary(this)
    }
}
