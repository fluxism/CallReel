/*
 * CallReel: Call and video call recording powered through ADB/Shizuku.
 *  Copyright (C) 2026-present fluxism
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 *
 *  This file was added by the CallReel fork.
 */

package com.kitsumed.shizucallrecorder.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kitsumed.shizucallrecorder.R
import com.kitsumed.shizucallrecorder.security.PinManager
import com.kitsumed.shizucallrecorder.ui.common.CallReelLogoMark
import kotlinx.coroutines.delay

/**
 * Full-screen PIN lock gate presented on app launch / resume when CallReel Pro PIN protection is enabled.
 */
@Composable
fun PinLockScreen(
    onVerifyPin: (String) -> Boolean,
    onUnlocked: () -> Unit,
    modifier: Modifier = Modifier
) {
    var enteredPin by remember { mutableStateOf("") }
    var failedAttempts by remember { mutableIntStateOf(0) }
    var cooldownSeconds by remember { mutableIntStateOf(0) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val wrongPinMsg = stringResource(R.string.pin_error_incorrect)

    LaunchedEffect(cooldownSeconds) {
        if (cooldownSeconds > 0) {
            delay(1_000L)
            cooldownSeconds--
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 28.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 28.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(30.dp)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CallReelLogoMark(
                        width = 28.dp,
                        height = 18.dp,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = stringResource(R.string.pin_lock_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = if (cooldownSeconds > 0) {
                        stringResource(R.string.pin_lock_cooldown, cooldownSeconds)
                    } else {
                        stringResource(R.string.pin_lock_subtitle)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (cooldownSeconds > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(28.dp))

                PinDotsRow(
                    enteredLength = enteredPin.length,
                    isError = errorMessage != null
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = errorMessage.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Medium,
                    minLines = 1
                )
            }

            PinKeypad(
                enabled = cooldownSeconds == 0,
                onDigit = { digit ->
                    if (enteredPin.length < PinManager.PIN_LENGTH) {
                        errorMessage = null
                        val updated = enteredPin + digit
                        enteredPin = updated
                        if (updated.length == PinManager.PIN_LENGTH) {
                            if (onVerifyPin(updated)) {
                                failedAttempts = 0
                                errorMessage = null
                                onUnlocked()
                            } else {
                                failedAttempts++
                                enteredPin = ""
                                if (failedAttempts >= PinManager.MAX_ATTEMPTS_BEFORE_COOLDOWN) {
                                    failedAttempts = 0
                                    cooldownSeconds = PinManager.COOLDOWN_SECONDS
                                    errorMessage = null
                                } else {
                                    errorMessage = wrongPinMsg
                                }
                            }
                        }
                    }
                },
                onBackspace = {
                    if (enteredPin.isNotEmpty()) {
                        enteredPin = enteredPin.dropLast(1)
                        errorMessage = null
                    }
                }
            )

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

enum class PinSetupMode {
    CREATE,
    CHANGE,
    DISABLE
}

/**
 * Guided PIN setup / change / disable modal dialog launched from Settings → Security.
 */
@Composable
fun PinSetupDialog(
    mode: PinSetupMode,
    onVerifyCurrentPin: (String) -> Boolean,
    onPinConfirmed: (String) -> Unit,
    onPinDisabled: () -> Unit,
    onDismiss: () -> Unit
) {
    // 0 = verify current PIN, 1 = enter new PIN, 2 = confirm new PIN
    var step by remember(mode) {
        mutableIntStateOf(if (mode == PinSetupMode.CREATE) 1 else 0)
    }
    var firstPin by remember { mutableStateOf("") }
    var enteredPin by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val wrongPinMsg = stringResource(R.string.pin_error_incorrect)
    val mismatchMsg = stringResource(R.string.pin_error_mismatch)

    val title = when (step) {
        0 -> if (mode == PinSetupMode.DISABLE) stringResource(R.string.pin_disable_title) else stringResource(R.string.pin_verify_current_title)
        1 -> stringResource(R.string.pin_create_title)
        else -> stringResource(R.string.pin_confirm_title)
    }

    val subtitle = when (step) {
        0 -> stringResource(R.string.pin_verify_current_subtitle)
        1 -> stringResource(R.string.pin_create_subtitle)
        else -> stringResource(R.string.pin_confirm_subtitle)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(22.dp))

                PinDotsRow(
                    enteredLength = enteredPin.length,
                    isError = errorMessage != null
                )

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = errorMessage.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    minLines = 1
                )

                Spacer(modifier = Modifier.height(12.dp))

                PinKeypad(
                    enabled = true,
                    keySizeDp = 64,
                    onDigit = { digit ->
                        if (enteredPin.length < PinManager.PIN_LENGTH) {
                            errorMessage = null
                            val updated = enteredPin + digit
                            enteredPin = updated
                            if (updated.length == PinManager.PIN_LENGTH) {
                                when (step) {
                                    0 -> {
                                        if (onVerifyCurrentPin(updated)) {
                                            enteredPin = ""
                                            if (mode == PinSetupMode.DISABLE) {
                                                onPinDisabled()
                                            } else {
                                                step = 1
                                            }
                                        } else {
                                            enteredPin = ""
                                            errorMessage = wrongPinMsg
                                        }
                                    }
                                    1 -> {
                                        firstPin = updated
                                        enteredPin = ""
                                        step = 2
                                    }
                                    else -> {
                                        if (updated == firstPin) {
                                            onPinConfirmed(updated)
                                        } else {
                                            firstPin = ""
                                            enteredPin = ""
                                            step = 1
                                            errorMessage = mismatchMsg
                                        }
                                    }
                                }
                            }
                        }
                    },
                    onBackspace = {
                        if (enteredPin.isNotEmpty()) {
                            enteredPin = enteredPin.dropLast(1)
                            errorMessage = null
                        }
                    }
                )

                Spacer(modifier = Modifier.height(10.dp))

                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.general_cancel))
                }
            }
        }
    }
}

@Composable
private fun PinDotsRow(
    enteredLength: Int,
    isError: Boolean
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(PinManager.PIN_LENGTH) { index ->
            val filled = index < enteredLength
            val dotColor by animateColorAsState(
                targetValue = when {
                    isError -> MaterialTheme.colorScheme.error
                    filled -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.surfaceVariant
                },
                animationSpec = tween(150),
                label = "pinDotColor"
            )
            val borderColor = if (isError) {
                MaterialTheme.colorScheme.error
            } else if (filled) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }

            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(dotColor)
                    .border(1.5.dp, borderColor, CircleShape)
            )
        }
    }
}

@Composable
private fun PinKeypad(
    enabled: Boolean,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    keySizeDp: Int = 72
) {
    val rows = listOf(
        listOf('1', '2', '3'),
        listOf('4', '5', '6'),
        listOf('7', '8', '9')
    )

    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                row.forEach { digit ->
                    PinKeyButton(
                        sizeDp = keySizeDp,
                        enabled = enabled,
                        onClick = { onDigit(digit) }
                    ) {
                        Text(
                            text = digit.toString(),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            Spacer(modifier = Modifier.size(keySizeDp.dp))
            PinKeyButton(
                sizeDp = keySizeDp,
                enabled = enabled,
                onClick = { onDigit('0') }
            ) {
                Text(
                    text = "0",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            PinKeyButton(
                sizeDp = keySizeDp,
                enabled = enabled,
                isTonal = false,
                onClick = onBackspace
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Backspace,
                    contentDescription = stringResource(R.string.pin_backspace),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

@Composable
private fun PinKeyButton(
    sizeDp: Int,
    enabled: Boolean,
    onClick: () -> Unit,
    isTonal: Boolean = true,
    content: @Composable () -> Unit
) {
    val bgColor = if (isTonal) {
        MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = if (enabled) 0.85f else 0.4f)
    } else {
        MaterialTheme.colorScheme.background.copy(alpha = 0f)
    }

    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(bgColor)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}
