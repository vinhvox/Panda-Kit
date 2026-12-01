package com.panda.kit.permission.ui

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import com.panda.kit.core.PandaKit
import com.panda.kit.core.PandaKitLog
import com.panda.kit.permission.PandaPermissionConfig
import com.panda.kit.permission.PandaPermissionType
import com.panda.kit.permission.PermissionDialogContent
import com.panda.kit.permission.PermissionDialogStep
import com.panda.kit.permission.PermissionUiState
import com.panda.kit.permission.R
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException

internal object PermissionDialogStateResolver {
    private const val NO_RES_ID: Int = 0
    private const val LOG_TAG: String = "PermissionDialog"

    internal fun resolveActiveLocale(
        activity: Activity,
        config: PandaPermissionConfig,
    ): Locale {
        val providerLocale = try {
            config.localeProvider?.invoke(activity)
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            PandaKitLog.warn(
                tag = LOG_TAG,
                message = "Custom localeProvider threw an exception; falling back to Activity configuration locale.",
                throwable = throwable,
            )
            null
        }
        if (providerLocale != null) return providerLocale

        if (config.localeProvider == null) {
            val sharedLocale = PandaKit.resolveLocale(activity)
            if (sharedLocale != null) return sharedLocale
        }

        val configurationLocale = try {
            val configuration = activity.resources?.configuration
            if (configuration != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    val localeList = configuration.locales
                    if (!localeList.isEmpty) localeList.get(0) else null
                } else {
                    @Suppress("DEPRECATION")
                    configuration.locale
                }
            } else {
                null
            }
        } catch (throwable: Throwable) {
            if (throwable is CancellationException) throw throwable
            null
        }
        return configurationLocale ?: Locale.getDefault()
    }

    internal fun resolveLocalizedContext(
        activity: Activity,
        activeLocale: Locale,
    ): Context = try {
        val baseConfiguration = activity.resources?.configuration
        if (baseConfiguration != null) {
            val localizedConfiguration = Configuration(baseConfiguration).apply {
                setLocale(activeLocale)
            }
            activity.createConfigurationContext(localizedConfiguration) ?: activity
        } else {
            activity
        }
    } catch (throwable: Throwable) {
        if (throwable is CancellationException) throw throwable
        activity
    }

    internal fun resolveUiState(
        activity: Activity,
        config: PandaPermissionConfig,
        permission: PandaPermissionType,
        step: PermissionDialogStep,
        contentOverride: PermissionDialogContent?,
        activeLocale: Locale = resolveActiveLocale(activity = activity, config = config),
        localizedContext: Context = resolveLocalizedContext(activity = activity, activeLocale = activeLocale),
    ): PermissionUiState {
        val appName = resolveAppLabel(activity)
        val iconResId = contentOverride?.iconResId?.takeIf { it != NO_RES_ID }
            ?: R.drawable.pandakit_ic_perm_shield

        val badgeText = resolveText(
            localizedContext = localizedContext,
            explicitText = contentOverride?.badgeText,
            explicitResId = contentOverride?.badgeResId ?: NO_RES_ID,
            fallbackResId = if (step == PermissionDialogStep.SETTINGS_RATIONALE) {
                R.string.pandakit_perm_badge_settings
            } else {
                R.string.pandakit_perm_badge_disclosure
            },
        )

        val (defaultTitleRes, defaultDescRes) = resolveTitleAndDescResIds(permission)
        val title = resolveText(
            localizedContext = localizedContext,
            explicitText = contentOverride?.title,
            explicitResId = contentOverride?.titleResId ?: NO_RES_ID,
            fallbackResId = defaultTitleRes,
            formatArg = appName,
        )
        val description = resolveText(
            localizedContext = localizedContext,
            explicitText = contentOverride?.description,
            explicitResId = contentOverride?.descriptionResId ?: NO_RES_ID,
            fallbackResId = defaultDescRes,
            formatArg = appName,
        )

        val stepItems = if (contentOverride != null && contentOverride.stepItems.isNotEmpty()) {
            contentOverride.stepItems
        } else {
            resolveDefaultSteps(
                localizedContext = localizedContext,
                permission = permission,
                step = step,
                appName = appName,
            )
        }

        val stepsHeaderText = if (stepItems.isEmpty()) {
            ""
        } else {
            resolveText(
                localizedContext = localizedContext,
                explicitText = contentOverride?.stepsHeaderText,
                explicitResId = contentOverride?.stepsHeaderResId ?: NO_RES_ID,
                fallbackResId = R.string.pandakit_perm_steps_header,
            )
        }

        val confirmButtonText = resolveText(
            localizedContext = localizedContext,
            explicitText = contentOverride?.confirmButtonText,
            explicitResId = contentOverride?.confirmButtonResId ?: NO_RES_ID,
            fallbackResId = if (step == PermissionDialogStep.SETTINGS_RATIONALE) {
                R.string.pandakit_perm_btn_open_settings
            } else {
                R.string.pandakit_perm_btn_continue
            },
        )

        val cancelButtonText = resolveText(
            localizedContext = localizedContext,
            explicitText = contentOverride?.cancelButtonText,
            explicitResId = contentOverride?.cancelButtonResId ?: NO_RES_ID,
            fallbackResId = R.string.pandakit_perm_btn_cancel,
        )

        return PermissionUiState(
            permissionId = permission.id,
            step = step,
            iconResId = iconResId,
            badgeText = badgeText,
            title = title,
            description = description,
            stepsHeaderText = stepsHeaderText,
            stepItems = stepItems,
            confirmButtonText = confirmButtonText,
            cancelButtonText = cancelButtonText,
            iconContentDescription = safeString(localizedContext, R.string.pandakit_perm_icon_cd),
            isCancelable = contentOverride?.isCancelable ?: true,
            isSpecialAccess = permission.isSpecialSettingsAccess,
        )
    }

    private fun resolveTitleAndDescResIds(permission: PandaPermissionType): Pair<Int, Int> = when (permission) {
        PandaPermissionType.Notifications ->
            R.string.pandakit_perm_title_notifications to R.string.pandakit_perm_desc_notifications
        PandaPermissionType.Camera ->
            R.string.pandakit_perm_title_camera to R.string.pandakit_perm_desc_camera
        PandaPermissionType.RecordAudio ->
            R.string.pandakit_perm_title_record_audio to R.string.pandakit_perm_desc_record_audio
        PandaPermissionType.ReadContacts ->
            R.string.pandakit_perm_title_read_contacts to R.string.pandakit_perm_desc_read_contacts
        PandaPermissionType.FineLocation ->
            R.string.pandakit_perm_title_fine_location to R.string.pandakit_perm_desc_fine_location
        PandaPermissionType.CoarseLocation ->
            R.string.pandakit_perm_title_coarse_location to R.string.pandakit_perm_desc_coarse_location
        PandaPermissionType.MediaImages ->
            R.string.pandakit_perm_title_media_images to R.string.pandakit_perm_desc_media_images
        PandaPermissionType.MediaVideo ->
            R.string.pandakit_perm_title_media_video to R.string.pandakit_perm_desc_media_video
        PandaPermissionType.MediaVisual ->
            R.string.pandakit_perm_title_media_visual to R.string.pandakit_perm_desc_media_visual
        PandaPermissionType.MediaAudio ->
            R.string.pandakit_perm_title_media_audio to R.string.pandakit_perm_desc_media_audio
        is PandaPermissionType.CustomRuntime ->
            R.string.pandakit_perm_title_custom to R.string.pandakit_perm_desc_custom
        PandaPermissionType.AllFilesAccess ->
            R.string.pandakit_perm_title_all_files to R.string.pandakit_perm_desc_all_files
        PandaPermissionType.UsageStats ->
            R.string.pandakit_perm_title_usage_stats to R.string.pandakit_perm_desc_usage_stats
        PandaPermissionType.SystemOverlay ->
            R.string.pandakit_perm_title_system_overlay to R.string.pandakit_perm_desc_system_overlay
        PandaPermissionType.WriteSystemSettings ->
            R.string.pandakit_perm_title_write_settings to R.string.pandakit_perm_desc_write_settings
        PandaPermissionType.InstallUnknownApps ->
            R.string.pandakit_perm_title_install_apps to R.string.pandakit_perm_desc_install_apps
        PandaPermissionType.ExactAlarm ->
            R.string.pandakit_perm_title_exact_alarm to R.string.pandakit_perm_desc_exact_alarm
        PandaPermissionType.FullScreenIntent ->
            R.string.pandakit_perm_title_full_screen_intent to R.string.pandakit_perm_desc_full_screen_intent
        PandaPermissionType.NotificationListener ->
            R.string.pandakit_perm_title_notification_listener to R.string.pandakit_perm_desc_notification_listener
        PandaPermissionType.IgnoreBatteryOptimizations ->
            R.string.pandakit_perm_title_battery_opt to R.string.pandakit_perm_desc_battery_opt
    }

    private fun resolveDefaultSteps(
        localizedContext: Context,
        permission: PandaPermissionType,
        step: PermissionDialogStep,
        appName: String,
    ): List<String> {
        val stepPair: Pair<Int, Int>? = when (permission) {
            PandaPermissionType.AllFilesAccess ->
                R.string.pandakit_perm_step_all_files_1 to R.string.pandakit_perm_step_all_files_2
            PandaPermissionType.UsageStats ->
                R.string.pandakit_perm_step_usage_stats_1 to R.string.pandakit_perm_step_usage_stats_2
            PandaPermissionType.SystemOverlay ->
                R.string.pandakit_perm_step_system_overlay_1 to R.string.pandakit_perm_step_system_overlay_2
            PandaPermissionType.WriteSystemSettings ->
                R.string.pandakit_perm_step_write_settings_1 to R.string.pandakit_perm_step_write_settings_2
            PandaPermissionType.InstallUnknownApps ->
                R.string.pandakit_perm_step_install_apps_1 to R.string.pandakit_perm_step_install_apps_2
            PandaPermissionType.ExactAlarm ->
                R.string.pandakit_perm_step_exact_alarm_1 to R.string.pandakit_perm_step_exact_alarm_2
            PandaPermissionType.FullScreenIntent ->
                R.string.pandakit_perm_step_full_screen_intent_1 to R.string.pandakit_perm_step_full_screen_intent_2
            PandaPermissionType.NotificationListener ->
                R.string.pandakit_perm_step_notification_listener_1 to R.string.pandakit_perm_step_notification_listener_2
            PandaPermissionType.IgnoreBatteryOptimizations ->
                R.string.pandakit_perm_step_battery_opt_1 to R.string.pandakit_perm_step_battery_opt_2
            else -> if (step == PermissionDialogStep.SETTINGS_RATIONALE) {
                R.string.pandakit_perm_step_settings_rationale_1 to R.string.pandakit_perm_step_settings_rationale_2
            } else {
                null
            }
        }
        if (stepPair == null) return emptyList()
        return listOf(
            safeString(localizedContext, stepPair.first, appName),
            safeString(localizedContext, stepPair.second, appName),
        ).filter { it.isNotBlank() }
    }

    private fun resolveText(
        localizedContext: Context,
        explicitText: String?,
        explicitResId: Int,
        fallbackResId: Int,
        formatArg: String? = null,
    ): String {
        if (!explicitText.isNullOrBlank()) return explicitText
        if (explicitResId != NO_RES_ID) {
            return safeString(localizedContext, explicitResId, formatArg)
        }
        return safeString(localizedContext, fallbackResId, formatArg)
    }

    private fun safeString(
        context: Context,
        resId: Int,
        formatArg: String? = null,
    ): String = try {
        if (formatArg != null) {
            context.getString(resId, formatArg)
        } else {
            context.getString(resId)
        }
    } catch (throwable: Throwable) {
        if (throwable is CancellationException) throw throwable
        try {
            context.getString(resId)
        } catch (inner: Throwable) {
            if (inner is CancellationException) throw inner
            ""
        }
    }

    private fun resolveAppLabel(activity: Activity): String = try {
        val appInfo = activity.applicationInfo
        val label = activity.packageManager?.getApplicationLabel(appInfo)?.toString()?.trim().orEmpty()
        if (label.isNotBlank()) label else "App"
    } catch (throwable: Throwable) {
        if (throwable is CancellationException) throw throwable
        "App"
    }
}
