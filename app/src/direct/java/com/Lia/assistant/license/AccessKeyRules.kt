package com.Lia.assistant.license

data class LicenseEvaluation(
    val isActive: Boolean,
    val isExpired: Boolean,
    val statusText: String
)

object AccessKeyRules {
    fun evaluate(
        hasKey: Boolean,
        plan: String,
        expiresAtMs: Long,
        blocked: Boolean,
        configured: Boolean,
        nowMs: Long
    ): LicenseEvaluation {
        if (!configured) {
            return LicenseEvaluation(
                isActive = false,
                isExpired = false,
                statusText = "Licensing not configured"
            )
        }
        if (!hasKey) {
            return LicenseEvaluation(
                isActive = false,
                isExpired = false,
                statusText = "No access key activated"
            )
        }
        if (blocked) {
            return LicenseEvaluation(
                isActive = false,
                isExpired = false,
                statusText = "Access key blocked by administrator"
            )
        }
        if (expiresAtMs > 0L && nowMs > expiresAtMs) {
            return LicenseEvaluation(
                isActive = false,
                isExpired = true,
                statusText = "Access key expired"
            )
        }
        val cleanPlan = plan.ifBlank { "Direct Pro" }
        return LicenseEvaluation(
            isActive = true,
            isExpired = false,
            statusText = "$cleanPlan active"
        )
    }
}
