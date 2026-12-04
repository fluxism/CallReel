/*
 * CallReel: Call and video call recording powered through ADB/Shizuku.
 *  Copyright (C) 2026-present fluxism
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 *
 *  This file was added by the CallReel fork.
 */

package com.kitsumed.shizucallrecorder.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Geometric connected CR monogram matching the CallReel brand logo.
 */
@Composable
fun CallReelLogoMark(
    modifier: Modifier = Modifier,
    width: Dp = 34.dp,
    height: Dp = 23.dp,
    color: Color = LocalContentColor.current
) {
    Canvas(modifier = modifier.size(width = width, height = height)) {
        val sx = size.width / 42f
        val sy = size.height / 28f
        val strokeWidth = 3.5f * ((sx + sy) / 2f)

        // Connected C + R bowl + inner stem
        val outerPath = Path().apply {
            moveTo(18.5f * sx, 15.5f * sy)
            lineTo(18.5f * sx, 23.5f * sy)
            lineTo(10.5f * sx, 23.5f * sy)
            cubicTo(6.2f * sx, 23.5f * sy, 3.5f * sx, 20.8f * sy, 3.5f * sx, 16.8f * sy)
            lineTo(3.5f * sx, 11.2f * sy)
            cubicTo(3.5f * sx, 7.2f * sy, 6.2f * sx, 4.5f * sy, 10.5f * sx, 4.5f * sy)
            lineTo(30.5f * sx, 4.5f * sy)
            cubicTo(34.8f * sx, 4.5f * sy, 37.5f * sx, 6.8f * sy, 37.5f * sx, 10.0f * sy)
            cubicTo(37.5f * sx, 13.2f * sy, 34.8f * sx, 15.5f * sy, 30.5f * sx, 15.5f * sy)
            lineTo(18.5f * sx, 15.5f * sy)
            close()
        }

        // Angled R leg with crisp flat foot
        val legPath = Path().apply {
            moveTo(21.2f * sx, 15.5f * sy)
            lineTo(28.0f * sx, 22.6f * sy)
            cubicTo(28.6f * sx, 23.2f * sy, 29.3f * sx, 23.5f * sy, 30.1f * sx, 23.5f * sy)
            lineTo(37.5f * sx, 23.5f * sy)
        }

        drawPath(
            path = outerPath,
            color = color,
            style = Stroke(width = strokeWidth, join = StrokeJoin.Miter)
        )
        drawPath(
            path = legPath,
            color = color,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt, join = StrokeJoin.Round)
        )
    }
}
