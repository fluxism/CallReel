package com.kitsumed.shizucallrecorder.ui.screens

import com.kitsumed.shizucallrecorder.integrations.shizuku.ShizukuConnectionManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
        // Running binder (e.g., Shizuku Next stealth or Sui) is never reported as not installed
        assertEquals(
            ShizukuCardState.PERMISSION_REQUIRED,
            resolveShizukuCardState(
                shizukuInstalled = false,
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
        assertEquals(
            ShizukuCardState.GRANTED,
            resolveShizukuCardState(
                shizukuInstalled = false,
                shizukuRunning = true,
                shizukuPermissionGranted = true
            )
        )
    }

    @Test
    fun resolveShizukuPackageDetectsShizukuNextStealthAndPrefersLaunchableCopy() {
        val stealthPkg = "com.custom.shizuku.next.stealth"
        assertEquals(
            stealthPkg,
            ShizukuConnectionManager.resolveShizukuPackage(
                permissionPackage = null,
                binderHandlerPackages = listOf("moe.shizuku.privileged.api", stealthPkg),
                knownInstalledPackages = listOf("moe.shizuku.privileged.api"),
                hasLauncherIntent = { it == stealthPkg }
            )
        )
    }

    @Test
    fun resolveShizukuPackageDetectsShizukuPlusFork() {
        assertEquals(
            "af.shizuku.plus.api",
            ShizukuConnectionManager.resolveShizukuPackage(
                permissionPackage = null,
                binderHandlerPackages = listOf("af.shizuku.plus.api"),
                knownInstalledPackages = listOf("af.shizuku.plus.api"),
                hasLauncherIntent = { it == "af.shizuku.plus.api" }
            )
        )
    }

    @Test
    fun resolveShizukuPackagePrefersShizukuPlusOverNonLaunchableCompatHub() {
        assertEquals(
            "af.shizuku.plus.api",
            ShizukuConnectionManager.resolveShizukuPackage(
                permissionPackages = listOf("moe.shizuku.privileged.api", "af.shizuku.plus.api"),
                binderHandlerPackages = listOf("moe.shizuku.privileged.api", "af.shizuku.plus.api"),
                knownInstalledPackages = listOf("moe.shizuku.privileged.api", "af.shizuku.plus.api"),
                hasLauncherIntent = { it == "af.shizuku.plus.api" }
            )
        )
    }

    @Test
    fun resolveShizukuPackageDetectsStandaloneShizukuPlusByPermission() {
        assertEquals(
            "af.shizuku.plus.api",
            ShizukuConnectionManager.resolveShizukuPackage(
                permissionPackages = listOf("af.shizuku.plus.api"),
                binderHandlerPackages = emptyList(),
                knownInstalledPackages = emptyList(),
                hasLauncherIntent = { it == "af.shizuku.plus.api" }
            )
        )
    }

    @Test
    fun resolveShizukuPackageReturnsNullWhenNoneInstalled() {
        assertNull(
            ShizukuConnectionManager.resolveShizukuPackage(
                permissionPackage = null,
                binderHandlerPackages = emptyList(),
                knownInstalledPackages = emptyList(),
                hasLauncherIntent = { false }
            )
        )
    }
}
