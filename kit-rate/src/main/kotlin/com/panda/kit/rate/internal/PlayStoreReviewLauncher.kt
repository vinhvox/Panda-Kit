package com.panda.kit.rate.internal

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.google.android.play.core.review.ReviewManagerFactory
import com.panda.kit.core.PandaKit
import com.panda.kit.core.PandaKitError
import com.panda.kit.core.PandaKitLog
import com.panda.kit.core.PandaKitResult
import com.panda.kit.core.safePandaCatching
import com.panda.kit.rate.PandaRateConfig
import com.panda.kit.rate.StoreFlowType
import com.panda.kit.rate.StoreReviewMode
import java.lang.ref.WeakReference

internal class PlayStoreReviewLauncher {

    internal fun launchStoreReview(
        activity: Activity,
        config: PandaRateConfig,
        storeReviewMode: StoreReviewMode = config.storeReviewMode,
        onError: ((PandaKitError) -> Unit)? = null,
        onStoreFlowFinished: ((flowType: StoreFlowType, isSuccess: Boolean) -> Unit)? = null,
    ) {
        when (storeReviewMode) {
            StoreReviewMode.CALLBACK_ONLY -> return
            StoreReviewMode.PLAY_STORE_DIRECT -> {
                val storeResult = openPlayStoreListing(
                    context = activity,
                    customPackageName = config.customPackageNameForStore,
                    onBeforeExternalFlow = config.onBeforeExternalFlow,
                )
                storeResult.errorOrNull()?.let { error -> onError?.invoke(error) }
                onStoreFlowFinished?.invoke(
                    StoreFlowType.PLAY_STORE_LISTING,
                    storeResult is PandaKitResult.Success,
                )
            }
            StoreReviewMode.IN_APP_REVIEW_THEN_STORE -> {
                launchInAppReviewWithStoreFallback(
                    activity = activity,
                    config = config,
                    onError = onError,
                    onStoreFlowFinished = onStoreFlowFinished,
                )
            }
        }
    }

    internal fun openPlayStoreListing(
        context: Context,
        customPackageName: String,
        onBeforeExternalFlow: (() -> Unit)? = null,
    ): PandaKitResult<Unit> {
        val resolvedPackageName = customPackageName.trim().ifBlank { context.packageName.orEmpty().trim() }
        if (resolvedPackageName.isBlank()) {
            return PandaKitResult.Failure(
                PandaKitError(
                    code = PandaKitError.Code.INVALID_ARGUMENT,
                    message = "Cannot open Play Store listing because target package name is blank.",
                ),
            )
        }

        invokeBeforeExternalHookSafely(onBeforeExternalFlow)

        return openPlayStoreListingInternal(
            context = context,
            resolvedPackageName = resolvedPackageName,
        )
    }

    private fun launchInAppReviewWithStoreFallback(
        activity: Activity,
        config: PandaRateConfig,
        onError: ((PandaKitError) -> Unit)?,
        onStoreFlowFinished: ((flowType: StoreFlowType, isSuccess: Boolean) -> Unit)?,
    ) {
        val applicationContext = activity.applicationContext ?: activity
        val resolvedPackageName = config.customPackageNameForStore
            .trim()
            .ifBlank { applicationContext.packageName.orEmpty().trim() }

        invokeBeforeExternalHookSafely(config.onBeforeExternalFlow)

        if (activity.isFinishing || activity.isDestroyed) {
            fallbackToStoreListing(
                context = applicationContext,
                resolvedPackageName = resolvedPackageName,
                onError = onError,
                onStoreFlowFinished = onStoreFlowFinished,
            )
            return
        }

        val activityRef = WeakReference(activity)
        try {
            val reviewManager = ReviewManagerFactory.create(applicationContext)
            val requestTask = reviewManager.requestReviewFlow()
            requestTask.addOnCompleteListener { completedRequest ->
                try {
                    val currentActivity = activityRef.get()
                    val reviewInfo = if (completedRequest.isSuccessful) completedRequest.result else null
                    if (reviewInfo != null &&
                        currentActivity != null &&
                        !currentActivity.isFinishing &&
                        !currentActivity.isDestroyed
                    ) {
                        val launchTask = reviewManager.launchReviewFlow(currentActivity, reviewInfo)
                        launchTask.addOnCompleteListener { completedLaunch ->
                            if (completedLaunch.isSuccessful) {
                                onStoreFlowFinished?.invoke(StoreFlowType.IN_APP_REVIEW, true)
                            } else {
                                PandaKitLog.warn(
                                    tag = LOG_TAG,
                                    message = "Google Play launchReviewFlow failed; opening Play Store listing.",
                                    throwable = completedLaunch.exception,
                                )
                                val fallbackContext = resolveActiveContext(
                                    activityRef = activityRef,
                                    applicationContext = applicationContext,
                                )
                                fallbackToStoreListing(
                                    context = fallbackContext,
                                    resolvedPackageName = resolvedPackageName,
                                    onError = onError,
                                    onStoreFlowFinished = onStoreFlowFinished,
                                )
                            }
                        }
                    } else {
                        PandaKitLog.warn(
                            tag = LOG_TAG,
                            message = "Google Play requestReviewFlow unavailable; opening Play Store listing.",
                            throwable = completedRequest.exception,
                        )
                        val fallbackContext = resolveActiveContext(
                            activityRef = activityRef,
                            applicationContext = applicationContext,
                        )
                        fallbackToStoreListing(
                            context = fallbackContext,
                            resolvedPackageName = resolvedPackageName,
                            onError = onError,
                            onStoreFlowFinished = onStoreFlowFinished,
                        )
                    }
                } catch (throwable: Throwable) {
                    if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
                    PandaKitLog.warn(
                        tag = LOG_TAG,
                        message = "Error inside In-App Review callback; opening Play Store listing.",
                        throwable = throwable,
                    )
                    fallbackToStoreListing(
                        context = applicationContext,
                        resolvedPackageName = resolvedPackageName,
                        onError = onError,
                        onStoreFlowFinished = onStoreFlowFinished,
                    )
                }
            }
        } catch (throwable: Throwable) {
            if (throwable is kotlin.coroutines.cancellation.CancellationException) throw throwable
            PandaKitLog.warn(
                tag = LOG_TAG,
                message = "Failed to start Google Play In-App Review; opening Play Store listing.",
                throwable = throwable,
            )
            val fallbackContext = resolveActiveContext(
                activityRef = activityRef,
                applicationContext = applicationContext,
            )
            fallbackToStoreListing(
                context = fallbackContext,
                resolvedPackageName = resolvedPackageName,
                onError = onError,
                onStoreFlowFinished = onStoreFlowFinished,
            )
        }
    }

    private fun fallbackToStoreListing(
        context: Context,
        resolvedPackageName: String,
        onError: ((PandaKitError) -> Unit)?,
        onStoreFlowFinished: ((flowType: StoreFlowType, isSuccess: Boolean) -> Unit)?,
    ) {
        if (resolvedPackageName.isBlank()) {
            onError?.invoke(
                PandaKitError(
                    code = PandaKitError.Code.INVALID_ARGUMENT,
                    message = "Target package name for Play Store fallback is blank.",
                ),
            )
            onStoreFlowFinished?.invoke(StoreFlowType.PLAY_STORE_LISTING, false)
            return
        }
        val fallbackResult = openPlayStoreListingInternal(
            context = context,
            resolvedPackageName = resolvedPackageName,
        )
        fallbackResult.errorOrNull()?.let { error -> onError?.invoke(error) }
        onStoreFlowFinished?.invoke(
            StoreFlowType.PLAY_STORE_LISTING,
            fallbackResult is PandaKitResult.Success,
        )
    }

    private fun openPlayStoreListingInternal(
        context: Context,
        resolvedPackageName: String,
    ): PandaKitResult<Unit> {
        val marketIntent = buildViewIntent(
            context = context,
            uriString = "$MARKET_DETAILS_URI_PREFIX$resolvedPackageName",
        )
        return try {
            context.startActivity(marketIntent)
            PandaKitResult.Success(Unit)
        } catch (marketThrowable: Throwable) {
            if (marketThrowable is kotlin.coroutines.cancellation.CancellationException) throw marketThrowable
            PandaKitLog.info(
                tag = LOG_TAG,
                message = "Play Store market:// intent unavailable; falling back to HTTPS store URL.",
            )
            val webIntent = buildViewIntent(
                context = context,
                uriString = "$HTTPS_STORE_URI_PREFIX$resolvedPackageName",
            )
            safePandaCatching(defaultErrorCode = PandaKitError.Code.UNKNOWN) {
                context.startActivity(webIntent)
            }
        }
    }

    private fun buildViewIntent(
        context: Context,
        uriString: String,
    ): Intent {
        val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(uriString))
        val shouldAddNewTaskFlag = context !is Activity || context.isFinishing || context.isDestroyed
        if (shouldAddNewTaskFlag) {
            viewIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return viewIntent
    }

    private fun resolveActiveContext(
        activityRef: WeakReference<Activity>,
        applicationContext: Context,
    ): Context {
        val activeActivity = activityRef.get()
        return if (activeActivity != null && !activeActivity.isFinishing && !activeActivity.isDestroyed) {
            activeActivity
        } else {
            applicationContext
        }
    }

    private fun invokeBeforeExternalHookSafely(
        onBeforeExternalFlow: (() -> Unit)?,
    ) {
        PandaKit.invokeBeforeExternalFlowSafely(onBeforeExternalFlow)
    }

    private companion object {
        private const val MARKET_DETAILS_URI_PREFIX: String = "market://details?id="
        private const val HTTPS_STORE_URI_PREFIX: String = "https://play.google.com/store/apps/details?id="
        private const val LOG_TAG: String = "PandaRateReview"
    }
}
