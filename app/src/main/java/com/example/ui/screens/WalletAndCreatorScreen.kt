package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.i18n.AppLanguage
import com.example.core.i18n.LocalAppStrings
import com.example.ui.components.SupabaseSetupBanner
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.GoldDeep
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.LuckyUiState
import java.util.Locale

@Composable
fun WalletAndCreatorScreen(
    state: LuckyUiState,
    onRequireAuth: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val isHindi = state.language == AppLanguage.HI
    val estimate = state.rewardsEstimate
    val totalWatchHours = state.myVideos.sumOf { it.watchSecondsTotal } / 3600.0

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (!state.isBackendConfigured) {
            item { SupabaseSetupBanner() }
        }

        // Estimated Rewards Card — Explicitly Separated from Real Money
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.55f)),
                colors = CardDefaults.cardColors(containerColor = ObsidianCard)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(GoldContainer, ObsidianCard, ObsidianElevated)
                            )
                        )
                        .padding(20.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Stars, contentDescription = null, tint = GoldPrimary)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = strings.estimatedRewardsLabel,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = GoldBright
                                )
                            }
                            Surface(
                                color = ObsidianBlack.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, AmberAccent.copy(alpha = 0.6f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Filled.Lock,
                                        contentDescription = null,
                                        tint = AmberAccent,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "PROTOTYPE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AmberAccent
                                    )
                                }
                            }
                        }

                        if (state.currentUser == null) {
                            Text(
                                text = strings.guestBrowseHint,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                            Button(
                                onClick = onRequireAuth,
                                colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary, contentColor = ObsidianBlack),
                                modifier = Modifier.testTag("wallet_signin_button")
                            ) {
                                Text(strings.signInButton)
                            }
                        } else {
                            val formattedPts = String.format(
                                Locale.US,
                                "%.2f",
                                estimate?.totalEstimatedPoints ?: 0.0
                            )
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = formattedPts,
                                    style = MaterialTheme.typography.displaySmall,
                                    color = GoldPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = strings.estimatedPointsUnit,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = GoldDeep,
                                    modifier = Modifier.padding(bottom = 4.dp)
                                )
                            }
                            Text(
                                text = strings.noRealMoneyNotice,
                                style = MaterialTheme.typography.labelMedium,
                                color = AmberAccent
                            )
                        }
                    }
                }
            }
        }

        // Prototype Transparency Disclaimer (No fake balances, no withdrawals, no UPI/bank)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = ObsidianCard),
                border = BorderStroke(1.dp, ObsidianBorder)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = null,
                        tint = GoldPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = strings.prototypeDisclaimerTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = GoldBright
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = strings.prototypeDisclaimerBody,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }

        // Creator Analytics Dashboard
        if (state.currentUser != null) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Analytics, contentDescription = null, tint = GoldPrimary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = strings.creatorDashboardTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = GoldPrimary
                    )
                }
            }

            item {
                val metrics = estimate?.metrics
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MetricCard(
                            label = strings.viewsLabel,
                            value = (metrics?.approvedViews ?: 0L).toString(),
                            modifier = Modifier.weight(1f)
                        )
                        MetricCard(
                            label = strings.likesLabel,
                            value = (metrics?.approvedLikes ?: 0L).toString(),
                            modifier = Modifier.weight(1f)
                        )
                        MetricCard(
                            label = strings.commentsLabel,
                            value = (metrics?.approvedComments ?: 0L).toString(),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MetricCard(
                            label = strings.sharesLabel,
                            value = (metrics?.approvedShares ?: 0L).toString(),
                            modifier = Modifier.weight(1f)
                        )
                        MetricCard(
                            label = strings.watchHoursLabel,
                            value = String.format(Locale.US, "%.1fh", totalWatchHours),
                            modifier = Modifier.weight(1f)
                        )
                        MetricCard(
                            label = strings.followersLabel,
                            value = (metrics?.followers ?: state.currentUser.followersCount).toString(),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (state.myVideos.isNotEmpty()) {
                items(state.myVideos, key = { "analytics_${it.id}" }) { vid ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = ObsidianCard),
                        border = BorderStroke(1.dp, ObsidianBorder)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(vid.title, style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${vid.viewsCount} ${strings.viewsLabel} • ${vid.likesCount} ${strings.likesLabel} • ${vid.commentsCount} ${strings.commentsLabel} • ${vid.sharesCount} ${strings.sharesLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }
        }

        // Transparent Reward Calculation Rules
        item {
            Text(
                text = strings.transparentRulesTitle,
                style = MaterialTheme.typography.titleLarge,
                color = GoldPrimary
            )
        }

        if (state.rewardRules.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = ObsidianCard),
                    border = BorderStroke(1.dp, ObsidianBorder)
                ) {
                    Text(
                        text = if (isHindi) {
                            "जब Supabase बैकएंड कनेक्ट होगा तब पारदर्शी रिवॉर्ड नियम यहाँ दिखाई देंगे।"
                        } else {
                            "Transparent reward rules load here directly from the Supabase reward_rules table."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(state.rewardRules, key = { it.id }) { rule ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = ObsidianCard),
                    border = BorderStroke(1.dp, ObsidianBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isHindi) rule.titleHi else rule.titleEn,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (isHindi) rule.descriptionHi else rule.descriptionEn,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Surface(
                            color = GoldContainer,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = "${rule.pointsPerUnit} / ${rule.unitLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = GoldBright,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = ObsidianCard),
        border = BorderStroke(1.dp, ObsidianBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = GoldPrimary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
        }
    }
}
