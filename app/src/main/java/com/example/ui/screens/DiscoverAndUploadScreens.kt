package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.i18n.LocalAppStrings
import com.example.ui.components.CreatorAvatar
import com.example.ui.components.SupabaseSetupBanner
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.LuckyUiState
import com.example.ui.viewmodel.LuckyViewModel

@Composable
fun DiscoverScreen(
    state: LuckyUiState,
    viewModel: LuckyViewModel,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = { viewModel.updateSearchQuery(it) },
            placeholder = { Text(strings.searchHint) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = GoldPrimary) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("discover_search_input")
        )

        Spacer(modifier = Modifier.height(14.dp))

        if (state.isSearching) {
            CircularProgressIndicator(color = GoldPrimary, modifier = Modifier.align(Alignment.CenterHorizontally))
        } else if (state.searchQuery.trim().length >= 2 && state.searchUsers.isEmpty() && state.searchVideos.isEmpty()) {
            Text(
                text = strings.noResults,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                modifier = Modifier.padding(top = 24.dp)
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 20.dp)
            ) {
                if (state.searchUsers.isNotEmpty()) {
                    item {
                        Text(
                            text = strings.usersSection,
                            style = MaterialTheme.typography.titleMedium,
                            color = GoldPrimary
                        )
                    }
                    items(state.searchUsers, key = { it.id }) { user ->
                        val isFollowing = state.followingUserIds.contains(user.id)
                        Card(
                            colors = CardDefaults.cardColors(containerColor = ObsidianCard),
                            border = BorderStroke(1.dp, ObsidianBorder)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CreatorAvatar(user.avatarUrl, user.username, 44)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = user.fullName.ifBlank { "@${user.username}" },
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "@${user.username} • ${user.followersCount} ${strings.followersLabel}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                                if (state.currentUser?.id != user.id) {
                                    OutlinedButton(
                                        onClick = { viewModel.toggleFollow(user.id) },
                                        border = BorderStroke(1.dp, GoldPrimary)
                                    ) {
                                        Text(
                                            text = if (isFollowing) strings.followingAction else strings.followAction,
                                            color = GoldPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                val videosToShow = if (state.searchQuery.trim().length >= 2) {
                    state.searchVideos
                } else {
                    (state.shortsFeed + state.longVideosFeed).take(20)
                }

                if (videosToShow.isNotEmpty()) {
                    item {
                        Text(
                            text = strings.videosSection,
                            style = MaterialTheme.typography.titleMedium,
                            color = GoldPrimary
                        )
                    }
                    items(videosToShow, key = { "search_${it.id}" }) { video ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = ObsidianCard),
                            border = BorderStroke(1.dp, ObsidianBorder)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!video.thumbnailUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = video.thumbnailUrl,
                                        contentDescription = video.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(width = 88.dp, height = 56.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = video.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "@${video.creator?.username ?: "creator"} • ${video.videoType.uppercase()} • ${video.viewsCount} ${strings.viewsLabel}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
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
fun UploadScreen(
    state: LuckyUiState,
    viewModel: LuckyViewModel,
    onRequireAuth: () -> Unit,
    onUploaded: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    var selectedVideoUri by remember { mutableStateOf<Uri?>(null) }
    var selectedThumbUri by remember { mutableStateOf<Uri?>(null) }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf("") }
    var videoType by remember { mutableStateOf("short") }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) selectedVideoUri = uri }

    val thumbPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) selectedThumbUri = uri }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = strings.uploadTitle,
            style = MaterialTheme.typography.headlineSmall,
            color = GoldPrimary
        )

        if (!state.isBackendConfigured) {
            SupabaseSetupBanner()
        }

        if (state.currentUser == null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = ObsidianCard),
                border = BorderStroke(1.dp, ObsidianBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(strings.guestBrowseHint, style = MaterialTheme.typography.bodyMedium)
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onRequireAuth,
                        colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary, contentColor = ObsidianBlack),
                        modifier = Modifier.testTag("upload_signin_button")
                    ) {
                        Text(strings.signInButton)
                    }
                }
            }
            return
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = GoldContainer),
            border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.4f))
        ) {
            Text(
                text = strings.uploadPendingNotice,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(12.dp)
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FilterChip(
                selected = videoType == "short",
                onClick = { videoType = "short" },
                label = { Text(strings.shortVideoLabel) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = GoldPrimary,
                    selectedLabelColor = ObsidianBlack
                )
            )
            FilterChip(
                selected = videoType == "long",
                onClick = { videoType = "long" },
                label = { Text(strings.longVideoLabel) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = GoldPrimary,
                    selectedLabelColor = ObsidianBlack
                )
            )
        }

        OutlinedButton(
            onClick = {
                videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
            },
            border = BorderStroke(1.dp, GoldPrimary),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("pick_video_button")
        ) {
            Icon(Icons.Filled.VideoLibrary, contentDescription = null, tint = GoldPrimary)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (selectedVideoUri != null) "Video Selected ✓" else strings.pickVideo,
                color = GoldPrimary
            )
        }

        OutlinedButton(
            onClick = {
                thumbPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            border = BorderStroke(1.dp, ObsidianBorder),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("pick_thumbnail_button")
        ) {
            Icon(Icons.Filled.Image, contentDescription = null, tint = TextSecondary)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (selectedThumbUri != null) "Thumbnail Selected ✓" else strings.pickThumbnail,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text(strings.videoTitleLabel) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("upload_title_input")
        )

        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            label = { Text(strings.videoDescLabel) },
            minLines = 3,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("upload_desc_input")
        )

        OutlinedTextField(
            value = tags,
            onValueChange = { tags = it },
            label = { Text(strings.tagsLabel) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        if (state.isUploading) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LinearProgressIndicator(
                    color = GoldPrimary,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(strings.uploadingProgress, style = MaterialTheme.typography.bodySmall, color = GoldPrimary)
            }
        }

        Button(
            onClick = {
                val uri = selectedVideoUri ?: return@Button
                viewModel.uploadVideo(
                    videoUri = uri,
                    thumbnailUri = selectedThumbUri,
                    title = title,
                    description = description,
                    videoType = videoType,
                    durationSeconds = if (videoType == "short") 30 else 180,
                    tagsRaw = tags,
                    onUploaded = {
                        title = ""
                        description = ""
                        tags = ""
                        selectedVideoUri = null
                        selectedThumbUri = null
                        onUploaded()
                    }
                )
            },
            enabled = !state.isUploading && selectedVideoUri != null && title.isNotBlank(),
            colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary, contentColor = ObsidianBlack),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("publish_video_button")
        ) {
            Icon(Icons.Filled.CloudUpload, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(strings.publishVideo, style = MaterialTheme.typography.labelLarge)
        }
    }
}
