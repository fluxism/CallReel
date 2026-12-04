package com.kitsumed.shizucallrecorder.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class ShizukuCardStateTest {

    @Test
    fun notInstalledWhenMissingAndNotRunning() {
        assertEquals(
            ShizukuCardState.NOT_INSTALLED,
            resolveShizukuCardState(
                shizukuInstalled = false,
                shizukuRunning = false,
                shizukuPermissionGranted = false
            )
        )
    }

    @Test
    fun notInstalledEvenIfCachedPermissionFlagIsTrue() {
        assertEquals(
            ShizukuCardState.NOT_INSTALLED,
            resolveShizukuCardState(
                shizukuInstalled = false,
                shizukuRunning = false,
                shizukuPermissionGranted = true
            )
        )
    }

    @Test
    fun notRunningWhenInstalledButStopped() {
        assertEquals(
            ShizukuCardState.NOT_RUNNING,
            resolveShizukuCardState(
                shizukuInstalled = true,
                shizukuRunning = false,
                shizukuPermissionGranted = false
            )
        )
        assertEquals(
            ShizukuCardState.NOT_RUNNING,
            resolveShizukuCardState(
                shizukuInstalled = true,
                shizukuRunning = false,
                shizukuPermissionGranted = true
            )
        )
    }

    @Test
    fun permissionRequiredWhenRunningWithoutPermission() {
        assertEquals(
            ShizukuCardState.PERMISSION_REQUIRED,
            resolveShizukuCardState(
                shizukuInstalled = true,
                shizukuRunning = true,
                shizukuPermissionGranted = false
            )
        )
    }

    @Test
    fun grantedWhenRunningWithPermission() {
        assertEquals(
            ShizukuCardState.GRANTED,
            resolveShizukuCardState(
                shizukuInstalled = true,
                shizukuRunning = true,
                shizukuPermissionGranted = true
            )
        )
    }
}
