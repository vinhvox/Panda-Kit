package com.panda.kit.core

import android.util.Log
import java.util.concurrent.atomic.AtomicReference

public fun interface PandaKitLogger {
    public fun log(
        level: Level,
        tag: String,
        message: String,
        throwable: Throwable?,
    )

    public enum class Level {
        DEBUG,
        INFO,
        WARN,
        ERROR,
    }
}

public object PandaKitLog {
    @Volatile
    public var isEnabled: Boolean = false

    private val customLoggerRef: AtomicReference<PandaKitLogger?> = AtomicReference(null)

    public fun setLogger(logger: PandaKitLogger?) {
        customLoggerRef.set(logger)
    }

    public fun debug(tag: String, message: String) {
        emit(level = PandaKitLogger.Level.DEBUG, tag = tag, message = message, throwable = null)
    }

    public fun info(tag: String, message: String) {
        emit(level = PandaKitLogger.Level.INFO, tag = tag, message = message, throwable = null)
    }

    public fun warn(tag: String, message: String, throwable: Throwable? = null) {
        emit(level = PandaKitLogger.Level.WARN, tag = tag, message = message, throwable = throwable)
    }

    public fun error(tag: String, message: String, throwable: Throwable? = null) {
        emit(level = PandaKitLogger.Level.ERROR, tag = tag, message = message, throwable = throwable)
    }

    private fun emit(
        level: PandaKitLogger.Level,
        tag: String,
        message: String,
        throwable: Throwable?,
    ) {
        val customLogger = customLoggerRef.get()
        if (customLogger != null) {
            try {
                customLogger.log(level = level, tag = tag, message = message, throwable = throwable)
            } catch (loggerThrowable: Throwable) {
                if (loggerThrowable is kotlin.coroutines.cancellation.CancellationException) throw loggerThrowable
                // Never allow a faulty host logger to crash SDK flows.
            }
            return
        }
        if (!isEnabled && level != PandaKitLogger.Level.ERROR) return
        try {
            when (level) {
                PandaKitLogger.Level.DEBUG -> Log.d(tag, message)
                PandaKitLogger.Level.INFO -> Log.i(tag, message)
                PandaKitLogger.Level.WARN -> Log.w(tag, message, throwable)
                PandaKitLogger.Level.ERROR -> Log.e(tag, message, throwable)
            }
        } catch (logThrowable: Throwable) {
            if (logThrowable is kotlin.coroutines.cancellation.CancellationException) throw logThrowable
            // Unit test JVM stubs without returnDefaultValues or restricted environments.
        }
    }
}
