package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults.SecondaryIndicator
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.i18n.LocalAppStrings
import com.example.data.model.VideoItem
import com.example.ui.components.CreatorAvatar
import com.example.ui.components.LuckyVideoPlayer
import com.example.ui.components.SupabaseSetupBanner
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.LuckyUiState
import com.example.ui.viewmodel.LuckyViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(
    state: LuckyUiState,
    viewModel: LuckyViewModel,
    onNavigateToUpload: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var activeLongVideoId by remember { mutableStateOf<String?>(null) }
    var reportTargetVideo by remember { mutableStateOf<VideoItem?>(null) }

    Column(modifier = modifier.fillMaxSize()) {
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = ObsidianBlack,
            contentColor = GoldPrimary,
            indicator = { tabPositions ->
                SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                    color = GoldPrimary
                )
            }
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                modifier = Modifier.testTag("tab_shorts"),
                text = {
                    Text(
                        text = strings.shortsTab,
                        fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Medium
                    )
                }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                modifier = Modifier.testTag("tab_long_videos"),
                text = {
                    Text(
                        text = strings.longVideosTab,
                        fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Medium
                    )
                }
            )
        }

        if (!state.isBackendConfigured) {
            SupabaseSetupBanner(modifier = Modifier.padding(16.dp))
        }

        if (state.isLoadingFeed && state.shortsFeed.isEmpty() && state.longVideosFeed.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = GoldPrimary)
            }
        } else if (selectedTab == 0) {
            if (state.shortsFeed.isEmpty()) {
                EmptyFeedView(
                    onRefresh = { viewModel.refreshAll() },
                    onUpload = onNavigateToUpload
                )
            } else {
                val pagerState = rememberPagerState(pageCount = { state.shortsFeed.size })
                VerticalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    val video = state.shortsFeed[page]
                    val isCurrent = pagerState.currentPage == page
                    ShortVideoPage(
                        video = video,
                        isActive = isCurrent,
                        isLiked = state.likedVideoIds.contains(video.id),
                        isFollowing = state.followingUserIds.contains(video.creatorId),
                        isOwnVideo = state.currentUser?.id == video.creatorId,
                        onFirstPlay = { viewModel.recordView(video.id) },
                        onToggleLike = { viewModel.toggleLike(video) },
                        onOpenComments = { viewModel.openComments(video) },
                        onToggleFollow = { viewModel.toggleFollow(video.creatorId) },
                        onShare = {
                            viewModel.recordShare(video.id)
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, video.title)
                                putExtra(Intent.EXTRA_TEXT, "${video.title} — Lucky Earning\n${video.videoUrl}")
                            }
                            context.startActivity(Intent.createChooser(shareIntent, strings.shareAction))
                        },
                        onReport = { reportTargetVideo = video }
                    )
                }
            }
        } else {
            if (state.longVideosFeed.isEmpty()) {
                EmptyFeedView(
                    onRefresh = { viewModel.refreshAll() },
                    onUpload = onNavigateToUpload
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    items(state.longVideosFeed, key = { it.id }) { video ->
                        LongVideoCard(
                            video = video,
                            isPlaying = activeLongVideoId == video.id,
                            isLiked = state.likedVideoIds.contains(video.id),
                            isFollowing = state.followingUserIds.contains(video.creatorId),
                            isOwnVideo = state.currentUser?.id == video.creatorId,
                            onPlayClick = {
                                activeLongVideoId = video.id
                                viewModel.recordView(video.id)
                            },
                            onToggleLike = { viewModel.toggleLike(video) },
                            onOpenComments = { viewModel.openComments(video) },
                            onToggleFollow = { viewModel.toggleFollow(video.creatorId) },
                            onShare = {
                                viewModel.recordShare(video.id)
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, "${video.title} — Lucky Earning\n${video.videoUrl}")
                                }
                                context.startActivity(Intent.createChooser(shareIntent, strings.shareAction))
                            },
                            onReport = { reportTargetVideo = video }
                        )
                    }
                }
            }
        }
    }

    // Comments Bottom Sheet
    val commentsVideo = state.activeCommentsVideo
    if (commentsVideo != null) {
        var commentText by remember(commentsVideo.id) { mutableStateOf("") }
        ModalBottomSheet(
            onDismissRequest = { viewModel.closeComments() },
            containerColor = ObsidianSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp)
            ) {
                Text(
                    text = "${strings.commentsTitle} (${commentsVideo.commentsCount})",
                    style = MaterialTheme.typography.titleMedium,
                    color = GoldPrimary
                )
                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = commentText,
                        onValueChange = { commentText = it },
                        placeholder = { Text(strings.addCommentHint) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("comment_input"),
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            viewModel.postComment(commentsVideo.id, commentText)
                            commentText = ""
                        },
                        enabled = commentText.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary, contentColor = ObsidianBlack),
                        modifier = Modifier.testTag("post_comment_button")
                    ) {
                        Text(strings.postComment)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                if (state.isLoadingComments) {
                    CircularProgressIndicator(
                        color = GoldPrimary,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                } else if (state.comments.isEmpty()) {
                    Text(
                        text = strings.noCommentsYet,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        modifier = Modifier.padding(vertical = 20.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.height(260.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(state.comments, key = { it.id }) { comment ->
                            Row(verticalAlignment = Alignment.Top) {
                                CreatorAvatar(
                                    avatarUrl = comment.author?.avatarUrl,
                                    username = comment.author?.username ?: "U",
                                    sizeDp = 32
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "@${comment.author?.username ?: "creator"}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = GoldBright
                                    )
                                    Text(
                                        text = comment.content,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Report Content Dialog
    val target = reportTargetVideo
    if (target != null) {
        var reason by remember { mutableStateOf("Inappropriate content") }
        var details by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { reportTargetVideo = null },
            containerColor = ObsidianCard,
            title = { Text(strings.reportAction, color = GoldPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text(strings.reportReasonLabel) },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = details,
                        onValueChange = { details = it },
                        label = { Text(strings.videoDescLabel) },
                        minLines = 2
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.submitReport(target.id, reason, details)
                        reportTargetVideo = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary, contentColor = ObsidianBlack)
                ) {
                    Text(strings.submitReport)
                }
            },
            dismissButton = {
                TextButton(onClick = { reportTargetVideo = null }) {
                    Text(strings.cancel, color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun ShortVideoPage(
    video: VideoItem,
    isActive: Boolean,
    isLiked: Boolean,
    isFollowing: Boolean,
    isOwnVideo: Boolean,
    onFirstPlay: () -> Unit,
    onToggleLike: () -> Unit,
    onOpenComments: () -> Unit,
    onToggleFollow: () -> Unit,
    onShare: () -> Unit,
    onReport: () -> Unit
) {
    val strings = LocalAppStrings.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBlack)
    ) {
        LuckyVideoPlayer(
            videoUrl = video.videoUrl,
            isActive = isActive,
            useNativeControls = false,
            onFirstPlayRecorded = onFirstPlay,
            modifier = Modifier.fillMaxSize()
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, ObsidianBlack.copy(alpha = 0.88f))
                    )
                )
                .padding(start = 16.dp, end = 80.dp, top = 48.dp, bottom = 20.dp)
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CreatorAvatar(
                        avatarUrl = video.creator?.avatarUrl,
                        username = video.creator?.username ?: "L",
                        sizeDp = 36
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "@${video.creator?.username ?: "creator"}",
                        style = MaterialTheme.typography.titleMedium,
                        color = GoldBright
                    )
                    if (!isOwnVideo) {
                        Spacer(modifier = Modifier.width(10.dp))
                        Surface(
                            onClick = onToggleFollow,
                            shape = RoundedCornerShape(16.dp),
                            color = if (isFollowing) ObsidianCard else GoldPrimary
                        ) {
                            Text(
                                text = if (isFollowing) strings.followingAction else strings.followAction,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isFollowing) GoldPrimary else ObsidianBlack,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (video.description.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = video.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ReelActionItem(
                icon = if (isLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                tint = if (isLiked) CrimsonError else Color.White,
                countText = video.likesCount.toString(),
                contentDesc = strings.likeAction,
                onClick = onToggleLike
            )
            ReelActionItem(
                icon = Icons.AutoMirrored.Filled.Comment,
                tint = Color.White,
                countText = video.commentsCount.toString(),
                contentDesc = strings.commentAction,
                onClick = onOpenComments
            )
            ReelActionItem(
                icon = Icons.Filled.Share,
                tint = Color.White,
                countText = video.sharesCount.toString(),
                contentDesc = strings.shareAction,
                onClick = onShare
            )
            IconButton(onClick = onReport) {
                Icon(
                    imageVector = Icons.Filled.Flag,
                    contentDescription = strings.reportAction,
                    tint = TextSecondary
                )
            }
        }
    }
}

@Composable
private fun ReelActionItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    countText: String,
    contentDesc: String,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(onClick = onClick) {
            Icon(
                imageVector = icon,
                contentDescription = contentDesc,
                tint = tint,
                modifier = Modifier.size(28.dp)
            )
        }
        Text(
            text = countText,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White
        )
    }
}

@Composable
private fun LongVideoCard(
    video: VideoItem,
    isPlaying: Boolean,
    isLiked: Boolean,
    isFollowing: Boolean,
    isOwnVideo: Boolean,
    onPlayClick: () -> Unit,
    onToggleLike: () -> Unit,
    onOpenComments: () -> Unit,
    onToggleFollow: () -> Unit,
    onShare: () -> Unit,
    onReport: () -> Unit
) {
    val strings = LocalAppStrings.current
    Card(
        colors = CardDefaults.cardColors(containerColor = ObsidianCard),
        border = BorderStroke(1.dp, ObsidianBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(ObsidianBlack)
            ) {
                if (isPlaying) {
                    LuckyVideoPlayer(
                        videoUrl = video.videoUrl,
                        isActive = true,
                        useNativeControls = true,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    if (!video.thumbnailUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = video.thumbnailUrl,
                            contentDescription = video.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Image(
                            painter = painterResource(id = R.drawable.img_creator_banner),
                            contentDescription = video.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.3f))
                            .clickable(onClick = onPlayClick),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(GoldPrimary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = "Play",
                                tint = ObsidianBlack,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                }
            }

            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CreatorAvatar(
                        avatarUrl = video.creator?.avatarUrl,
                        username = video.creator?.username ?: "L",
                        sizeDp = 36
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = video.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "@${video.creator?.username ?: "creator"} • ${video.viewsCount} ${strings.viewsLabel}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    if (!isOwnVideo) {
                        OutlinedButton(
                            onClick = onToggleFollow,
                            border = BorderStroke(1.dp, GoldPrimary)
                        ) {
                            Text(
                                text = if (isFollowing) strings.followingAction else strings.followAction,
                                color = GoldPrimary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onToggleLike) {
                            Icon(
                                imageVector = if (isLiked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = strings.likeAction,
                                tint = if (isLiked) CrimsonError else TextSecondary
                            )
                        }
                        Text(video.likesCount.toString(), style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                        Spacer(modifier = Modifier.width(8.dp))
                        IconButton(onClick = onOpenComments) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Comment,
                                contentDescription = strings.commentAction,
                                tint = TextSecondary
                            )
                        }
                        Text(video.commentsCount.toString(), style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                        Spacer(modifier = Modifier.width(8.dp))
                        IconButton(onClick = onShare) {
                            Icon(
                                imageVector = Icons.Filled.Share,
                                contentDescription = strings.shareAction,
                                tint = TextSecondary
                            )
                        }
                    }
                    IconButton(onClick = onReport) {
                        Icon(
                            imageVector = Icons.Filled.Flag,
                            contentDescription = strings.reportAction,
                            tint = TextMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyFeedView(
    onRefresh: () -> Unit,
    onUpload: () -> Unit
) {
    val strings = LocalAppStrings.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_empty_videos),
            contentDescription = strings.emptyFeedTitle,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(180.dp)
                .clip(RoundedCornerShape(22.dp))
        )
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = strings.emptyFeedTitle,
            style = MaterialTheme.typography.titleLarge,
            color = GoldPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = strings.emptyFeedBody,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(
                onClick = onRefresh,
                border = BorderStroke(1.dp, ObsidianBorder)
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, tint = GoldPrimary)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Refresh", color = GoldPrimary)
            }
            Button(
                onClick = onUpload,
                colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary, contentColor = ObsidianBlack)
            ) {
                Text(strings.navUpload)
            }
        }
    }
}
