package com.panda.kit.core

import androidx.annotation.Keep
import kotlin.coroutines.cancellation.CancellationException

@Keep
public sealed interface PandaKitResult<out T> {
    @Keep
    public data class Success<out T>(public val value: T) : PandaKitResult<T>

    @Keep
    public data class Failure(public val error: PandaKitError) : PandaKitResult<Nothing>

    public val isSuccess: Boolean
        get() = this is Success

    public val isFailure: Boolean
        get() = this is Failure

    public fun getOrNull(): T? = when (this) {
        is Success -> value
        is Failure -> null
    }

    public fun errorOrNull(): PandaKitError? = when (this) {
        is Success -> null
        is Failure -> error
    }
}

public inline fun <T, R> PandaKitResult<T>.fold(
    onSuccess: (T) -> R,
    onFailure: (PandaKitError) -> R,
): R = when (this) {
    is PandaKitResult.Success -> onSuccess(value)
    is PandaKitResult.Failure -> onFailure(error)
}

public inline fun <T, R> PandaKitResult<T>.map(
    transform: (T) -> R,
): PandaKitResult<R> = when (this) {
    is PandaKitResult.Success -> PandaKitResult.Success(transform(value))
    is PandaKitResult.Failure -> this
}

public inline fun <T> safePandaCatching(
    defaultErrorCode: PandaKitError.Code = PandaKitError.Code.UNKNOWN,
    block: () -> T,
): PandaKitResult<T> = try {
    PandaKitResult.Success(block())
} catch (throwable: Throwable) {
    if (throwable is CancellationException) throw throwable
    PandaKitResult.Failure(
        PandaKitError(
            code = defaultErrorCode,
            message = throwable.message ?: throwable::class.java.simpleName,
            cause = throwable,
        ),
    )
}
