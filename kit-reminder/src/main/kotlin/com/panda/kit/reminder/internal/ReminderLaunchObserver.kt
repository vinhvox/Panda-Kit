package com.panda.kit.reminder.internal

import android.app.Activity
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.core.util.Consumer
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.panda.kit.reminder.PandaReminderController
import com.panda.kit.reminder.ReminderLaunchPayload

internal object ReminderLaunchObserver {
    internal fun observe(
        controller: PandaReminderController,
        activity: Activity,
        onPayload: (ReminderLaunchPayload) -> Unit,
    ) {
        controller.consumeLaunchPayload(activity.intent)?.let(onPayload)
        if (activity !is ComponentActivity) return
        if (activity.isFinishing || activity.isDestroyed) return

        val newIntentListener = Consumer<Intent> { incomingIntent ->
            activity.intent = incomingIntent
            controller.consumeLaunchPayload(incomingIntent)?.let(onPayload)
        }
        activity.addOnNewIntentListener(newIntentListener)
        activity.lifecycle.addObserver(
            object : LifecycleEventObserver {
                override fun onStateChanged(
                    source: LifecycleOwner,
                    event: Lifecycle.Event,
                ) {
                    if (event == Lifecycle.Event.ON_DESTROY) {
                        activity.removeOnNewIntentListener(newIntentListener)
                        source.lifecycle.removeObserver(this)
                    }
                }
            },
        )
    }
}
