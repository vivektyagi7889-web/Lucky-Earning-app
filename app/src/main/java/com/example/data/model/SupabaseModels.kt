package com.example.data.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class AuthSession(
    @Json(name = "access_token") val accessToken: String,
    @Json(name = "refresh_token") val refreshToken: String,
    @Json(name = "expires_at") val expiresAtEpochSec: Long = 0L,
    val userId: String = "",
    val email: String = ""
)

@JsonClass(generateAdapter = true)
data class AuthUserDto(
    val id: String,
    val email: String? = null
)

@JsonClass(generateAdapter = true)
data class AuthResponseDto(
    @Json(name = "access_token") val accessToken: String? = null,
    @Json(name = "refresh_token") val refreshToken: String? = null,
    @Json(name = "expires_in") val expiresIn: Long? = null,
    val user: AuthUserDto? = null
)

@JsonClass(generateAdapter = true)
data class UserProfileSummary(
    val id: String,
    val username: String,
    @Json(name = "full_name") val fullName: String = "",
    @Json(name = "avatar_url") val avatarUrl: String? = null
)

@JsonClass(generateAdapter = true)
data class UserProfile(
    val id: String,
    val username: String,
    @Json(name = "full_name") val fullName: String = "",
    val bio: String = "",
    @Json(name = "avatar_url") val avatarUrl: String? = null,
    val role: String = "user",
    @Json(name = "preferred_language") val preferredLanguage: String = "en",
    @Json(name = "is_suspended") val isSuspended: Boolean = false,
    @Json(name = "followers_count") val followersCount: Long = 0L,
    @Json(name = "following_count") val followingCount: Long = 0L,
    @Json(name = "created_at") val createdAt: String = ""
) {
    val isAdmin: Boolean get() = role == "admin" && !isSuspended
}

@JsonClass(generateAdapter = true)
data class VideoItem(
    val id: String,
    @Json(name = "creator_id") val creatorId: String,
    val title: String,
    val description: String = "",
    @Json(name = "video_type") val videoType: String = "short",
    @Json(name = "video_url") val videoUrl: String,
    @Json(name = "thumbnail_url") val thumbnailUrl: String? = null,
    @Json(name = "duration_seconds") val durationSeconds: Int = 0,
    val tags: List<String> = emptyList(),
    val language: String = "en",
    val status: String = "pending",
    @Json(name = "rejection_reason") val rejectionReason: String? = null,
    @Json(name = "views_count") val viewsCount: Long = 0L,
    @Json(name = "likes_count") val likesCount: Long = 0L,
    @Json(name = "comments_count") val commentsCount: Long = 0L,
    @Json(name = "shares_count") val sharesCount: Long = 0L,
    @Json(name = "watch_seconds_total") val watchSecondsTotal: Long = 0L,
    @Json(name = "created_at") val createdAt: String = "",
    val creator: UserProfileSummary? = null
)

@JsonClass(generateAdapter = true)
data class CommentItem(
    val id: String,
    @Json(name = "video_id") val videoId: String,
    @Json(name = "user_id") val userId: String,
    val content: String,
    @Json(name = "created_at") val createdAt: String = "",
    val author: UserProfileSummary? = null
)

@JsonClass(generateAdapter = true)
data class LikeRecord(
    val id: String,
    @Json(name = "video_id") val videoId: String,
    @Json(name = "user_id") val userId: String
)

@JsonClass(generateAdapter = true)
data class FollowRecord(
    val id: String,
    @Json(name = "follower_id") val followerId: String,
    @Json(name = "following_id") val followingId: String
)

@JsonClass(generateAdapter = true)
data class NotificationItem(
    val id: String,
    @Json(name = "recipient_id") val recipientId: String,
    @Json(name = "actor_id") val actorId: String? = null,
    val type: String,
    @Json(name = "video_id") val videoId: String? = null,
    val title: String,
    val body: String = "",
    @Json(name = "is_read") val isRead: Boolean = false,
    @Json(name = "created_at") val createdAt: String = ""
)

@JsonClass(generateAdapter = true)
data class RewardRule(
    val id: String,
    @Json(name = "rule_key") val ruleKey: String,
    @Json(name = "title_en") val titleEn: String,
    @Json(name = "title_hi") val titleHi: String,
    @Json(name = "description_en") val descriptionEn: String,
    @Json(name = "description_hi") val descriptionHi: String,
    @Json(name = "points_per_unit") val pointsPerUnit: Double,
    @Json(name = "unit_label") val unitLabel: String,
    @Json(name = "max_points_cap") val maxPointsCap: Double? = null,
    @Json(name = "is_active") val isActive: Boolean = true
)

@JsonClass(generateAdapter = true)
data class RewardBreakdownItem(
    @Json(name = "rule_key") val ruleKey: String,
    @Json(name = "title_en") val titleEn: String,
    @Json(name = "title_hi") val titleHi: String,
    @Json(name = "unit_label") val unitLabel: String,
    @Json(name = "points_per_unit") val pointsPerUnit: Double,
    @Json(name = "estimated_points") val estimatedPoints: Double
)

@JsonClass(generateAdapter = true)
data class CreatorMetrics(
    @Json(name = "approved_views") val approvedViews: Long = 0L,
    @Json(name = "approved_likes") val approvedLikes: Long = 0L,
    @Json(name = "approved_comments") val approvedComments: Long = 0L,
    @Json(name = "approved_shares") val approvedShares: Long = 0L,
    val followers: Long = 0L
)

@JsonClass(generateAdapter = true)
data class CreatorRewardsEstimate(
    @Json(name = "creator_id") val creatorId: String = "",
    @Json(name = "is_real_money") val isRealMoney: Boolean = false,
    @Json(name = "withdrawals_enabled") val withdrawalsEnabled: Boolean = false,
    @Json(name = "total_estimated_points") val totalEstimatedPoints: Double = 0.0,
    val metrics: CreatorMetrics = CreatorMetrics(),
    val breakdown: List<RewardBreakdownItem> = emptyList()
)

@JsonClass(generateAdapter = true)
data class ContentReport(
    val id: String,
    @Json(name = "reporter_id") val reporterId: String,
    @Json(name = "video_id") val videoId: String,
    val reason: String,
    val details: String = "",
    val status: String = "open",
    @Json(name = "created_at") val createdAt: String = ""
)

@JsonClass(generateAdapter = true)
data class PlatformAnalytics(
    @Json(name = "total_users") val totalUsers: Long = 0L,
    @Json(name = "suspended_users") val suspendedUsers: Long = 0L,
    @Json(name = "total_videos") val totalVideos: Long = 0L,
    @Json(name = "pending_videos") val pendingVideos: Long = 0L,
    @Json(name = "approved_videos") val approvedVideos: Long = 0L,
    @Json(name = "rejected_videos") val rejectedVideos: Long = 0L,
    @Json(name = "open_reports") val openReports: Long = 0L,
    @Json(name = "total_views") val totalViews: Long = 0L,
    @Json(name = "total_likes") val totalLikes: Long = 0L
)
