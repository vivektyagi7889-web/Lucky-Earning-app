package com.example.data.remote

import android.net.Uri
import com.example.core.i18n.AppLanguage
import com.example.data.local.SessionStore
import com.example.data.model.AuthSession
import com.example.data.model.CommentItem
import com.example.data.model.ContentReport
import com.example.data.model.CreatorRewardsEstimate
import com.example.data.model.NotificationItem
import com.example.data.model.PlatformAnalytics
import com.example.data.model.RewardRule
import com.example.data.model.UserProfile
import com.example.data.model.VideoItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.firstOrNull

class LuckyRepository(
    private val client: SupabaseClient,
    private val sessionStore: SessionStore
) {
    val sessionFlow: Flow<AuthSession?> = sessionStore.sessionFlow
    val languageFlow: Flow<AppLanguage> = sessionStore.languageFlow
    val realtimeNotifications: SharedFlow<NotificationItem> = client.realtimeNotificationEvents

    val isBackendConfigured: Boolean
        get() = SupabaseConfig.isConfigured

    suspend fun setLanguage(language: AppLanguage) {
        sessionStore.setLanguage(language)
    }

    suspend fun getValidSession(): AuthSession? {
        val current = sessionStore.sessionFlow.firstOrNull() ?: return null
        val nowSec = System.currentTimeMillis() / 1000L
        return if (current.expiresAtEpochSec > nowSec + 60L) {
            current
        } else {
            runCatching {
                val refreshed = client.refreshSession(current.refreshToken)
                sessionStore.saveSession(refreshed)
                refreshed
            }.getOrElse {
                sessionStore.clearSession()
                null
            }
        }
    }

    suspend fun signIn(email: String, password: String): Result<UserProfile> = runCatching {
        val session = client.signIn(email, password)
        sessionStore.saveSession(session)
        client.fetchUserProfile(session.userId, session.accessToken)
            ?: throw IllegalStateException("Profile not found in public.users.")
    }

    suspend fun signUp(
        email: String,
        password: String,
        username: String,
        fullName: String,
        language: AppLanguage
    ): Result<UserProfile> = runCatching {
        val session = client.signUp(email, password, username, fullName, language.code)
        sessionStore.saveSession(session)
        client.fetchUserProfile(session.userId, session.accessToken)
            ?: UserProfile(
                id = session.userId,
                username = username.trim().lowercase(),
                fullName = fullName.trim(),
                preferredLanguage = language.code
            )
    }

    suspend fun signOut() {
        val session = sessionStore.sessionFlow.firstOrNull()
        if (session != null) {
            client.signOut(session.accessToken)
        }
        sessionStore.clearSession()
    }

    suspend fun fetchCurrentProfile(): Result<UserProfile?> = runCatching {
        val session = getValidSession() ?: return@runCatching null
        client.fetchUserProfile(session.userId, session.accessToken)
    }

    suspend fun updateProfile(
        fullName: String,
        bio: String,
        avatarUri: Uri?,
        language: AppLanguage
    ): Result<UserProfile> = runCatching {
        val session = getValidSession() ?: throw IllegalStateException("Sign in required.")
        val avatarUrl = if (avatarUri != null) {
            client.uploadUriToBucket("avatars", session.userId, avatarUri, session.accessToken, "jpg")
        } else {
            null
        }
        client.updateOwnProfile(
            userId = session.userId,
            accessToken = session.accessToken,
            fullName = fullName,
            bio = bio,
            avatarUrl = avatarUrl,
            preferredLanguage = language.code
        )
    }

    suspend fun fetchFeedVideos(videoType: String? = null): Result<List<VideoItem>> = runCatching {
        val session = getValidSession()
        client.fetchVideos(
            accessToken = session?.accessToken,
            videoType = videoType,
            status = "approved"
        )
    }

    suspend fun fetchMyVideos(): Result<List<VideoItem>> = runCatching {
        val session = getValidSession() ?: throw IllegalStateException("Sign in required.")
        client.fetchVideos(
            accessToken = session.accessToken,
            videoType = null,
            status = null,
            creatorId = session.userId
        )
    }

    suspend fun uploadVideo(
        videoUri: Uri,
        thumbnailUri: Uri?,
        title: String,
        description: String,
        videoType: String,
        durationSeconds: Int,
        tagsRaw: String,
        language: AppLanguage
    ): Result<VideoItem> = runCatching {
        val session = getValidSession() ?: throw IllegalStateException("Sign in required.")
        val videoUrl = client.uploadUriToBucket("videos", session.userId, videoUri, session.accessToken, "mp4")
        val thumbUrl = thumbnailUri?.let {
            client.uploadUriToBucket("thumbnails", session.userId, it, session.accessToken, "jpg")
        }
        val tags = tagsRaw.split(",")
            .map { it.trim().removePrefix("#") }
            .filter { it.isNotBlank() }
            .take(10)

        client.createVideoRecord(
            accessToken = session.accessToken,
            creatorId = session.userId,
            title = title,
            description = description,
            videoType = videoType,
            videoUrl = videoUrl,
            thumbnailUrl = thumbUrl,
            durationSeconds = durationSeconds,
            tags = tags,
            language = language.code
        )
    }

    suspend fun fetchLikedIds(): Set<String> {
        val session = getValidSession() ?: return emptySet()
        return runCatching { client.fetchUserLikedVideoIds(session.userId, session.accessToken) }
            .getOrDefault(emptySet())
    }

    suspend fun fetchFollowingIds(): Set<String> {
        val session = getValidSession() ?: return emptySet()
        return runCatching { client.fetchFollowingIds(session.userId, session.accessToken) }
            .getOrDefault(emptySet())
    }

    suspend fun toggleLike(videoId: String, currentlyLiked: Boolean): Result<Boolean> = runCatching {
        val session = getValidSession() ?: throw IllegalStateException("Sign in to like videos.")
        if (currentlyLiked) {
            client.unlikeVideo(session.userId, videoId, session.accessToken)
            false
        } else {
            client.likeVideo(session.userId, videoId, session.accessToken)
            true
        }
    }

    suspend fun toggleFollow(targetUserId: String, currentlyFollowing: Boolean): Result<Boolean> = runCatching {
        val session = getValidSession() ?: throw IllegalStateException("Sign in to follow creators.")
        if (currentlyFollowing) {
            client.unfollowUser(session.userId, targetUserId, session.accessToken)
            false
        } else {
            client.followUser(session.userId, targetUserId, session.accessToken)
            true
        }
    }

    suspend fun fetchComments(videoId: String): Result<List<CommentItem>> = runCatching {
        val session = getValidSession()
        client.fetchComments(videoId, session?.accessToken)
    }

    suspend fun postComment(videoId: String, content: String): Result<CommentItem> = runCatching {
        val session = getValidSession() ?: throw IllegalStateException("Sign in to comment.")
        client.postComment(videoId, session.userId, content, session.accessToken)
    }

    suspend fun search(query: String): Result<Pair<List<UserProfile>, List<VideoItem>>> = runCatching {
        val session = getValidSession()
        val users = client.searchUsers(query, session?.accessToken)
        val videos = client.searchVideos(query, session?.accessToken)
        users to videos
    }

    suspend fun fetchNotifications(): Result<List<NotificationItem>> = runCatching {
        val session = getValidSession() ?: return@runCatching emptyList()
        client.fetchNotifications(session.userId, session.accessToken)
    }

    suspend fun markAllNotificationsRead(): Result<Unit> = runCatching {
        val session = getValidSession() ?: return@runCatching
        client.markAllNotificationsRead(session.userId, session.accessToken)
    }

    suspend fun fetchRewardRules(): Result<List<RewardRule>> = runCatching {
        val session = getValidSession()
        client.fetchRewardRules(session?.accessToken)
    }

    suspend fun fetchCreatorRewardsEstimate(): Result<CreatorRewardsEstimate?> = runCatching {
        val session = getValidSession() ?: return@runCatching null
        client.fetchCreatorEstimatedRewards(session.userId, session.accessToken)
    }

    suspend fun recordView(videoId: String, watchSeconds: Int = 5) {
        val session = getValidSession()
        client.incrementVideoView(videoId, watchSeconds, session?.accessToken)
    }

    suspend fun recordShare(videoId: String) {
        val session = getValidSession()
        client.incrementVideoShare(videoId, session?.accessToken)
    }

    suspend fun submitReport(videoId: String, reason: String, details: String): Result<Unit> = runCatching {
        val session = getValidSession() ?: throw IllegalStateException("Sign in to report content.")
        client.submitReport(session.userId, videoId, reason, details, session.accessToken)
    }

    // Admin actions
    suspend fun fetchAdminDashboard(): Result<AdminSnapshot> = runCatching {
        val session = getValidSession() ?: throw IllegalStateException("Admin sign in required.")
        val analytics = client.fetchPlatformAnalytics(session.accessToken)
        val videos = client.fetchVideos(session.accessToken, videoType = null, status = null, limit = 80)
        val reports = client.fetchOpenReportsAdmin(session.accessToken)
        val users = client.fetchAllUsersAdmin(session.accessToken)
        val rules = client.fetchRewardRules(session.accessToken)
        AdminSnapshot(analytics, videos, reports, users, rules)
    }

    suspend fun moderateVideo(videoId: String, status: String, reason: String?): Result<Unit> = runCatching {
        val session = getValidSession() ?: throw IllegalStateException("Admin sign in required.")
        client.moderateVideoAdmin(videoId, status, reason, session.accessToken)
    }

    suspend fun setUserSuspended(userId: String, suspended: Boolean): Result<Unit> = runCatching {
        val session = getValidSession() ?: throw IllegalStateException("Admin sign in required.")
        client.setUserSuspendedAdmin(userId, suspended, session.accessToken)
    }

    suspend fun resolveReport(reportId: String, status: String): Result<Unit> = runCatching {
        val session = getValidSession() ?: throw IllegalStateException("Admin sign in required.")
        client.updateReportStatusAdmin(reportId, status, session.userId, session.accessToken)
    }

    suspend fun updateRewardRule(ruleId: String, pointsPerUnit: Double, isActive: Boolean): Result<Unit> = runCatching {
        val session = getValidSession() ?: throw IllegalStateException("Admin sign in required.")
        client.updateRewardRuleAdmin(ruleId, pointsPerUnit, isActive, session.userId, session.accessToken)
    }

    fun startRealtime(userId: String, accessToken: String, scope: CoroutineScope) {
        client.connectRealtimeNotifications(userId, accessToken, scope)
    }

    fun stopRealtime() {
        client.disconnectRealtime()
    }
}

data class AdminSnapshot(
    val analytics: PlatformAnalytics,
    val videos: List<VideoItem>,
    val reports: List<ContentReport>,
    val users: List<UserProfile>,
    val rewardRules: List<RewardRule>
)
