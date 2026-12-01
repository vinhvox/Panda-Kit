package com.panda.kit.update.internal

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.savedstate.SavedStateRegistry
import com.panda.kit.update.PandaUpdateController
import java.util.Collections
import java.util.WeakHashMap

internal object UpdateActivityLifecycleBinder {
    private const val SAVED_STATE_KEY: String = "pandakit_update_bound_state"
    private const val KEY_HAS_CHECKED_INITIAL_LAUNCH: String = "hasCheckedInitialLaunch"

    private val boundActivities: MutableSet<Activity> =
        Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap<Activity, Boolean>()))

    internal fun bind(
        controller: PandaUpdateController,
        activity: Activity,
    ) {
        if (!boundActivities.add(activity)) return

        when (activity) {
            is ComponentActivity -> bindComponentActivity(controller = controller, activity = activity)
            is LifecycleOwner -> bindLifecycleOwnerActivity(
                controller = controller,
                activity = activity,
                lifecycleOwner = activity,
            )
            else -> {
                if (!activity.isFinishing && !activity.isDestroyed) {
                    controller.checkAndShow(activity = activity)
                }
            }
        }
    }

    private fun bindComponentActivity(
        controller: PandaUpdateController,
        activity: ComponentActivity,
    ) {
        val savedStateRegistry = activity.savedStateRegistry
        val restoredBundle = savedStateRegistry.consumeRestoredStateForKey(SAVED_STATE_KEY)
        var hasCheckedInitialLaunch = restoredBundle?.getBoolean(KEY_HAS_CHECKED_INITIAL_LAUNCH, false) ?: false
        var skipNextResumeCheck = false

        val savedStateProvider = SavedStateRegistry.SavedStateProvider {
            Bundle().apply {
                putBoolean(KEY_HAS_CHECKED_INITIAL_LAUNCH, hasCheckedInitialLaunch)
            }
        }
        savedStateRegistry.registerSavedStateProvider(SAVED_STATE_KEY, savedStateProvider)

        val observer = object : LifecycleEventObserver {
            override fun onStateChanged(
                source: LifecycleOwner,
                event: Lifecycle.Event,
            ) {
                when (event) {
                    Lifecycle.Event.ON_START -> {
                        if (!hasCheckedInitialLaunch) {
                            hasCheckedInitialLaunch = true
                            skipNextResumeCheck = true
                            controller.checkAndShow(activity = activity)
                        }
                    }
                    Lifecycle.Event.ON_RESUME -> {
                        if (skipNextResumeCheck) {
                            skipNextResumeCheck = false
                        } else {
                            controller.resumePendingUpdateIfNeeded(activity = activity)
                        }
                    }
                    Lifecycle.Event.ON_DESTROY -> {
                        activity.lifecycle.removeObserver(this)
                        savedStateRegistry.unregisterSavedStateProvider(SAVED_STATE_KEY)
                        boundActivities.remove(activity)
                    }
                    else -> Unit
                }
            }
        }
        activity.lifecycle.addObserver(observer)
    }

    private fun bindLifecycleOwnerActivity(
        controller: PandaUpdateController,
        activity: Activity,
        lifecycleOwner: LifecycleOwner,
    ) {
        var hasCheckedInitialLaunch = false
        var skipNextResumeCheck = false

        val observer = object : LifecycleEventObserver {
            override fun onStateChanged(
                source: LifecycleOwner,
                event: Lifecycle.Event,
            ) {
                when (event) {
                    Lifecycle.Event.ON_START -> {
                        if (!hasCheckedInitialLaunch) {
                            hasCheckedInitialLaunch = true
                            skipNextResumeCheck = true
                            controller.checkAndShow(activity = activity)
                        }
                    }
                    Lifecycle.Event.ON_RESUME -> {
                        if (skipNextResumeCheck) {
                            skipNextResumeCheck = false
                        } else {
                            controller.resumePendingUpdateIfNeeded(activity = activity)
                        }
                    }
                    Lifecycle.Event.ON_DESTROY -> {
                        lifecycleOwner.lifecycle.removeObserver(this)
                        boundActivities.remove(activity)
                    }
                    else -> Unit
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
    }
}
