/*
 * ShizuCallRecorder: FOSS Call recording powered through ADB/Shizuku!
 *  Copyright (C) 2026-present kitsumed (Med)
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.kitsumed.shizucallrecorder.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Adb
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kitsumed.shizucallrecorder.R
import com.kitsumed.shizucallrecorder.ui.theme.ShizuCallRecorderTheme

/**
 * Distinct UI states for the Shizuku setup step during onboarding.
 */
enum class ShizukuCardState {
    NOT_INSTALLED,
    NOT_RUNNING,
    PERMISSION_REQUIRED,
    GRANTED
}

/**
 * Maps raw Shizuku flags into a single [ShizukuCardState].
 */
fun resolveShizukuCardState(
    shizukuInstalled: Boolean,
    shizukuRunning: Boolean,
    shizukuPermissionGranted: Boolean
): ShizukuCardState = when {
    shizukuRunning && shizukuPermissionGranted -> ShizukuCardState.GRANTED
    shizukuRunning                             -> ShizukuCardState.PERMISSION_REQUIRED
    shizukuInstalled                           -> ShizukuCardState.NOT_RUNNING
    else                                       -> ShizukuCardState.NOT_INSTALLED
}

/**
 * Shizuku permission card for [PermissionsScreen].
 *
 * When Shizuku is not installed, this card explains why Shizuku is required, displays direct
 * links to download it (Google Play and GitHub), and walks the user through setting it up step
 * by step. Once installed (while still not running), the walkthrough remains accessible with
 * step 1 marked complete so users can finish starting Shizuku without losing the instructions.
 */
@Composable
fun ShizukuPermissionCard(
    shizukuInstalled: Boolean,
    shizukuRunning: Boolean,
    shizukuPermissionGranted: Boolean,
    onOpenPlayStore: () -> Unit,
    onOpenGithub: () -> Unit,
    onOpenShizukuApp: () -> Unit,
    onOpenSetupGuide: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardState = resolveShizukuCardState(
        shizukuInstalled = shizukuInstalled,
        shizukuRunning = shizukuRunning,
        shizukuPermissionGranted = shizukuPermissionGranted
    )
    val granted = cardState == ShizukuCardState.GRANTED
    val needsSetup = cardState == ShizukuCardState.NOT_INSTALLED || cardState == ShizukuCardState.NOT_RUNNING

    // Expanded automatically when Shizuku is missing; stays open if the user installs Shizuku
    // and returns here to finish steps 2–5.
    var showSetupInstructions by rememberSaveable { mutableStateOf(cardState == ShizukuCardState.NOT_INSTALLED) }
    LaunchedEffect(cardState) {
        if (cardState == ShizukuCardState.NOT_INSTALLED) {
            showSetupInstructions = true
        }
    }

    val containerColor by animateColorAsState(
        targetValue = if (granted) {
            MaterialTheme.colorScheme.surfaceContainerHigh
        } else {
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.8f)
        },
        animationSpec = tween(durationMillis = 500),
        label = "shizukuCardBackgroundColor"
    )

    val statusColor by animateColorAsState(
        targetValue = if (granted) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.error
        },
        animationSpec = tween(durationMillis = 600),
        label = "shizukuCardStatusColor"
    )

    val statusText = when (cardState) {
        ShizukuCardState.NOT_INSTALLED       -> stringResource(R.string.permission_shizuku_not_installed)
        ShizukuCardState.NOT_RUNNING         -> stringResource(R.string.permission_shizuku_not_running)
        ShizukuCardState.PERMISSION_REQUIRED -> stringResource(R.string.permissions_status_required)
        ShizukuCardState.GRANTED             -> stringResource(R.string.permissions_status_granted)
    }

    val descriptionText = when (cardState) {
        ShizukuCardState.NOT_INSTALLED -> stringResource(R.string.permission_shizuku_not_installed_description)
        ShizukuCardState.NOT_RUNNING   -> stringResource(R.string.permission_shizuku_not_running_description)
        else                           -> stringResource(R.string.permission_shizuku_description)
    }

    ElevatedCard(
        colors = CardDefaults.elevatedCardColors(containerColor = containerColor),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                headlineContent = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.Adb, contentDescription = null, modifier = Modifier.size(20.dp))
                        Text(stringResource(R.string.permission_shizuku_label), fontWeight = FontWeight.SemiBold)

                        Spacer(modifier = Modifier.weight(1f))

                        Icon(
                            imageVector = if (granted) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = statusColor
                        )
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelMedium,
                            color = statusColor,
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                supportingContent = {
                    Text(descriptionText, style = MaterialTheme.typography.bodySmall)
                }
            )

            AnimatedVisibility(
                visible = needsSetup,
                enter = fadeIn(tween(250)) + expandVertically(tween(300)),
                exit = fadeOut(tween(200)) + shrinkVertically(tween(250))
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (cardState == ShizukuCardState.NOT_INSTALLED) {
                            ShizukuWhySection()

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = onOpenPlayStore,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.small
                                ) {
                                    Text(text = stringResource(R.string.shizuku_setup_get_play_store))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }

                                OutlinedButton(
                                    onClick = onOpenGithub,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.small
                                ) {
                                    Text(text = stringResource(R.string.shizuku_setup_get_github))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .clickable(role = Role.Button) {
                                    showSetupInstructions = !showSetupInstructions
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(
                                    if (shizukuInstalled) R.string.shizuku_setup_steps_title_start
                                    else R.string.shizuku_setup_steps_title
                                ),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = if (showSetupInstructions) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        AnimatedVisibility(
                            visible = showSetupInstructions,
                            enter = fadeIn(tween(200)) + expandVertically(tween(250)),
                            exit = fadeOut(tween(150)) + shrinkVertically(tween(200))
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (cardState == ShizukuCardState.NOT_RUNNING) {
                                    ShizukuWhySection()
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }

                                ShizukuSetupStepRow(
                                    stepNumber = 1,
                                    title = stringResource(R.string.shizuku_setup_step_1_title),
                                    description = stringResource(
                                        if (shizukuInstalled) R.string.shizuku_setup_step_1_done
                                        else R.string.shizuku_setup_step_1_desc
                                    ),
                                    completed = shizukuInstalled
                                )
                                ShizukuSetupStepRow(
                                    stepNumber = 2,
                                    title = stringResource(R.string.shizuku_setup_step_2_title),
                                    description = stringResource(R.string.shizuku_setup_step_2_desc)
                                )
                                ShizukuSetupStepRow(
                                    stepNumber = 3,
                                    title = stringResource(R.string.shizuku_setup_step_3_title),
                                    description = stringResource(R.string.shizuku_setup_step_3_desc)
                                )
                                ShizukuSetupStepRow(
                                    stepNumber = 4,
                                    title = stringResource(R.string.shizuku_setup_step_4_title),
                                    description = stringResource(R.string.shizuku_setup_step_4_desc)
                                )
                                ShizukuSetupStepRow(
                                    stepNumber = 5,
                                    title = stringResource(R.string.shizuku_setup_step_5_title),
                                    description = stringResource(R.string.shizuku_setup_step_5_desc)
                                )

                                Text(
                                    text = stringResource(R.string.shizuku_setup_root_note),
                                    style = MaterialTheme.typography.bodySmall.copy(lineBreak = LineBreak.Paragraph),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                if (shizukuInstalled) {
                                    FilledTonalButton(
                                        onClick = onOpenShizukuApp,
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = MaterialTheme.shapes.small
                                    ) {
                                        Text(text = stringResource(R.string.permission_shizuku_open))
                                    }
                                }

                                TextButton(
                                    onClick = onOpenSetupGuide,
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.shizuku_setup_full_guide),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShizukuWhySection() {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Info,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                text = stringResource(R.string.shizuku_setup_why_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Text(
            text = stringResource(R.string.shizuku_setup_why_body),
            style = MaterialTheme.typography.bodySmall.copy(lineBreak = LineBreak.Paragraph),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ShizukuSetupStepRow(
    stepNumber: Int,
    title: String,
    description: String,
    completed: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .padding(top = 2.dp)
                .size(22.dp)
                .clip(CircleShape)
                .background(
                    if (completed) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.primaryContainer
                ),
            contentAlignment = Alignment.Center
        ) {
            if (completed) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onPrimary
                )
            } else {
                Text(
                    text = stepNumber.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (completed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall.copy(lineBreak = LineBreak.Paragraph),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ShizukuPermissionCardNotInstalledPreview() {
    ShizuCallRecorderTheme(darkTheme = false) {
        Surface(modifier = Modifier.padding(16.dp)) {
            ShizukuPermissionCard(
                shizukuInstalled = false,
                shizukuRunning = false,
                shizukuPermissionGranted = false,
                onOpenPlayStore = {},
                onOpenGithub = {},
                onOpenShizukuApp = {},
                onOpenSetupGuide = {}
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ShizukuPermissionCardNotRunningPreview() {
    ShizuCallRecorderTheme(darkTheme = false) {
        Surface(modifier = Modifier.padding(16.dp)) {
            ShizukuPermissionCard(
                shizukuInstalled = true,
                shizukuRunning = false,
                shizukuPermissionGranted = false,
                onOpenPlayStore = {},
                onOpenGithub = {},
                onOpenShizukuApp = {},
                onOpenSetupGuide = {}
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ShizukuPermissionCardGrantedPreview() {
    ShizuCallRecorderTheme(darkTheme = false) {
        Surface(modifier = Modifier.padding(16.dp)) {
            ShizukuPermissionCard(
                shizukuInstalled = true,
                shizukuRunning = true,
                shizukuPermissionGranted = true,
                onOpenPlayStore = {},
                onOpenGithub = {},
                onOpenShizukuApp = {},
                onOpenSetupGuide = {}
            )
        }
    }
}
