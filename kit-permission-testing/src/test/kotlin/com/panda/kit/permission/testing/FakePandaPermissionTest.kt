package com.panda.kit.permission.testing

import android.app.Activity
import android.content.ContextWrapper
import android.view.View
import com.panda.kit.core.PandaKitAnalytics
import com.panda.kit.core.PandaKitError
import com.panda.kit.core.PandaKitEventTracker
import com.panda.kit.core.PandaKitResult
import com.panda.kit.permission.DisclosurePolicy
import com.panda.kit.permission.MultiPermissionResult
import com.panda.kit.permission.PandaPermissionCallbacks
import com.panda.kit.permission.PandaPermissionDialogRenderer
import com.panda.kit.permission.PandaPermissionType
import com.panda.kit.permission.PermissionDialogStep
import com.panda.kit.permission.PermissionDismissSource
import com.panda.kit.permission.PermissionEvent
import com.panda.kit.permission.PermissionResult
import com.panda.kit.permission.PermissionStatus
import com.panda.kit.permission.PermissionUiActions
import com.panda.kit.permission.PermissionUiState
import com.panda.kit.permission.pandaPermissionConfig
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

public class FakePandaPermissionTest {
    private lateinit var fakePermission: FakePandaPermission
    private lateinit var stubContext: ContextWrapper
    private lateinit var stubActivity: Activity

    @Before
    public fun setUp() {
        PandaKitAnalytics.clearTrackers()
        fakePermission = FakePandaPermission()
        stubContext = ContextWrapper(null)
        stubActivity = Activity()
    }

    @After
    public fun tearDown() {
        PandaKitAnalytics.clearTrackers()
    }

    @Test
    public fun `runtime and special permissions resolve status and record requests`() {
        assertEquals(PermissionStatus.DENIED, fakePermission.checkStatus(stubContext, PandaPermissionType.Camera))
        assertFalse(fakePermission.isGranted(stubContext, PandaPermissionType.Camera))

        var cameraResult: PermissionResult? = null
        fakePermission.request(
            activity = stubActivity,
            permission = PandaPermissionType.Camera,
        ) { result ->
            cameraResult = result
        }

        assertEquals(
            PermissionResult(permission = PandaPermissionType.Camera, status = PermissionStatus.GRANTED),
            cameraResult,
        )
        assertEquals(PermissionStatus.GRANTED, fakePermission.checkStatus(stubContext, PandaPermissionType.Camera))
        assertTrue(fakePermission.isGranted(stubContext, PandaPermissionType.Camera))

        fakePermission.setNextRequestOutcome(
            permission = PandaPermissionType.AllFilesAccess,
            status = PermissionStatus.GRANTED,
            wasAutoReturnedFromSettings = true,
        )
        var storageResult: PermissionResult? = null
        fakePermission.request(
            activity = stubActivity,
            permission = PandaPermissionType.AllFilesAccess,
        ) { result ->
            storageResult = result
        }

        assertEquals(
            PermissionResult(
                permission = PandaPermissionType.AllFilesAccess,
                status = PermissionStatus.GRANTED,
                wasAutoReturnedFromSettings = true,
            ),
            storageResult,
        )
        assertEquals(
            listOf(PandaPermissionType.Camera, PandaPermissionType.AllFilesAccess),
            fakePermission.recordedRequests,
        )
        assertTrue(
            fakePermission.emittedEvents.any { event ->
                event is PermissionEvent.AutoReturnedFromSettings &&
                    event.permission == PandaPermissionType.AllFilesAccess
            },
        )
    }

    @Test
    public fun `partial grant on MediaVisual is treated as granted via isGrantedOrPartial`() {
        fakePermission.setStatus(PandaPermissionType.MediaVisual, PermissionStatus.PARTIAL_GRANTED)

        assertEquals(
            PermissionStatus.PARTIAL_GRANTED,
            fakePermission.checkStatus(stubContext, PandaPermissionType.MediaVisual),
        )
        assertTrue(fakePermission.isGranted(stubContext, PandaPermissionType.MediaVisual))

        var resolvedResult: PermissionResult? = null
        fakePermission.request(
            activity = stubActivity,
            permission = PandaPermissionType.MediaVisual,
        ) { result ->
            resolvedResult = result
        }

        val nonNullResult = requireNotNull(resolvedResult)
        assertTrue(nonNullResult.isGranted)
        assertTrue(nonNullResult.isPartialGrant)
        assertFalse(nonNullResult.isFullGrant)
        assertEquals(PermissionStatus.PARTIAL_GRANTED, nonNullResult.status)
    }

    @Test
    public fun `requestSuspend resolves in both immediate and interactiveDialogMode`() = runTest {
        val immediateResult = fakePermission.requestSuspend(
            activity = stubActivity,
            permission = PandaPermissionType.Notifications,
        )
        assertEquals(PermissionStatus.GRANTED, immediateResult.status)

        fakePermission.interactiveDialogMode = true
        val deferred = async {
            fakePermission.requestSuspend(
                activity = stubActivity,
                permission = PandaPermissionType.RecordAudio,
            )
        }
        testScheduler.runCurrent()

        assertTrue(fakePermission.isDisclosureShowing)
        fakePermission.simulateUserConfirm()

        val interactiveResult = deferred.await()
        assertFalse(fakePermission.isDisclosureShowing)
        assertEquals(PermissionStatus.GRANTED, interactiveResult.status)
        assertEquals(PandaPermissionType.RecordAudio, interactiveResult.permission)
    }

    @Test
    public fun `requestSuspend cancellation clears pending interactive disclosure`() = runTest {
        fakePermission.interactiveDialogMode = true
        val deferred = async {
            fakePermission.requestSuspend(
                activity = stubActivity,
                permission = PandaPermissionType.FineLocation,
            )
        }
        testScheduler.runCurrent()
        assertTrue(fakePermission.isDisclosureShowing)

        deferred.cancel()
        testScheduler.runCurrent()
        assertFalse(fakePermission.isDisclosureShowing)
    }

    @Test
    public fun `requestMultiple evaluates all permissions sequentially`() {
        fakePermission.setNextRequestOutcome(
            permission = PandaPermissionType.Camera,
            status = PermissionStatus.GRANTED,
        )
        fakePermission.setNextRequestOutcome(
            permission = PandaPermissionType.RecordAudio,
            status = PermissionStatus.PERMANENTLY_DENIED,
        )

        var multiResult: MultiPermissionResult? = null
        fakePermission.requestMultiple(
            activity = stubActivity,
            permissions = listOf(PandaPermissionType.Camera, PandaPermissionType.RecordAudio),
        ) { result ->
            multiResult = result
        }

        val resolved = requireNotNull(multiResult)
        assertFalse(resolved.areAllGranted)
        assertTrue(resolved.isAnyGranted)
        assertEquals(listOf(PandaPermissionType.RecordAudio), resolved.deniedPermissions)
        assertEquals(
            listOf(PandaPermissionType.Camera, PandaPermissionType.RecordAudio),
            fakePermission.recordedRequests,
        )

        fakePermission.interactiveDialogMode = true
        var interactiveMultiResult: MultiPermissionResult? = null
        fakePermission.requestMultiple(
            activity = stubActivity,
            permissions = listOf(PandaPermissionType.FineLocation, PandaPermissionType.SystemOverlay),
        ) { result ->
            interactiveMultiResult = result
        }

        assertTrue(fakePermission.isDisclosureShowing)
        fakePermission.simulateUserConfirm()
        assertTrue(fakePermission.isDisclosureShowing)
        fakePermission.simulateUserCancel(source = PermissionDismissSource.BACK_PRESS)

        assertFalse(fakePermission.isDisclosureShowing)
        val interactiveResolved = requireNotNull(interactiveMultiResult)
        assertEquals(
            PermissionStatus.GRANTED,
            interactiveResolved.results[PandaPermissionType.FineLocation]?.status,
        )
        assertEquals(
            PermissionStatus.DENIED,
            interactiveResolved.results[PandaPermissionType.SystemOverlay]?.status,
        )
    }

    @Test
    public fun `interactiveDialogMode confirm and cancel emit expected events and callbacks`() {
        val callbackLog = mutableListOf<String>()
        var externalFlowCount = 0

        fakePermission.interactiveDialogMode = true
        fakePermission.configure(
            context = stubContext,
            config = pandaPermissionConfig {
                callbacks = PandaPermissionCallbacks(
                    onDisclosureShown = { permission, step ->
                        callbackLog.add("shown:${permission.id}:${step.name}")
                    },
                    onDisclosureConfirmed = { permission, step ->
                        callbackLog.add("confirmed:${permission.id}:${step.name}")
                    },
                    onDisclosureCancelled = { permission, step, source ->
                        callbackLog.add("cancelled:${permission.id}:${step.name}:${source.name}")
                    },
                    onSettingsOpened = { permission ->
                        callbackLog.add("settings:${permission.id}")
                    },
                    onPermissionResult = { result ->
                        callbackLog.add("result:${result.permission.id}:${result.status.name}")
                    },
                )
                onBeforeExternalFlow = { externalFlowCount += 1 }
            },
        )

        fakePermission.setNextRequestOutcome(
            permission = PandaPermissionType.SystemOverlay,
            status = PermissionStatus.GRANTED,
            wasAutoReturnedFromSettings = true,
        )
        var overlayResult: PermissionResult? = null
        fakePermission.request(
            activity = stubActivity,
            permission = PandaPermissionType.SystemOverlay,
        ) { result ->
            overlayResult = result
        }

        assertTrue(fakePermission.isDisclosureShowing)
        fakePermission.simulateUserConfirm()

        assertFalse(fakePermission.isDisclosureShowing)
        assertEquals(1, fakePermission.openSettingsCallCount)
        assertEquals(1, externalFlowCount)
        assertEquals(PermissionStatus.GRANTED, overlayResult?.status)
        assertTrue(overlayResult?.wasAutoReturnedFromSettings == true)
        assertEquals(
            listOf(
                "shown:system_overlay:SETTINGS_RATIONALE",
                "confirmed:system_overlay:SETTINGS_RATIONALE",
                "settings:system_overlay",
                "result:system_overlay:GRANTED",
            ),
            callbackLog,
        )
        assertEquals(
            listOf(
                PermissionEvent.DisclosureShown(
                    permission = PandaPermissionType.SystemOverlay,
                    step = PermissionDialogStep.SETTINGS_RATIONALE,
                ),
                PermissionEvent.DisclosureAccepted(
                    permission = PandaPermissionType.SystemOverlay,
                    step = PermissionDialogStep.SETTINGS_RATIONALE,
                ),
                PermissionEvent.SettingsOpened(permission = PandaPermissionType.SystemOverlay),
                PermissionEvent.AutoReturnedFromSettings(
                    permission = PandaPermissionType.SystemOverlay,
                    elapsedMillis = 0L,
                ),
                PermissionEvent.ResultResolved(
                    result = PermissionResult(
                        permission = PandaPermissionType.SystemOverlay,
                        status = PermissionStatus.GRANTED,
                        wasAutoReturnedFromSettings = true,
                    ),
                ),
            ),
            fakePermission.emittedEvents,
        )

        callbackLog.clear()
        var contactsResult: PermissionResult? = null
        fakePermission.request(
            activity = stubActivity,
            permission = PandaPermissionType.ReadContacts,
        ) { result ->
            contactsResult = result
        }

        assertTrue(fakePermission.isDisclosureShowing)
        fakePermission.simulateUserCancel(source = PermissionDismissSource.TOUCH_OUTSIDE)

        assertFalse(fakePermission.isDisclosureShowing)
        assertEquals(PermissionStatus.DENIED, contactsResult?.status)
        assertEquals(
            listOf(
                "shown:read_contacts:PROMINENT_DISCLOSURE",
                "cancelled:read_contacts:PROMINENT_DISCLOSURE:TOUCH_OUTSIDE",
                "result:read_contacts:DENIED",
            ),
            callbackLog,
        )
    }

    @Test
    public fun `openSettings tracks calls and invokes callbacks`() {
        var beforeFlowCalls = 0
        val openedPermissions = mutableListOf<PandaPermissionType>()

        fakePermission.configure(
            context = stubContext,
            config = pandaPermissionConfig {
                onBeforeExternalFlow = { beforeFlowCalls += 1 }
                callbacks = PandaPermissionCallbacks(
                    onSettingsOpened = { permission -> openedPermissions.add(permission) },
                )
            },
        )

        val result = fakePermission.openSettings(stubContext, PandaPermissionType.ExactAlarm)

        assertEquals(PandaKitResult.Success(Unit), result)
        assertEquals(1, fakePermission.openSettingsCallCount)
        assertEquals(1, beforeFlowCalls)
        assertEquals(listOf(PandaPermissionType.ExactAlarm), openedPermissions)
        assertEquals(
            listOf(PermissionEvent.SettingsOpened(PandaPermissionType.ExactAlarm)),
            fakePermission.emittedEvents,
        )
    }

    @Test
    public fun `forcedError returns failure in openSettings and emits Error on request`() {
        val error = PandaKitError(
            code = PandaKitError.Code.PERMISSION_DENIED,
            message = "Simulated settings launch failure",
        )
        fakePermission.forcedError = error

        val settingsResult = fakePermission.openSettings(stubContext, PandaPermissionType.UsageStats)
        assertEquals(error, settingsResult.errorOrNull())
        assertEquals(0, fakePermission.openSettingsCallCount)

        var requestResult: PermissionResult? = null
        fakePermission.request(
            activity = stubActivity,
            permission = PandaPermissionType.Camera,
        ) { result ->
            requestResult = result
        }

        assertEquals(PermissionStatus.DENIED, requestResult?.status)
        assertEquals(
            listOf(PermissionEvent.Error(error), PermissionEvent.Error(error)),
            fakePermission.emittedEvents,
        )
    }

    @Test
    public fun `analytics events are forwarded to PandaKitAnalytics with configured prefix`() {
        val trackedEvents = mutableListOf<Pair<String, Map<String, Any>>>()
        PandaKitAnalytics.setTracker(
            PandaKitEventTracker { eventName, params ->
                trackedEvents.add(eventName to params)
            },
        )

        fakePermission.configure(
            context = stubContext,
            config = pandaPermissionConfig {
                isAnalyticsEnabled = true
                analyticsEventPrefix = "custom_perm"
            },
        )

        fakePermission.request(
            activity = stubActivity,
            permission = PandaPermissionType.Camera,
        ) { _ -> }

        assertEquals(2, trackedEvents.size)
        assertEquals("custom_perm_prompt_launched", trackedEvents[0].first)
        assertEquals("camera", trackedEvents[0].second["permission_id"])
        assertEquals("runtime_dialog", trackedEvents[0].second["launch_type"])
        assertEquals("custom_perm_result_resolved", trackedEvents[1].first)
        assertEquals("camera", trackedEvents[1].second["permission_id"])
        assertEquals("granted", trackedEvents[1].second["status"])
        assertEquals(false, trackedEvents[1].second["auto_returned"])

        trackedEvents.clear()
        fakePermission.requestMultiple(
            activity = stubActivity,
            permissions = listOf(PandaPermissionType.Camera, PandaPermissionType.RecordAudio),
        ) { _ -> }
        val batchEvent = trackedEvents.last()
        assertEquals("custom_perm_batch_resolved", batchEvent.first)
        assertEquals(2, batchEvent.second["total_count"])
        assertEquals(2, batchEvent.second["granted_count"])
        assertEquals(true, batchEvent.second["all_granted"])

        trackedEvents.clear()
        fakePermission.forcedError = PandaKitError(
            code = PandaKitError.Code.PERMISSION_DENIED,
            message = "Denied by test",
        )
        fakePermission.openSettings(stubContext, PandaPermissionType.Camera)
        assertEquals(1, trackedEvents.size)
        assertEquals("custom_perm_error", trackedEvents[0].first)
        assertEquals("permission_denied", trackedEvents[0].second["error_code"])
        assertEquals("Denied by test", trackedEvents[0].second["message"])
        fakePermission.forcedError = null

        trackedEvents.clear()
        fakePermission.configure(
            context = stubContext,
            config = pandaPermissionConfig {
                isAnalyticsEnabled = false
            },
        )
        fakePermission.openSettings(stubContext, PandaPermissionType.Camera)
        assertTrue(trackedEvents.isEmpty())
    }

    @Test
    public fun `reset and resetState clear state and inspectable properties`() {
        val renderer = object : PandaPermissionDialogRenderer {
            override fun createContentView(
                activity: Activity,
                stateFlow: StateFlow<PermissionUiState>,
                actions: PermissionUiActions,
            ): View = View(activity)
        }
        val config = pandaPermissionConfig {
            defaultDisclosurePolicy = DisclosurePolicy.ALWAYS
        }

        fakePermission.configure(stubContext, config)
        fakePermission.setDialogRenderer(renderer)
        fakePermission.setStatus(PandaPermissionType.Camera, PermissionStatus.GRANTED)
        fakePermission.openSettings(stubContext, PandaPermissionType.Camera)
        fakePermission.forcedError = PandaKitError(
            code = PandaKitError.Code.UNKNOWN,
            message = "temp error",
        )
        fakePermission.interactiveDialogMode = true

        assertSame(config, fakePermission.configuredConfig)
        assertSame(renderer, fakePermission.activeDialogRenderer)

        fakePermission.resetState(stubContext)
        assertEquals(1, fakePermission.resetCallCount)
        assertEquals(PermissionStatus.DENIED, fakePermission.checkStatus(stubContext, PandaPermissionType.Camera))
        assertSame(config, fakePermission.configuredConfig)

        fakePermission.reset()
        assertNull(fakePermission.configuredConfig)
        assertNull(fakePermission.activeDialogRenderer)
        assertNull(fakePermission.forcedError)
        assertFalse(fakePermission.interactiveDialogMode)
        assertFalse(fakePermission.isDisclosureShowing)
        assertEquals(0, fakePermission.openSettingsCallCount)
        assertEquals(0, fakePermission.resetCallCount)
        assertTrue(fakePermission.recordedRequests.isEmpty())
        assertTrue(fakePermission.emittedEvents.isEmpty())
    }
}
