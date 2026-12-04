/*
 * CallReel: Call and video call recording powered through ADB/Shizuku.
 *  Copyright (C) 2026-present kitsumed (Med), fluxism
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.kitsumed.shizucallrecorder.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val DarkColorScheme = darkColorScheme(
    primary = CallReelVioletLight,
    onPrimary = CallReelOnVioletDark,
    primaryContainer = CallReelVioletContainerDark,
    onPrimaryContainer = CallReelLilacContainer,

    secondary = Color(0xFFC8C3E6),
    onSecondary = Color(0xFF2F2B47),
    secondaryContainer = Color(0xFF2B2845),
    onSecondaryContainer = CallReelOffWhite,

    tertiary = Color(0xFFFFB4AE),
    onTertiary = Color(0xFF680008),

    background = CallReelDarkBg,
    onBackground = CallReelOffWhite,
    surface = CallReelDarkSurface,
    onSurface = CallReelOffWhite,
    onSurfaceVariant = CallReelMutedOffWhite,
    surfaceContainerLowest = CallReelDarkBg,
    surfaceContainerLow = CallReelDarkSurfaceLow,
    surfaceContainer = CallReelDarkSurfaceContainer,
    surfaceContainerHigh = CallReelDarkSurfaceHigh,
    outline = CallReelOutlineDark,
    outlineVariant = Color(0xFF34314F)
)

private val LightColorScheme = lightColorScheme(
    primary = CallReelViolet,
    onPrimary = White,
    primaryContainer = CallReelLilacContainer,
    onPrimaryContainer = CallReelDeepVioletText,

    secondary = Color(0xFF5D577A),
    onSecondary = White,
    secondaryContainer = CallReelLightSurfaceContainer,
    onSecondaryContainer = CallReelInk,

    tertiary = CallReelCoralRecord,
    onTertiary = White,

    background = CallReelLightBg,
    onBackground = CallReelInk,
    surface = CallReelLightSurface,
    onSurface = CallReelInk,
    onSurfaceVariant = CallReelMutedInk,
    surfaceContainerLowest = White,
    surfaceContainerLow = CallReelLightSurfaceLow,
    surfaceContainer = CallReelLightSurfaceContainer,
    surfaceContainerHigh = CallReelLightSurfaceHigh,
    outline = CallReelOutlineLight,
    outlineVariant = Color(0xFFE2DEF2)
)

@Composable
fun ShizuCallRecorderTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val insetsController = WindowCompat.getInsetsController(window, view)
                insetsController.isAppearanceLightStatusBars = !darkTheme
                insetsController.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
