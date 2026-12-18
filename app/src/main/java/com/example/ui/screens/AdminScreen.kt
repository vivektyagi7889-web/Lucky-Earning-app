package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults.SecondaryIndicator
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.i18n.AppLanguage
import com.example.core.i18n.LocalAppStrings
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.LuckyUiState
import com.example.ui.viewmodel.LuckyViewModel

@Composable
fun AdminScreen(
    state: LuckyUiState,
    viewModel: LuckyViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    var selectedTab by remember { mutableIntStateOf(0) }

    BackHandler(onBack = onBack)

    if (state.currentUser?.isAdmin != true) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Administrator privileges required.", color = CrimsonError, style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(12.dp))
            Button(onClick = onBack) { Text(strings.close) }
        }
        return
    }

    val tabs = listOf(
        strings.adminOverviewTab,
        strings.adminVideosTab,
        strings.adminReportsTab,
        strings.adminUsersTab,
        strings.adminRulesTab
    )

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("admin_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = GoldPrimary)
                }
                Text(strings.adminPanelTitle, style = MaterialTheme.typography.titleLarge, color = GoldPrimary)
            }
            IconButton(onClick = { viewModel.loadAdminDashboard() }) {
                Icon(Icons.Filled.Refresh, contentDescription = "Refresh", tint = GoldBright)
            }
        }

        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            containerColor = ObsidianBlack,
            contentColor = GoldPrimary,
            edgePadding = 12.dp,
            indicator = { tabPositions ->
                SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                    color = GoldPrimary
                )
            }
        ) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(title) }
                )
            }
        }

        val snap = state.adminSnapshot
        if (state.isLoadingAdmin && snap == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = GoldPrimary)
            }
        } else if (snap == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Button(
                    onClick = { viewModel.loadAdminDashboard() },
                    colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary, contentColor = ObsidianBlack)
                ) {
                    Text("Load Admin Data")
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (selectedTab) {
                    0 -> {
                        val a = snap.analytics
                        item { AdminStatRow("Total Users", a.totalUsers.toString(), "Suspended", a.suspendedUsers.toString()) }
                        item { AdminStatRow("Pending Videos", a.pendingVideos.toString(), "Approved Videos", a.approvedVideos.toString()) }
                        item { AdminStatRow("Open Reports", a.openReports.toString(), "Total Views", a.totalViews.toString()) }
                        item { AdminStatRow("Rejected Videos", a.rejectedVideos.toString(), "Total Likes", a.totalLikes.toString()) }
                    }
                    1 -> {
                        items(snap.videos, key = { "mod_${it.id}" }) { vid ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = ObsidianCard),
                                border = BorderStroke(1.dp, ObsidianBorder)
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(vid.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = GoldPrimary.copy(alpha = 0.16f)
                                        ) {
                                            Text(
                                                vid.status.uppercase(),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = GoldBright,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        "@${vid.creator?.username ?: "creator"} • ${vid.videoType}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Button(
                                            onClick = { viewModel.moderateVideo(vid.id, "approved") },
                                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess, contentColor = ObsidianBlack),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(strings.approveAction)
                                        }
                                        OutlinedButton(
                                            onClick = { viewModel.moderateVideo(vid.id, "rejected", "Moderation policy") },
                                            border = BorderStroke(1.dp, CrimsonError),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(strings.rejectAction, color = CrimsonError)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    2 -> {
                        items(snap.reports, key = { "rep_${it.id}" }) { rep ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = ObsidianCard),
                                border = BorderStroke(1.dp, ObsidianBorder)
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(rep.reason, style = MaterialTheme.typography.titleMedium, color = CrimsonError)
                                    if (rep.details.isNotBlank()) {
                                        Text(rep.details, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                    }
                                    Text("Status: ${rep.status} • Video: ${rep.videoId.take(8)}...", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                    if (rep.status == "open") {
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Button(
                                                onClick = {
                                                    viewModel.moderateVideo(rep.videoId, "rejected", rep.reason)
                                                    viewModel.resolveReport(rep.id, "action_taken")
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = CrimsonError, contentColor = ObsidianBlack),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text(strings.rejectAction)
                                            }
                                            OutlinedButton(
                                                onClick = { viewModel.resolveReport(rep.id, "dismissed") },
                                                border = BorderStroke(1.dp, ObsidianBorder),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text(strings.dismissAction, color = TextSecondary)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    3 -> {
                        items(snap.users, key = { "usr_${it.id}" }) { usr ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = ObsidianCard),
                                border = BorderStroke(1.dp, ObsidianBorder)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("@${usr.username} (${usr.role})", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            if (usr.isSuspended) "Suspended" else "Active • ${usr.followersCount} followers",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (usr.isSuspended) CrimsonError else TextSecondary
                                        )
                                    }
                                    if (usr.id != state.currentUser.id) {
                                        OutlinedButton(
                                            onClick = { viewModel.setUserSuspended(usr.id, !usr.isSuspended) },
                                            border = BorderStroke(1.dp, if (usr.isSuspended) EmeraldSuccess else CrimsonError)
                                        ) {
                                            Text(
                                                text = if (usr.isSuspended) strings.restoreAction else strings.suspendAction,
                                                color = if (usr.isSuspended) EmeraldSuccess else CrimsonError
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    4 -> {
                        items(snap.rewardRules, key = { "rule_${it.id}" }) { rule ->
                            var rateInput by remember(rule.id, rule.pointsPerUnit) {
                                mutableStateOf(rule.pointsPerUnit.toString())
                            }
                            var isActive by remember(rule.id, rule.isActive) {
                                mutableStateOf(rule.isActive)
                            }
                            val isHindi = state.language == AppLanguage.HI
                            Card(
                                colors = CardDefaults.cardColors(containerColor = ObsidianCard),
                                border = BorderStroke(1.dp, ObsidianBorder)
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            if (isHindi) rule.titleHi else rule.titleEn,
                                            style = MaterialTheme.typography.titleMedium,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Switch(checked = isActive, onCheckedChange = { isActive = it })
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = rateInput,
                                            onValueChange = { rateInput = it },
                                            label = { Text("Pts / ${rule.unitLabel}") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Button(
                                            onClick = {
                                                val parsed = rateInput.toDoubleOrNull()
                                                if (parsed != null && parsed >= 0.0) {
                                                    viewModel.updateRewardRule(rule.id, parsed, isActive)
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary, contentColor = ObsidianBlack)
                                        ) {
                                            Text(strings.saveProfile)
                                        }
                                    }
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
private fun AdminStatRow(
    label1: String,
    value1: String,
    label2: String,
    value2: String
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(
            modifier = Modifier.weight(1f),
            colors = CardDefaults.cardColors(containerColor = ObsidianCard),
            border = BorderStroke(1.dp, ObsidianBorder)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(value1, style = MaterialTheme.typography.headlineSmall, color = GoldPrimary, fontWeight = FontWeight.Bold)
                Text(label1, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }
        Card(
            modifier = Modifier.weight(1f),
            colors = CardDefaults.cardColors(containerColor = ObsidianCard),
            border = BorderStroke(1.dp, ObsidianBorder)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(value2, style = MaterialTheme.typography.headlineSmall, color = GoldBright, fontWeight = FontWeight.Bold)
                Text(label2, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }
    }
}
