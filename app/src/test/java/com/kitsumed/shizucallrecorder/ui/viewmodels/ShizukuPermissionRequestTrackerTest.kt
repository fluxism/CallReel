package com.kitsumed.shizucallrecorder.ui.viewmodels

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShizukuPermissionRequestTrackerTest {

    @Test
    fun normalGrantCallbackClearsPendingWithoutIssue() {
        val tracker = ShizukuPermissionRequestTracker()

        assertNull(tracker.onRequestStarting(shouldShowRationale = false))
        tracker.onHostPaused()
        assertTrue(tracker.shouldVerifyOnResume())

        assertNull(tracker.onPermissionResultCallback(granted = true, shouldShowRationale = false))
        assertFalse(tracker.shouldVerifyOnResume())
        assertNull(tracker.onResumeVerificationComplete(hasPermission = false, shouldShowRationale = false))
    }

    @Test
    fun singleNormalDenyDoesNotShowRecoveryDialog() {
        val tracker = ShizukuPermissionRequestTracker()

        assertNull(tracker.onRequestStarting(shouldShowRationale = false))
        tracker.onHostPaused()

        assertNull(tracker.onPermissionResultCallback(granted = false, shouldShowRationale = false))
        assertFalse(tracker.shouldVerifyOnResume())
    }

    @Test
    fun permanentDenialDetectedBeforePrompting() {
        val tracker = ShizukuPermissionRequestTracker()

        assertEquals(
            ShizukuPermissionIssue.PERMANENTLY_DENIED,
            tracker.onRequestStarting(shouldShowRationale = true)
        )
        assertFalse(tracker.shouldVerifyOnResume())
    }

    @Test
    fun permanentDenialDetectedFromCallback() {
        val tracker = ShizukuPermissionRequestTracker()

        assertNull(tracker.onRequestStarting(shouldShowRationale = false))
        tracker.onHostPaused()

        assertEquals(
            ShizukuPermissionIssue.PERMANENTLY_DENIED,
            tracker.onPermissionResultCallback(granted = false, shouldShowRationale = true)
        )
    }

    @Test
    fun droppedConfirmationAfterPauseAndResumeReportsConfirmationNotReceived() {
        val tracker = ShizukuPermissionRequestTracker()

        assertNull(tracker.onRequestStarting(shouldShowRationale = false))
        tracker.onHostPaused()
        assertTrue(tracker.shouldVerifyOnResume())

        assertEquals(
            ShizukuPermissionIssue.CONFIRMATION_NOT_RECEIVED,
            tracker.onResumeVerificationComplete(hasPermission = false, shouldShowRationale = false)
        )
        assertFalse(tracker.shouldVerifyOnResume())
    }

    @Test
    fun grantedWithoutCallbackDoesNotReportIssue() {
        val tracker = ShizukuPermissionRequestTracker()

        assertNull(tracker.onRequestStarting(shouldShowRationale = false))
        tracker.onHostPaused()
        assertTrue(tracker.shouldVerifyOnResume())

        assertNull(
            tracker.onResumeVerificationComplete(hasPermission = true, shouldShowRationale = false)
        )
    }

    @Test
    fun lateCallbackDuringResumeGraceWindowCancelsFalsePositive() {
        val tracker = ShizukuPermissionRequestTracker()

        assertNull(tracker.onRequestStarting(shouldShowRationale = false))
        tracker.onHostPaused()
        assertTrue(tracker.shouldVerifyOnResume())

        // Callback arrives before the grace delay completes.
        assertNull(tracker.onPermissionResultCallback(granted = true, shouldShowRationale = false))
        assertNull(
            tracker.onResumeVerificationComplete(hasPermission = false, shouldShowRationale = false)
        )
    }

    @Test
    fun resumeWithoutPriorPauseDoesNotTriggerVerification() {
        val tracker = ShizukuPermissionRequestTracker()

        assertNull(tracker.onRequestStarting(shouldShowRationale = false))
        assertFalse(tracker.shouldVerifyOnResume())
    }

    @Test
    fun dispatchFailureReportsRequestFailed() {
        val tracker = ShizukuPermissionRequestTracker()

        assertNull(tracker.onRequestStarting(shouldShowRationale = false))
        assertEquals(ShizukuPermissionIssue.REQUEST_FAILED, tracker.onRequestDispatchFailed())
        assertFalse(tracker.shouldVerifyOnResume())
    }
}
