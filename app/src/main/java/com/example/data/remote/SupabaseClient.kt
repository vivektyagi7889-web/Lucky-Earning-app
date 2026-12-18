package com.example.data.remote

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import com.example.data.model.AuthResponseDto
import com.example.data.model.AuthSession
import com.example.data.model.CommentItem
import com.example.data.model.ContentReport
import com.example.data.model.CreatorRewardsEstimate
import com.example.data.model.FollowRecord
import com.example.data.model.LikeRecord
import com.example.data.model.NotificationItem
import com.example.data.model.PlatformAnalytics
import com.example.data.model.RewardRule
import com.example.data.model.UserProfile
import com.example.data.model.VideoItem
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.TimeUnit

class SupabaseClient(private val context: Context) {

    val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val _realtimeNotificationEvents = MutableSharedFlow<NotificationItem>(extraBufferCapacity = 16)
    val realtimeNotificationEvents: SharedFlow<NotificationItem> = _realtimeNotificationEvents

    private var webSocket: WebSocket? = null
    private var heartbeatJob: Job? = null

    private fun requireConfigured() {
        if (!SupabaseConfig.isConfigured) {
            throw IllegalStateException("Supabase is not configured. Add SUPABASE_URL and SUPABASE_ANON_KEY in AI Studio Secrets.")
        }
    }

    private fun urlEncode(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name())

    private fun parseSupabaseError(body: String, code: Int): String {
        return try {
            val json = JSONObject(body)
            json.optString("msg").ifBlank {
                json.optString("message").ifBlank {
                    json.optString("error_description").ifBlank {
                        json.optString("error").ifBlank { "HTTP $code" }
                    }
                }
            }
        } catch (_: Exception) {
            if (body.isNotBlank()) body.take(180) else "HTTP $code"
        }
    }

    private suspend fun executeRequest(request: Request): String = withContext(Dispatchers.IO) {
        http.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException(parseSupabaseError(body, response.code))
            }
            body
        }
    }

    private fun baseHeaders(accessToken: String? = null): Request.Builder {
        val builder = Request.Builder()
            .header("apikey", SupabaseConfig.anonKey)
            .header("Content-Type", "application/json")
        if (!accessToken.isNullOrBlank()) {
            builder.header("Authorization", "Bearer $accessToken")
        } else if (SupabaseConfig.anonKey.startsWith("eyJ")) {
            builder.header("Authorization", "Bearer ${SupabaseConfig.anonKey}")
        }
        return builder
    }

    // ------------------------------------------------------------------------
    // Authentication
    // ------------------------------------------------------------------------

    suspend fun signUp(
        email: String,
        password: String,
        username: String,
        fullName: String,
        languageCode: String
    ): AuthSession {
        requireConfigured()
        val payload = JSONObject().apply {
            put("email", email.trim())
            put("password", password)
            put("data", JSONObject().apply {
                put("username", username.trim().lowercase())
                put("full_name", fullName.trim())
                put("preferred_language", languageCode)
            })
        }
        val req = baseHeaders()
            .url("${SupabaseConfig.url}/auth/v1/signup")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        val body = executeRequest(req)
        val adapter = moshi.adapter(AuthResponseDto::class.java)
        val dto = adapter.fromJson(body) ?: throw IllegalStateException("Invalid signup response.")
        val accessToken = dto.accessToken
            ?: throw IllegalStateException("Account created! Please verify your email in Supabase Auth before signing in.")
        val refreshToken = dto.refreshToken.orEmpty()
        val user = dto.user ?: throw IllegalStateException("Missing user info in auth response.")
        val expiresAt = (System.currentTimeMillis() / 1000L) + (dto.expiresIn ?: 3600L)

        return AuthSession(
            accessToken = accessToken,
            refreshToken = refreshToken,
            expiresAtEpochSec = expiresAt,
            userId = user.id,
            email = user.email ?: email.trim()
        )
    }

    suspend fun signIn(email: String, password: String): AuthSession {
        requireConfigured()
        val payload = JSONObject().apply {
            put("email", email.trim())
            put("password", password)
        }
        val req = baseHeaders()
            .url("${SupabaseConfig.url}/auth/v1/token?grant_type=password")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        val body = executeRequest(req)
        val adapter = moshi.adapter(AuthResponseDto::class.java)
        val dto = adapter.fromJson(body) ?: throw IllegalStateException("Invalid login response.")
        val accessToken = dto.accessToken ?: throw IllegalStateException("Missing access token.")
        val refreshToken = dto.refreshToken.orEmpty()
        val user = dto.user ?: throw IllegalStateException("Missing user info.")
        val expiresAt = (System.currentTimeMillis() / 1000L) + (dto.expiresIn ?: 3600L)

        return AuthSession(
            accessToken = accessToken,
            refreshToken = refreshToken,
            expiresAtEpochSec = expiresAt,
            userId = user.id,
            email = user.email ?: email.trim()
        )
    }

    suspend fun refreshSession(refreshToken: String): AuthSession {
        requireConfigured()
        val payload = JSONObject().apply {
            put("refresh_token", refreshToken)
        }
        val req = baseHeaders()
            .url("${SupabaseConfig.url}/auth/v1/token?grant_type=refresh_token")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        val body = executeRequest(req)
        val adapter = moshi.adapter(AuthResponseDto::class.java)
        val dto = adapter.fromJson(body) ?: throw IllegalStateException("Session refresh failed.")
        val accessToken = dto.accessToken ?: throw IllegalStateException("Missing refreshed token.")
        val newRefresh = dto.refreshToken ?: refreshToken
        val user = dto.user ?: throw IllegalStateException("Missing user info.")
        val expiresAt = (System.currentTimeMillis() / 1000L) + (dto.expiresIn ?: 3600L)

        return AuthSession(
            accessToken = accessToken,
            refreshToken = newRefresh,
            expiresAtEpochSec = expiresAt,
            userId = user.id,
            email = user.email.orEmpty()
        )
    }

    suspend fun signOut(accessToken: String) {
        if (!SupabaseConfig.isConfigured) return
        val req = baseHeaders(accessToken)
            .url("${SupabaseConfig.url}/auth/v1/logout")
            .post("{}".toRequestBody(jsonMediaType))
            .build()
        runCatching { executeRequest(req) }
        disconnectRealtime()
    }

    // ------------------------------------------------------------------------
    // PostgREST Queries
    // ------------------------------------------------------------------------

    private inline fun <reified T> decodeList(json: String): List<T> {
        val type = Types.newParameterizedType(List::class.java, T::class.java)
        val adapter = moshi.adapter<List<T>>(type)
        return adapter.fromJson(json).orEmpty()
    }

    suspend fun fetchUserProfile(userId: String, accessToken: String?): UserProfile? {
        requireConfigured()
        val req = baseHeaders(accessToken)
            .url("${SupabaseConfig.url}/rest/v1/profiles?id=eq.${urlEncode(userId)}&select=*")
            .get()
            .build()
        return decodeList<UserProfile>(executeRequest(req)).firstOrNull()
    }

    suspend fun updateOwnProfile(
        userId: String,
        accessToken: String,
        fullName: String,
        bio: String,
        avatarUrl: String?,
        preferredLanguage: String
    ): UserProfile {
        requireConfigured()
        val payload = JSONObject().apply {
            put("full_name", fullName.trim())
            put("bio", bio.trim())
            put("preferred_language", preferredLanguage)
            if (avatarUrl != null) put("avatar_url", avatarUrl)
        }
        val req = baseHeaders(accessToken)
            .header("Prefer", "return=representation")
            .url("${SupabaseConfig.url}/rest/v1/profiles?id=eq.${urlEncode(userId)}")
            .patch(payload.toString().toRequestBody(jsonMediaType))
            .build()
        return decodeList<UserProfile>(executeRequest(req)).firstOrNull()
            ?: throw IllegalStateException("Profile update failed.")
    }

    suspend fun fetchVideos(
        accessToken: String?,
        videoType: String? = null,
        status: String? = "approved",
        creatorId: String? = null,
        limit: Int = 40
    ): List<VideoItem> {
        requireConfigured()
        val filters = mutableListOf(
            "select=*,creator:users!videos_creator_id_fkey(id,username,full_name,avatar_url)",
            "order=created_at.desc",
            "limit=$limit"
        )
        if (!status.isNullOrBlank()) filters.add("status=eq.${urlEncode(status)}")
        if (!videoType.isNullOrBlank()) filters.add("video_type=eq.${urlEncode(videoType)}")
        if (!creatorId.isNullOrBlank()) filters.add("creator_id=eq.${urlEncode(creatorId)}")

        val req = baseHeaders(accessToken)
            .url("${SupabaseConfig.url}/rest/v1/videos?${filters.joinToString("&")}")
            .get()
            .build()
        return decodeList(executeRequest(req))
    }

    suspend fun searchUsers(query: String, accessToken: String?): List<UserProfile> {
        requireConfigured()
        val clean = query.trim().replace("%", "").replace("*", "")
        if (clean.isBlank()) return emptyList()
        val encoded = urlEncode("*$clean*")
        val req = baseHeaders(accessToken)
            .url("${SupabaseConfig.url}/rest/v1/users?or=(username.ilike.$encoded,full_name.ilike.$encoded)&is_suspended=eq.false&select=*&limit=20")
            .get()
            .build()
        return decodeList(executeRequest(req))
    }

    suspend fun searchVideos(query: String, accessToken: String?): List<VideoItem> {
        requireConfigured()
        val clean = query.trim().replace("%", "").replace("*", "")
        if (clean.isBlank()) return emptyList()
        val encoded = urlEncode("*$clean*")
        val req = baseHeaders(accessToken)
            .url("${SupabaseConfig.url}/rest/v1/videos?status=eq.approved&or=(title.ilike.$encoded,description.ilike.$encoded)&select=*,creator:users!videos_creator_id_fkey(id,username,full_name,avatar_url)&order=views_count.desc&limit=30")
            .get()
            .build()
        return decodeList(executeRequest(req))
    }

    suspend fun createVideoRecord(
        accessToken: String,
        creatorId: String,
        title: String,
        description: String,
        videoType: String,
        videoUrl: String,
        thumbnailUrl: String?,
        durationSeconds: Int,
        tags: List<String>,
        language: String
    ): VideoItem {
        requireConfigured()
        val payload = JSONObject().apply {
            put("creator_id", creatorId)
            put("title", title.trim())
            put("description", description.trim())
            put("video_type", videoType)
            put("video_url", videoUrl)
            if (thumbnailUrl != null) put("thumbnail_url", thumbnailUrl)
            put("duration_seconds", durationSeconds.coerceAtLeast(0))
            put("tags", JSONArray(tags))
            put("language", language)
            put("status", "pending")
        }
        val req = baseHeaders(accessToken)
            .header("Prefer", "return=representation")
            .url("${SupabaseConfig.url}/rest/v1/videos?select=*,creator:users!videos_creator_id_fkey(id,username,full_name,avatar_url)")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()
        return decodeList<VideoItem>(executeRequest(req)).firstOrNull()
            ?: throw IllegalStateException("Failed to create video record.")
    }

    suspend fun fetchUserLikedVideoIds(userId: String, accessToken: String): Set<String> {
        requireConfigured()
        val req = baseHeaders(accessToken)
            .url("${SupabaseConfig.url}/rest/v1/likes?user_id=eq.${urlEncode(userId)}&select=id,video_id,user_id")
            .get()
            .build()
        return decodeList<LikeRecord>(executeRequest(req)).map { it.videoId }.toSet()
    }

    suspend fun likeVideo(userId: String, videoId: String, accessToken: String) {
        requireConfigured()
        val payload = JSONObject().apply {
            put("user_id", userId)
            put("video_id", videoId)
        }
        val req = baseHeaders(accessToken)
            .header("Prefer", "resolution=ignore-duplicates")
            .url("${SupabaseConfig.url}/rest/v1/likes")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()
        executeRequest(req)
    }

    suspend fun unlikeVideo(userId: String, videoId: String, accessToken: String) {
        requireConfigured()
        val req = baseHeaders(accessToken)
            .url("${SupabaseConfig.url}/rest/v1/likes?user_id=eq.${urlEncode(userId)}&video_id=eq.${urlEncode(videoId)}")
            .delete()
            .build()
        executeRequest(req)
    }

    suspend fun fetchFollowingIds(userId: String, accessToken: String): Set<String> {
        requireConfigured()
        val req = baseHeaders(accessToken)
            .url("${SupabaseConfig.url}/rest/v1/follows?follower_id=eq.${urlEncode(userId)}&select=id,follower_id,following_id")
            .get()
            .build()
        return decodeList<FollowRecord>(executeRequest(req)).map { it.followingId }.toSet()
    }

    suspend fun followUser(followerId: String, targetUserId: String, accessToken: String) {
        requireConfigured()
        val payload = JSONObject().apply {
            put("follower_id", followerId)
            put("following_id", targetUserId)
        }
        val req = baseHeaders(accessToken)
            .header("Prefer", "resolution=ignore-duplicates")
            .url("${SupabaseConfig.url}/rest/v1/follows")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()
        executeRequest(req)
    }

    suspend fun unfollowUser(followerId: String, targetUserId: String, accessToken: String) {
        requireConfigured()
        val req = baseHeaders(accessToken)
            .url("${SupabaseConfig.url}/rest/v1/follows?follower_id=eq.${urlEncode(followerId)}&following_id=eq.${urlEncode(targetUserId)}")
            .delete()
            .build()
        executeRequest(req)
    }

    suspend fun fetchComments(videoId: String, accessToken: String?): List<CommentItem> {
        requireConfigured()
        val req = baseHeaders(accessToken)
            .url("${SupabaseConfig.url}/rest/v1/comments?video_id=eq.${urlEncode(videoId)}&select=*,author:users!comments_user_id_fkey(id,username,full_name,avatar_url)&order=created_at.desc&limit=100")
            .get()
            .build()
        return decodeList(executeRequest(req))
    }

    suspend fun postComment(videoId: String, userId: String, content: String, accessToken: String): CommentItem {
        requireConfigured()
        val payload = JSONObject().apply {
            put("video_id", videoId)
            put("user_id", userId)
            put("content", content.trim())
        }
        val req = baseHeaders(accessToken)
            .header("Prefer", "return=representation")
            .url("${SupabaseConfig.url}/rest/v1/comments?select=*,author:users!comments_user_id_fkey(id,username,full_name,avatar_url)")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()
        return decodeList<CommentItem>(executeRequest(req)).firstOrNull()
            ?: throw IllegalStateException("Failed to post comment.")
    }

    suspend fun fetchNotifications(userId: String, accessToken: String): List<NotificationItem> {
        requireConfigured()
        val req = baseHeaders(accessToken)
            .url("${SupabaseConfig.url}/rest/v1/notifications?recipient_id=eq.${urlEncode(userId)}&order=created_at.desc&limit=50")
            .get()
            .build()
        return decodeList(executeRequest(req))
    }

    suspend fun markAllNotificationsRead(userId: String, accessToken: String) {
        requireConfigured()
        val payload = JSONObject().apply { put("is_read", true) }
        val req = baseHeaders(accessToken)
            .url("${SupabaseConfig.url}/rest/v1/notifications?recipient_id=eq.${urlEncode(userId)}&is_read=eq.false")
            .patch(payload.toString().toRequestBody(jsonMediaType))
            .build()
        executeRequest(req)
    }

    suspend fun fetchRewardRules(accessToken: String?): List<RewardRule> {
        requireConfigured()
        val req = baseHeaders(accessToken)
            .url("${SupabaseConfig.url}/rest/v1/reward_rules?order=created_at.asc")
            .get()
            .build()
        return decodeList(executeRequest(req))
    }

    suspend fun fetchCreatorEstimatedRewards(creatorId: String, accessToken: String): CreatorRewardsEstimate {
        requireConfigured()
        val payload = JSONObject().apply { put("p_creator_id", creatorId) }
        val req = baseHeaders(accessToken)
            .url("${SupabaseConfig.url}/rest/v1/rpc/get_creator_estimated_rewards")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()
        val body = executeRequest(req)
        return moshi.adapter(CreatorRewardsEstimate::class.java).fromJson(body)
            ?: CreatorRewardsEstimate(creatorId = creatorId)
    }

    suspend fun incrementVideoView(videoId: String, watchSeconds: Int = 0, accessToken: String?) {
        if (!SupabaseConfig.isConfigured) return
        val payload = JSONObject().apply {
            put("p_video_id", videoId)
            put("p_watch_seconds", watchSeconds)
        }
        val req = baseHeaders(accessToken)
            .url("${SupabaseConfig.url}/rest/v1/rpc/increment_video_view")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()
        runCatching { executeRequest(req) }
    }

    suspend fun incrementVideoShare(videoId: String, accessToken: String?) {
        if (!SupabaseConfig.isConfigured) return
        val payload = JSONObject().apply { put("p_video_id", videoId) }
        val req = baseHeaders(accessToken)
            .url("${SupabaseConfig.url}/rest/v1/rpc/increment_video_share")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()
        runCatching { executeRequest(req) }
    }

    suspend fun submitReport(
        reporterId: String,
        videoId: String,
        reason: String,
        details: String,
        accessToken: String
    ) {
        requireConfigured()
        val payload = JSONObject().apply {
            put("reporter_id", reporterId)
            put("video_id", videoId)
            put("reason", reason.trim())
            put("details", details.trim())
        }
        val req = baseHeaders(accessToken)
            .url("${SupabaseConfig.url}/rest/v1/content_reports")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()
        executeRequest(req)
    }

    // ------------------------------------------------------------------------
    // Admin Operations (Verified by Supabase RLS + is_admin())
    // ------------------------------------------------------------------------

    suspend fun fetchPlatformAnalytics(accessToken: String): PlatformAnalytics {
        requireConfigured()
        val req = baseHeaders(accessToken)
            .url("${SupabaseConfig.url}/rest/v1/rpc/get_platform_analytics")
            .post("{}".toRequestBody(jsonMediaType))
            .build()
        val body = executeRequest(req)
        return moshi.adapter(PlatformAnalytics::class.java).fromJson(body) ?: PlatformAnalytics()
    }

    suspend fun fetchAllUsersAdmin(accessToken: String): List<UserProfile> {
        requireConfigured()
        val req = baseHeaders(accessToken)
            .url("${SupabaseConfig.url}/rest/v1/profiles?order=created_at.desc&limit=100")
            .get()
            .build()
        return decodeList(executeRequest(req))
    }

    suspend fun setUserSuspendedAdmin(targetUserId: String, suspended: Boolean, accessToken: String) {
        requireConfigured()
        val payload = JSONObject().apply { put("is_suspended", suspended) }
        val req = baseHeaders(accessToken)
            .url("${SupabaseConfig.url}/rest/v1/profiles?id=eq.${urlEncode(targetUserId)}")
            .patch(payload.toString().toRequestBody(jsonMediaType))
            .build()
        executeRequest(req)
    }

    suspend fun moderateVideoAdmin(
        videoId: String,
        newStatus: String,
        rejectionReason: String?,
        accessToken: String
    ) {
        requireConfigured()
        val payload = JSONObject().apply {
            put("status", newStatus)
            if (rejectionReason != null) put("rejection_reason", rejectionReason)
        }
        val req = baseHeaders(accessToken)
            .url("${SupabaseConfig.url}/rest/v1/videos?id=eq.${urlEncode(videoId)}")
            .patch(payload.toString().toRequestBody(jsonMediaType))
            .build()
        executeRequest(req)
    }

    suspend fun fetchOpenReportsAdmin(accessToken: String): List<ContentReport> {
        requireConfigured()
        val req = baseHeaders(accessToken)
            .url("${SupabaseConfig.url}/rest/v1/content_reports?order=created_at.desc&limit=100")
            .get()
            .build()
        return decodeList(executeRequest(req))
    }

    suspend fun updateReportStatusAdmin(
        reportId: String,
        status: String,
        reviewerId: String,
        accessToken: String
    ) {
        requireConfigured()
        val payload = JSONObject().apply {
            put("status", status)
            put("reviewed_by", reviewerId)
        }
        val req = baseHeaders(accessToken)
            .url("${SupabaseConfig.url}/rest/v1/content_reports?id=eq.${urlEncode(reportId)}")
            .patch(payload.toString().toRequestBody(jsonMediaType))
            .build()
        executeRequest(req)
    }

    suspend fun updateRewardRuleAdmin(
        ruleId: String,
        pointsPerUnit: Double,
        isActive: Boolean,
        adminId: String,
        accessToken: String
    ) {
        requireConfigured()
        val payload = JSONObject().apply {
            put("points_per_unit", pointsPerUnit)
            put("is_active", isActive)
            put("updated_by", adminId)
        }
        val req = baseHeaders(accessToken)
            .url("${SupabaseConfig.url}/rest/v1/reward_rules?id=eq.${urlEncode(ruleId)}")
            .patch(payload.toString().toRequestBody(jsonMediaType))
            .build()
        executeRequest(req)
    }

    // ------------------------------------------------------------------------
    // Storage Upload (Uses Android Photo Picker URI via ContentResolver)
    // ------------------------------------------------------------------------

    suspend fun uploadUriToBucket(
        bucket: String,
        userId: String,
        uri: Uri,
        accessToken: String,
        defaultExtension: String
    ): String = withContext(Dispatchers.IO) {
        requireConfigured()
        val resolver = context.contentResolver
        val mime = resolver.getType(uri) ?: if (bucket == "videos") "video/mp4" else "image/jpeg"
        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: defaultExtension
        val objectPath = "$userId/${UUID.randomUUID()}.$ext"

        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Unable to read selected file.")

        val req = Request.Builder()
            .url("${SupabaseConfig.url}/storage/v1/object/$bucket/$objectPath")
            .header("apikey", SupabaseConfig.anonKey)
            .header("Authorization", "Bearer $accessToken")
            .header("Content-Type", mime)
            .header("x-upsert", "true")
            .post(bytes.toRequestBody(mime.toMediaType()))
            .build()

        executeRequest(req)
        "${SupabaseConfig.url}/storage/v1/object/public/$bucket/$objectPath"
    }

    // ------------------------------------------------------------------------
    // Supabase Realtime WebSocket for Notifications
    // ------------------------------------------------------------------------

    fun connectRealtimeNotifications(userId: String, accessToken: String, scope: CoroutineScope) {
        if (!SupabaseConfig.isConfigured) return
        disconnectRealtime()

        val req = Request.Builder()
            .url(SupabaseConfig.realtimeWebSocketUrl())
            .build()

        val topic = "realtime:public:notifications"
        webSocket = http.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val joinPayload = JSONObject().apply {
                    put("topic", topic)
                    put("event", "phx_join")
                    put("ref", "1")
                    put("payload", JSONObject().apply {
                        put("config", JSONObject().apply {
                            put("postgres_changes", JSONArray().apply {
                                put(JSONObject().apply {
                                    put("event", "INSERT")
                                    put("schema", "public")
                                    put("table", "notifications")
                                    put("filter", "recipient_id=eq.$userId")
                                })
                            })
                        })
                        put("access_token", accessToken)
                    })
                }
                webSocket.send(joinPayload.toString())

                heartbeatJob = scope.launch(Dispatchers.IO) {
                    while (isActive) {
                        delay(25_000L)
                        val hb = JSONObject().apply {
                            put("topic", "phoenix")
                            put("event", "heartbeat")
                            put("payload", JSONObject())
                            put("ref", System.currentTimeMillis().toString())
                        }
                        webSocket.send(hb.toString())
                    }
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                runCatching {
                    val root = JSONObject(text)
                    if (root.optString("event") == "postgres_changes") {
                        val record = root.optJSONObject("payload")
                            ?.optJSONObject("data")
                            ?.optJSONObject("record") ?: return
                        val item = moshi.adapter(NotificationItem::class.java).fromJson(record.toString())
                        if (item != null) {
                            _realtimeNotificationEvents.tryEmit(item)
                        }
                    }
                }
            }
        })
    }

    fun disconnectRealtime() {
        heartbeatJob?.cancel()
        heartbeatJob = null
        webSocket?.close(1000, "Client disconnected")
        webSocket = null
    }
}
