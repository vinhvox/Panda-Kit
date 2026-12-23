package com.panda.kit.update

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.panda.kit.core.PandaKit
import com.panda.kit.core.PandaKitBrandColors
import com.panda.kit.core.PandaKitError
import com.panda.kit.core.PandaKitResult
import com.panda.kit.update.internal.UpdatePolicyCodec
import com.panda.kit.update.ui.UpdateDialogThemeStyler
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Locale

public class UpdateQuickSetupTest {

    private val context: Context = ContextWrapper(null)

    @Before
    public fun setUp() {
        PandaKit.reset()
    }

    @After
    public fun tearDown() {
        PandaKit.reset()
    }

    @Test
    public fun `configure DSL builds config with brandColor and languageTag providers`() {
        val controller = RecordingUpdateController()
        val accentColor = 0xFF1E88E5.toInt()

        controller.configure(context) {
            brandColor(accentColor)
            languageTag { "  vi-VN  " }
        }

        val firstConfig = requireNotNull(controller.configuredConfig)
        assertEquals(PandaUpdateStyle.brand(accentColor), firstConfig.style)
        assertEquals(Locale.forLanguageTag("vi-VN"), firstConfig.localeProvider?.invoke(context))

        controller.configure(context) {
            languageTagWithContext { "fr-FR" }
        }
        val secondConfig = requireNotNull(controller.configuredConfig)
        assertEquals(Locale.forLanguageTag("fr-FR"), secondConfig.localeProvider?.invoke(context))
    }

    @Test
    public fun `syncRemoteConfig handles null, blank, exception, and valid json`() {
        val controller = RecordingUpdateController()
        var capturedKey: String? = null

        val nullResult = controller.syncRemoteConfig(context = context) { key ->
            capturedKey = key
            null
        }
        assertEquals(PandaUpdateConfig.DEFAULT_REMOTE_CONFIG_KEY, capturedKey)
        assertTrue(nullResult is PandaKitResult.Success)
        assertNull(nullResult.getOrNull())
        assertEquals(0, controller.applyRemoteConfigCalls)

        val blankResult = controller.syncRemoteConfig(context = context, key = "custom_key") { key ->
            capturedKey = key
            "   "
        }
        assertEquals("custom_key", capturedKey)
        assertTrue(blankResult is PandaKitResult.Success)
        assertNull(blankResult.getOrNull())
        assertEquals(0, controller.applyRemoteConfigCalls)

        val failureResult = controller.syncRemoteConfig(context = context) {
            throw IllegalStateException("Remote config unavailable")
        }
        assertTrue(failureResult is PandaKitResult.Failure)
        assertEquals(PandaKitError.Code.UNKNOWN, failureResult.errorOrNull()?.code)

        val validJson = """
            {
                "enabled": true,
                "latest_version_code": 42,
                "latest_version_name": "2.1.0",
                "mode": "flexible"
            }
        """.trimIndent()
        val successResult = controller.syncRemoteConfig(context = context) { validJson }
        assertTrue(successResult is PandaKitResult.Success)
        assertEquals(1, controller.applyRemoteConfigCalls)
        assertEquals("2.1.0", successResult.getOrNull()?.latestVersionName)
    }

    @Test
    public fun `PandaUpdateStyle brand derives border, button, and contrast text colors`() {
        val darkAccent = 0xFF1D4ED8.toInt()
        val darkBrandStyle = PandaUpdateStyle.brand(darkAccent)
        assertEquals(PandaKitBrandColors.withAlpha(darkAccent, 0x4D), darkBrandStyle.dialogBorderColor)
        assertEquals(darkAccent, darkBrandStyle.primaryButtonColor)
        assertEquals(PandaKitBrandColors.contrastTextOn(darkAccent), darkBrandStyle.primaryButtonTextColor)

        val lightAccent = 0xFFFDE047.toInt()
        val lightBrandStyle = PandaUpdateStyle.brand(lightAccent)
        assertEquals(PandaKitBrandColors.withAlpha(lightAccent, 0x4D), lightBrandStyle.dialogBorderColor)
        assertEquals(lightAccent, lightBrandStyle.primaryButtonColor)
        assertEquals(PandaKitBrandColors.contrastTextOn(lightAccent), lightBrandStyle.primaryButtonTextColor)
    }

    @Test
    public fun `bindTo checks once on initial start and resumes on subsequent resume`() {
        val controller = RecordingUpdateController()
        val activity = TestLifecycleActivity()

        controller.bindTo(activity)
        controller.bindTo(activity)

        activity.registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        activity.registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        assertEquals(1, controller.checkAndShowCalls)
        assertEquals(0, controller.resumePendingCalls)

        // Initial ON_RESUME immediately after initial ON_START is skipped
        activity.registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        assertEquals(0, controller.resumePendingCalls)

        // Background and foreground cycle: does not re-check, does resume pending update
        activity.registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        activity.registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        activity.registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        assertEquals(1, controller.checkAndShowCalls)

        activity.registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        assertEquals(1, controller.resumePendingCalls)

        activity.registry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        assertEquals(0, activity.registry.observerCount)
    }

    @Test
    public fun `PandaKit setup provides shared locale, external flow hook, and brand style fallback`() {
        val sharedAccent = 0xFF0EA5E9.toInt()
        var sharedHookCount = 0
        var moduleHookCount = 0

        PandaKit.setup {
            brandColor = sharedAccent
            languageTag { "ja-JP" }
            onBeforeExternalFlow = { sharedHookCount++ }
        }

        assertEquals(Locale.forLanguageTag("ja-JP"), PandaKit.resolveLocale(context))

        PandaKit.invokeBeforeExternalFlowSafely(null)
        assertEquals(1, sharedHookCount)
        assertEquals(0, moduleHookCount)

        PandaKit.invokeBeforeExternalFlowSafely { moduleHookCount++ }
        assertEquals(1, sharedHookCount)
        assertEquals(1, moduleHookCount)

        val sharedBrandStyle = PandaKit.sharedConfig.brandColor?.let(PandaUpdateStyle::brand)
        val mergedWithOverride = UpdateDialogThemeStyler.mergeStyles(
            baseStyle = PandaUpdateStyle(),
            overrideStyle = sharedBrandStyle,
        ).let { base ->
            UpdateDialogThemeStyler.mergeStyles(
                baseStyle = base,
                overrideStyle = PandaUpdateStyle(primaryButtonColor = 0xFF112233.toInt()),
            )
        }
        assertEquals(PandaKitBrandColors.withAlpha(sharedAccent, 0x4D), mergedWithOverride.dialogBorderColor)
        assertEquals(0xFF112233.toInt(), mergedWithOverride.primaryButtonColor)
        assertEquals(PandaKitBrandColors.contrastTextOn(sharedAccent), mergedWithOverride.primaryButtonTextColor)
    }

    private class TestLifecycleActivity : Activity(), LifecycleOwner {
        val registry: LifecycleRegistry = LifecycleRegistry.createUnsafe(this)

        override val lifecycle: Lifecycle
            get() = registry
    }

    private class RecordingUpdateController : PandaUpdateController {
        var configuredConfig: PandaUpdateConfig? = null
        var applyRemoteConfigCalls: Int = 0
        var checkAndShowCalls: Int = 0
        var resumePendingCalls: Int = 0

        override fun configure(
            context: Context,
            config: PandaUpdateConfig,
        ) {
            configuredConfig = config
        }

        override fun setDialogRenderer(renderer: PandaUpdateDialogRenderer?) = Unit

        override fun applyRemoteConfig(
            context: Context,
            remoteConfigJson: String,
        ): PandaKitResult<UpdatePolicy> {
            applyRemoteConfigCalls++
            return UpdatePolicyCodec.decodePolicy(remoteConfigJson)
        }

        override fun setPolicy(
            context: Context,
            policy: UpdatePolicy,
        ) = Unit

        override fun evaluateEligibility(
            context: Context,
            installedVersionCodeOverride: Long?,
        ): UpdateEvaluation = UpdateEvaluation(
            installedVersionCode = 1L,
            requirement = UpdateRequirement.None,
        )

        override fun checkAndShow(
            activity: Activity,
            contentOverride: UpdateDialogContent?,
            onUpdateClicked: ((priorityMode: UpdatePriorityMode) -> Unit)?,
            onCancelled: (() -> Unit)?,
        ): PandaKitResult<Boolean> {
            checkAndShowCalls++
            return PandaKitResult.Success(false)
        }

        override fun showDialog(
            activity: Activity,
            priorityMode: UpdatePriorityMode,
            contentOverride: UpdateDialogContent?,
            onUpdateClicked: ((priorityMode: UpdatePriorityMode) -> Unit)?,
            onCancelled: (() -> Unit)?,
        ): PandaKitResult<Boolean> = PandaKitResult.Success(false)

        override fun resumePendingUpdateIfNeeded(activity: Activity): PandaKitResult<Boolean> {
            resumePendingCalls++
            return PandaKitResult.Success(false)
        }

        override fun completeFlexibleUpdate(context: Context): PandaKitResult<Unit> = PandaKitResult.Success(Unit)

        override fun openPlayStoreListing(context: Context): PandaKitResult<Unit> = PandaKitResult.Success(Unit)

        override fun skipCurrentLatestVersion(context: Context) = Unit

        override fun setEnabled(
            context: Context,
            isEnabled: Boolean,
        ) = Unit

        override fun readStatus(context: Context): UpdateStatusSnapshot = UpdateStatusSnapshot(
            isEnabled = true,
            installedVersionCode = 1L,
            activePolicy = UpdatePolicy(),
            appLaunchCount = 0,
            dismissCount = 0,
            skippedVersionCode = 0L,
            lastShownAtMillis = 0L,
            isFlexibleUpdateDownloaded = false,
        )

        override fun resetState(context: Context) = Unit
    }
}
