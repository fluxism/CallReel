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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kitsumed.shizucallrecorder.R
import com.kitsumed.shizucallrecorder.billing.BillingFeedback
import com.kitsumed.shizucallrecorder.billing.ProEntitlement
import com.kitsumed.shizucallrecorder.billing.ProState
import com.kitsumed.shizucallrecorder.billing.SubscriptionTier
import com.kitsumed.shizucallrecorder.system.openPlaySubscriptions
import com.kitsumed.shizucallrecorder.ui.theme.CallReelCoralRecord
import com.kitsumed.shizucallrecorder.ui.theme.CallReelIndigoHeroEnd
import com.kitsumed.shizucallrecorder.ui.theme.CallReelIndigoHeroStart

/**
 * Compact subscription status / upgrade card pinned at the top of the Settings screen.
 */
@Composable
fun ProStatusBanner(
    proState: ProState,
    onUpgradeClick: (SubscriptionTier) -> Unit,
    modifier: Modifier = Modifier
) {
    when (proState.tier) {
        SubscriptionTier.PRO -> {
            Surface(
                modifier = modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                tonalElevation = 1.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Verified,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.pro_banner_active_title),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = stringResource(R.string.pro_banner_active_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }

        SubscriptionTier.PLUS -> {
            Surface(
                modifier = modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                tonalElevation = 1.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Verified,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.plus_banner_active_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = stringResource(R.string.plus_banner_active_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                    }
                    Button(
                        onClick = { onUpgradeClick(SubscriptionTier.PRO) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.plus_banner_upgrade_to_pro_button, proState.proFormattedPrice),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        SubscriptionTier.FREE -> {
            val heroBrush = Brush.linearGradient(
                colors = listOf(CallReelIndigoHeroStart, CallReelIndigoHeroEnd)
            )
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(heroBrush)
                    .border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(22.dp)
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(CallReelCoralRecord)
                        )
                        Text(
                            text = stringResource(
                                R.string.pro_banner_free_badge,
                                ProEntitlement.FREE_RECORDING_LIMIT_MINUTES
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFD6D5FF)
                        )
                    }

                    Text(
                        text = stringResource(R.string.pro_banner_upgrade_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )

                    Text(
                        text = stringResource(
                            R.string.pro_banner_upgrade_subtitle,
                            ProEntitlement.FREE_RECORDING_LIMIT_MINUTES
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFC9C8EE)
                    )

                    Button(
                        onClick = { onUpgradeClick(SubscriptionTier.PRO) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CallReelCoralRecord,
                            contentColor = Color.White
                        )
                    ) {
                        Text(
                            text = stringResource(R.string.pro_view_plans_button, proState.plusFormattedPrice),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Full-screen Material 3 subscription selector presenting CallReel Plus ($19.99/yr) and
 * CallReel Pro ($29.99/yr), feature comparison, Google Play subscription checkout, and restore.
 */
@Composable
fun ProUpgradeDialog(
    proState: ProState,
    initialSelectedTier: SubscriptionTier = SubscriptionTier.PRO,
    onSubscribeClick: (SubscriptionTier) -> Unit,
    onRestoreClick: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var selectedTier by remember(initialSelectedTier, proState.tier) {
        mutableStateOf(
            when {
                proState.tier == SubscriptionTier.PLUS -> SubscriptionTier.PRO
                initialSelectedTier == SubscriptionTier.PLUS -> SubscriptionTier.PLUS
                else -> SubscriptionTier.PRO
            }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
            ) {
                // Hero header
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(CallReelIndigoHeroStart, CallReelIndigoHeroEnd)
                            )
                        )
                        .statusBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.align(Alignment.TopEnd)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.general_close),
                            tint = Color.White
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 24.dp, bottom = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = 0.12f))
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(CallReelCoralRecord)
                            )
                            Text(
                                text = stringResource(R.string.pro_pill_label),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = stringResource(R.string.pro_dialog_headline),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = stringResource(R.string.pro_dialog_subheadline),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFC9C8EE),
                            textAlign = TextAlign.Center
                        )
                    }
                }

                // Body content
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 18.dp)
                        .navigationBarsPadding(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Feedback banner if any
                    val feedbackText = when (proState.feedback) {
                        BillingFeedback.PURCHASE_SUCCESS -> stringResource(R.string.pro_feedback_success)
                        BillingFeedback.PURCHASE_PENDING -> stringResource(R.string.pro_feedback_pending)
                        BillingFeedback.PURCHASE_CANCELED -> stringResource(R.string.pro_feedback_canceled)
                        BillingFeedback.RESTORED -> stringResource(R.string.pro_feedback_restored)
                        BillingFeedback.NOTHING_TO_RESTORE -> stringResource(R.string.pro_feedback_nothing_to_restore)
                        BillingFeedback.STORE_UNAVAILABLE -> stringResource(R.string.pro_feedback_store_unavailable)
                        BillingFeedback.ERROR -> proState.feedbackDetail ?: stringResource(R.string.pro_feedback_error)
                        BillingFeedback.NONE -> null
                    }

                    if (feedbackText != null) {
                        val isPositive = proState.feedback == BillingFeedback.PURCHASE_SUCCESS ||
                            proState.feedback == BillingFeedback.RESTORED
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isPositive) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = feedbackText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isPositive) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                },
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }

                    // Plan Selector Cards: CallReel Plus ($19.99/yr) & CallReel Pro ($29.99/yr)
                    PlanChoiceCard(
                        title = stringResource(R.string.plan_pro_name),
                        tagline = stringResource(R.string.plan_pro_tagline),
                        price = proState.proFormattedPrice,
                        badge = if (proState.tier == SubscriptionTier.PRO) {
                            stringResource(R.string.plan_current_badge)
                        } else {
                            stringResource(R.string.plan_best_value_badge)
                        },
                        selected = selectedTier == SubscriptionTier.PRO,
                        enabled = proState.tier != SubscriptionTier.PRO,
                        onClick = { selectedTier = SubscriptionTier.PRO }
                    )

                    PlanChoiceCard(
                        title = stringResource(R.string.plan_plus_name),
                        tagline = stringResource(R.string.plan_plus_tagline),
                        price = proState.plusFormattedPrice,
                        badge = if (proState.tier == SubscriptionTier.PLUS) {
                            stringResource(R.string.plan_current_badge)
                        } else {
                            null
                        },
                        selected = selectedTier == SubscriptionTier.PLUS,
                        enabled = proState.tier == SubscriptionTier.FREE,
                        onClick = { selectedTier = SubscriptionTier.PLUS }
                    )

                    // Feature Breakdown Card
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ProBenefitRow(
                                icon = Icons.Default.AllInclusive,
                                title = stringResource(R.string.pro_benefit_unlimited_title),
                                subtitle = stringResource(
                                    R.string.pro_benefit_unlimited_desc,
                                    ProEntitlement.FREE_RECORDING_LIMIT_MINUTES
                                ),
                                tierTag = stringResource(R.string.plus_badge_short),
                                included = true
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                            ProBenefitRow(
                                icon = Icons.Default.CloudUpload,
                                title = stringResource(R.string.pro_benefit_drive_title),
                                subtitle = stringResource(R.string.pro_benefit_drive_desc),
                                tierTag = stringResource(R.string.plus_badge_short),
                                included = true
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                            ProBenefitRow(
                                icon = Icons.Default.AutoAwesome,
                                title = stringResource(R.string.pro_benefit_transcription_title),
                                subtitle = stringResource(R.string.pro_benefit_transcription_desc),
                                tierTag = stringResource(R.string.pro_badge_short),
                                included = selectedTier == SubscriptionTier.PRO
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                            ProBenefitRow(
                                icon = Icons.Default.Lock,
                                title = stringResource(R.string.pro_benefit_pin_title),
                                subtitle = stringResource(R.string.pro_benefit_pin_desc),
                                tierTag = stringResource(R.string.pro_badge_short),
                                included = selectedTier == SubscriptionTier.PRO
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                            ProBenefitRow(
                                icon = Icons.Default.SupportAgent,
                                title = stringResource(R.string.pro_benefit_vip_title),
                                subtitle = stringResource(R.string.pro_benefit_vip_desc),
                                tierTag = stringResource(R.string.pro_badge_short),
                                included = selectedTier == SubscriptionTier.PRO
                            )
                        }
                    }

                    // CTA / Active Plan State
                    if (proState.tier == SubscriptionTier.PRO) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = stringResource(R.string.pro_already_unlocked_label),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = { context.openPlaySubscriptions() },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(stringResource(R.string.pro_manage_subscription))
                        }

                        Button(
                            onClick = onDismiss,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.general_continue),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        val buttonText = when {
                            proState.isPurchasePending -> stringResource(R.string.pro_purchase_pending_button)
                            selectedTier == SubscriptionTier.PLUS -> stringResource(
                                R.string.plus_unlock_button_with_price,
                                proState.plusFormattedPrice
                            )
                            else -> stringResource(
                                R.string.pro_unlock_button_with_price,
                                proState.proFormattedPrice
                            )
                        }

                        Button(
                            onClick = { onSubscribeClick(selectedTier) },
                            enabled = !proState.isConnecting && !proState.isPurchasePending,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CallReelCoralRecord,
                                contentColor = Color.White
                            )
                        ) {
                            if (proState.isConnecting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                            }
                            Text(
                                text = buttonText,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Text(
                            text = stringResource(R.string.pro_subscription_reassurance),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = onRestoreClick) {
                                Text(stringResource(R.string.pro_restore_purchase))
                            }
                            if (proState.tier == SubscriptionTier.PLUS) {
                                TextButton(onClick = { context.openPlaySubscriptions() }) {
                                    Text(stringResource(R.string.pro_manage_subscription))
                                }
                            } else {
                                TextButton(onClick = onDismiss) {
                                    Text(stringResource(R.string.pro_continue_free))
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
private fun PlanChoiceCard(
    title: String,
    tagline: String,
    price: String,
    badge: String?,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(18.dp)
            )
            .clickable(enabled = enabled, role = Role.RadioButton, onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = containerColor
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (badge != null) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primary
                        ) {
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = tagline,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = price,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun ProBenefitRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tierTag: String,
    included: Boolean
) {
    val contentAlpha = if (included) 1f else 0.45f
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(
                    if (included) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceVariant
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (included) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(19.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
                    modifier = Modifier.weight(1f, fill = false)
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (included) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    }
                ) {
                    Text(
                        text = tierTag,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (included) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentAlpha)
            )
        }
    }
}
