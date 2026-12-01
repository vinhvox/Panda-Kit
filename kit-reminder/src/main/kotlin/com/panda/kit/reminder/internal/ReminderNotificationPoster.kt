package com.panda.kit.reminder.internal

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.panda.kit.core.PandaKitError
import com.panda.kit.core.PandaKitLog
import com.panda.kit.reminder.PandaReminderConfig
import com.panda.kit.reminder.R
import com.panda.kit.reminder.ReminderDisplayType
import com.panda.kit.reminder.ReminderEvent
import com.panda.kit.reminder.ReminderIntentHelper
import com.panda.kit.reminder.ReminderLaunchPayload
import com.panda.kit.reminder.ReminderSchedule
import com.panda.kit.reminder.ui.FullscreenReminderActivity
import java.util.Locale

internal data class NotificationPostRequest(
    val scheduleId: Int,
    val title: String,
    val content: String,
    val buttonText: String,
    val imageUrl: String,
    val backgroundUrl: String,
    val fallbackImageResId: Int?,
    val event: String,
    val displayType: ReminderDisplayType,
)

internal class ReminderNotificationPoster(context: Context) {
    private val appContext: Context = context.applicationContext

    internal fun postScheduleNotification(
        schedule: ReminderSchedule,
        persistedConfig: PersistedReminderConfig,
    ): Boolean = postNotification(
        postRequest = NotificationPostRequest(
            scheduleId = schedule.id,
            title = schedule.title,
            content = schedule.content,
            buttonText = schedule.buttonText,
            imageUrl = schedule.imageUrl,
            backgroundUrl = schedule.backgroundUrl,
            fallbackImageResId = schedule.fallbackImageResId,
            event = schedule.event,
            displayType = schedule.displayType,
        ),
        persistedConfig = persistedConfig,
    )

    internal fun postV2Notification(
        item: V2ContentItem,
        persistedConfig: PersistedReminderConfig,
    ): Boolean = postNotification(
        postRequest = NotificationPostRequest(
            scheduleId = item.id,
            title = item.title,
            content = item.content,
            buttonText = item.buttonText,
            imageUrl = item.imageUrl,
            backgroundUrl = item.backgroundUrl,
            fallbackImageResId = null,
            event = item.event,
            displayType = item.displayType,
        ),
        persistedConfig = persistedConfig,
    )

    @SuppressLint("MissingPermission")
    private fun postNotification(
        postRequest: NotificationPostRequest,
        persistedConfig: PersistedReminderConfig,
    ): Boolean {
        if (!canPostNotifications(appContext)) {
            PandaKitLog.debug(
                tag = TAG,
                message = "Skipping reminder notification id=${postRequest.scheduleId}: permission not granted.",
            )
            ReminderInternalContract.trackReminderAnalytics(
                persistedConfig = persistedConfig,
                suffix = ReminderInternalContract.ANALYTICS_SUFFIX_SKIPPED_PERMISSION,
                params = mapOf(
                    ReminderInternalContract.PARAM_SCHEDULE_ID to postRequest.scheduleId,
                    ReminderInternalContract.PARAM_EVENT to postRequest.event,
                    ReminderInternalContract.PARAM_REASON to "post_notifications_denied",
                ),
            )
            return false
        }

        val resolvedChannelId = persistedConfig.channelId
            .ifBlank { PandaReminderConfig.DEFAULT_CHANNEL_ID }
        val resolvedChannelName = persistedConfig.channelName
            .ifBlank { PandaReminderConfig.DEFAULT_CHANNEL_NAME }
        ensureNotificationChannel(
            channelId = resolvedChannelId,
            channelName = resolvedChannelName,
            channelDescription = persistedConfig.channelDescription,
        )

        val smallIconResId = if (persistedConfig.smallIconResId != 0) {
            persistedConfig.smallIconResId
        } else {
            R.drawable.pandakit_ic_notification_bell
        }

        val notificationId = if (persistedConfig.shouldCoalesceNotifications) {
            ReminderInternalContract.COALESCED_NOTIFICATION_ID
        } else {
            ReminderInternalContract.NOTIFICATION_ID_BASE +
                (postRequest.scheduleId and SCHEDULE_ID_POSITIVE_MASK)
        }

        val contentPendingIntent = buildContentPendingIntent(
            postRequest = postRequest,
            persistedConfig = persistedConfig,
            notificationId = notificationId,
        )

        val shouldLaunchFullScreen = postRequest.displayType == ReminderDisplayType.FULL_SCREEN &&
            canUseFullScreenIntent(appContext)
        val fullscreenPendingIntent = if (shouldLaunchFullScreen) {
            buildFullscreenPendingIntent(
                postRequest = postRequest,
                persistedConfig = persistedConfig,
                notificationId = notificationId,
            )
        } else {
            null
        }
        val isFullScreenAttached = fullscreenPendingIntent != null

        val notificationBuilder = NotificationCompat.Builder(appContext, resolvedChannelId)
            .setSmallIcon(smallIconResId)
            .setContentTitle(postRequest.title)
            .setContentText(postRequest.content)
            .setStyle(NotificationCompat.BigTextStyle().bigText(postRequest.content))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)

        if (contentPendingIntent != null) {
            notificationBuilder.setContentIntent(contentPendingIntent)
        }
        if (fullscreenPendingIntent != null) {
            notificationBuilder.setFullScreenIntent(fullscreenPendingIntent, true)
        }

        val isPosted = try {
            NotificationManagerCompat.from(appContext).notify(
                notificationId,
                notificationBuilder.build(),
            )
            true
        } catch (throwable: Throwable) {
            if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
            PandaKitLog.error(
                tag = TAG,
                message = "Failed to post reminder notification id=${postRequest.scheduleId}.",
                throwable = throwable,
            )
            val error = PandaKitError(
                code = PandaKitError.Code.SCHEDULE_ERROR,
                message = throwable.message ?: "Failed to post reminder notification id=${postRequest.scheduleId}.",
                cause = throwable,
            )
            ReminderInternalContract.dispatchEvent(ReminderEvent.Error(error))
            ReminderInternalContract.trackReminderError(persistedConfig, error)
            false
        }
        if (!isPosted) return false

        ReminderInternalContract.dispatchEvent(
            ReminderEvent.Displayed(
                scheduleId = postRequest.scheduleId,
                event = postRequest.event,
                displayType = postRequest.displayType,
                isFullScreenLaunched = isFullScreenAttached,
            ),
        )
        ReminderInternalContract.trackReminderAnalytics(
            persistedConfig = persistedConfig,
            suffix = ReminderInternalContract.ANALYTICS_SUFFIX_DISPLAYED,
            params = mapOf(
                ReminderInternalContract.PARAM_SCHEDULE_ID to postRequest.scheduleId,
                ReminderInternalContract.PARAM_EVENT to postRequest.event,
                ReminderInternalContract.PARAM_DISPLAY_TYPE to postRequest.displayType.name.lowercase(Locale.ROOT),
                ReminderInternalContract.PARAM_FULL_SCREEN_LAUNCHED to isFullScreenAttached,
            ),
        )
        invokeOnNotificationPostedSafely(postRequest)
        return true
    }

    private fun invokeOnNotificationPostedSafely(postRequest: NotificationPostRequest) {
        val callback = ReminderInternalContract.activeRuntimeConfig.get().callbacks.onNotificationPosted
            ?: return
        try {
            callback.invoke(postRequest.scheduleId, postRequest.event, postRequest.displayType)
        } catch (throwable: Throwable) {
            if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
            PandaKitLog.warn(
                tag = TAG,
                message = "Host onNotificationPosted callback threw for id=${postRequest.scheduleId}.",
                throwable = throwable,
            )
        }
    }

    private fun ensureNotificationChannel(
        channelId: String,
        channelName: String,
        channelDescription: String,
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val notificationManager = appContext.getSystemService(Context.NOTIFICATION_SERVICE)
            as? NotificationManager ?: return
        try {
            val channel = NotificationChannel(
                channelId,
                channelName,
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = channelDescription
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            notificationManager.createNotificationChannel(channel)
        } catch (throwable: Throwable) {
            if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
            PandaKitLog.warn(
                tag = TAG,
                message = "Failed to create notification channel id=$channelId.",
                throwable = throwable,
            )
        }
    }

    private fun buildContentPendingIntent(
        postRequest: NotificationPostRequest,
        persistedConfig: PersistedReminderConfig,
        notificationId: Int,
    ): PendingIntent? {
        val launchPayload = ReminderLaunchPayload(
            isFromReminder = true,
            event = postRequest.event,
            scheduleId = postRequest.scheduleId,
        )
        val targetIntent = resolveTargetActivityIntent(
            targetActivityClassName = persistedConfig.targetActivityClassName,
            launchPayload = launchPayload,
        ) ?: return null
        targetIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        ReminderIntentHelper.attachLaunchExtras(
            intent = targetIntent,
            scheduleId = postRequest.scheduleId,
            event = postRequest.event,
        )
        return try {
            PendingIntent.getActivity(
                appContext,
                notificationId,
                targetIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        } catch (throwable: Throwable) {
            if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
            PandaKitLog.warn(
                tag = TAG,
                message = "Failed to build content PendingIntent for id=${postRequest.scheduleId}.",
                throwable = throwable,
            )
            null
        }
    }

    private fun buildFullscreenPendingIntent(
        postRequest: NotificationPostRequest,
        persistedConfig: PersistedReminderConfig,
        notificationId: Int,
    ): PendingIntent? {
        val resolvedFallbackImageResId = when {
            postRequest.fallbackImageResId != null && postRequest.fallbackImageResId != 0 ->
                postRequest.fallbackImageResId
            persistedConfig.defaultPlaceholderImageResId != 0 ->
                persistedConfig.defaultPlaceholderImageResId
            else -> R.drawable.pandakit_img_reminder_placeholder
        }
        val resolvedBackgroundResId = if (persistedConfig.defaultBackgroundResId != 0) {
            persistedConfig.defaultBackgroundResId
        } else {
            R.drawable.pandakit_bg_full_screen
        }

        val fullscreenPayload = FullscreenPayload(
            scheduleId = postRequest.scheduleId,
            title = postRequest.title,
            content = postRequest.content,
            buttonText = postRequest.buttonText.ifBlank { ReminderSchedule.DEFAULT_BUTTON_TEXT },
            imageUrl = postRequest.imageUrl,
            backgroundUrl = postRequest.backgroundUrl,
            fallbackImageResId = resolvedFallbackImageResId,
            defaultBackgroundResId = resolvedBackgroundResId,
            targetActivityClassName = persistedConfig.targetActivityClassName,
            event = postRequest.event,
            notificationId = notificationId,
        )
        val fullscreenIntent = Intent(appContext, FullscreenReminderActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_NO_USER_ACTION,
            )
        }
        ReminderInternalContract.putFullscreenPayload(
            intent = fullscreenIntent,
            payload = fullscreenPayload,
        )
        return try {
            PendingIntent.getActivity(
                appContext,
                notificationId + FULLSCREEN_REQUEST_CODE_OFFSET,
                fullscreenIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        } catch (throwable: Throwable) {
            if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
            PandaKitLog.warn(
                tag = TAG,
                message = "Failed to build fullscreen PendingIntent for id=${postRequest.scheduleId}.",
                throwable = throwable,
            )
            null
        }
    }

    private fun resolveTargetActivityIntent(
        targetActivityClassName: String,
        launchPayload: ReminderLaunchPayload,
    ): Intent? {
        val intentFactory = ReminderInternalContract.activeRuntimeConfig.get().intentFactory
        if (intentFactory != null) {
            val customIntent = try {
                intentFactory.createTargetIntent(appContext, launchPayload)
            } catch (throwable: Throwable) {
                if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
                PandaKitLog.warn(
                    tag = TAG,
                    message = "Host intentFactory threw for id=${launchPayload.scheduleId}; falling back.",
                    throwable = throwable,
                )
                null
            }
            if (customIntent != null) {
                return customIntent
            }
        }

        if (targetActivityClassName.isNotBlank()) {
            try {
                val targetClass = Class.forName(targetActivityClassName)
                return Intent(appContext, targetClass)
            } catch (throwable: Throwable) {
                if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
                PandaKitLog.warn(
                    tag = TAG,
                    message = "Unable to resolve target activity $targetActivityClassName; falling back to launcher intent.",
                    throwable = throwable,
                )
            }
        }
        return try {
            appContext.packageManager.getLaunchIntentForPackage(appContext.packageName)
        } catch (throwable: Throwable) {
            if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
            null
        }
    }

    companion object {
        private const val TAG: String = "ReminderNotificationPoster"
        private const val SCHEDULE_ID_POSITIVE_MASK: Int = 0x0FFF_FFFF
        private const val FULLSCREEN_REQUEST_CODE_OFFSET: Int = 10_000_000

        internal fun canPostNotifications(context: Context): Boolean {
            val appContext = context.applicationContext
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val hasRuntimePermission = try {
                    ContextCompat.checkSelfPermission(
                        appContext,
                        Manifest.permission.POST_NOTIFICATIONS,
                    ) == PackageManager.PERMISSION_GRANTED
                } catch (throwable: Throwable) {
                    if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
                    false
                }
                if (!hasRuntimePermission) return false
            }
            return try {
                NotificationManagerCompat.from(appContext).areNotificationsEnabled()
            } catch (throwable: Throwable) {
                if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
                false
            }
        }

        internal fun canUseFullScreenIntent(context: Context): Boolean {
            val appContext = context.applicationContext
            return try {
                NotificationManagerCompat.from(appContext).canUseFullScreenIntent()
            } catch (throwable: Throwable) {
                if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
                false
            }
        }
    }
}
