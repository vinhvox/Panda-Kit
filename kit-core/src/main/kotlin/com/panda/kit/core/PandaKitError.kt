package com.panda.kit.core

import androidx.annotation.Keep

@Keep
public data class PandaKitError(
    public val code: Code,
    public val message: String,
    public val cause: Throwable? = null,
) {
    @Keep
    public enum class Code {
        INVALID_ARGUMENT,
        INVALID_JSON,
        PERMISSION_DENIED,
        STORAGE_ERROR,
        SCHEDULE_ERROR,
        UNKNOWN,
    }
}
