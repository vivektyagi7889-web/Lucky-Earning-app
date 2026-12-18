package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.i18n.AppLanguage
import com.example.data.local.SessionStore
import com.example.data.model.CommentItem
import com.example.data.model.CreatorRewardsEstimate
import com.example.data.model.NotificationItem
import com.example.data.model.RewardRule
import com.example.data.model.UserProfile
import com.example.data.model.VideoItem
import com.example.data.remote.AdminSnapshot
import com.example.data.remote.LuckyRepository
import com.example.data.remote.SupabaseClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LuckyUiState(
    val language: AppLanguage = AppLanguage.EN,
    val isBackendConfigured: Boolean = false,
    val isLoadingFeed: Boolean = false,
    val isAuthBusy: Boolean = false,
    val isUploading: Boolean = false,
    val currentUser: UserProfile? = null,
    val shortsFeed: List<VideoItem> = emptyList(),
    val longVideosFeed: List<VideoItem> = emptyList(),
    val myVideos: List<VideoItem> = emptyList(),
    val likedVideoIds: Set<String> = emptySet(),
    val followingUserIds: Set<String> = emptySet(),
    val activeCommentsVideo: VideoItem? = null,
    val comments: List<CommentItem> = emptyList(),
    val isLoadingComments: Boolean = false,
    val searchQuery: String = "",
    val searchUsers: List<UserProfile> = emptyList(),
    val searchVideos: List<VideoItem> = emptyList(),
    val isSearching: Boolean = false,
    val notifications: List<NotificationItem> = emptyList(),
    val rewardRules: List<RewardRule> = emptyList(),
    val rewardsEstimate: CreatorRewardsEstimate? = null,
    val adminSnapshot: AdminSnapshot? = null,
    val isLoadingAdmin: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
) {
    val unreadNotificationsCount: Int
        get() = notifications.count { !it.isRead }
}

class LuckyViewModel(application: Application) : AndroidViewModel(application) {

    private val sessionStore = SessionStore(application.applicationContext)
    private val client = SupabaseClient(application.applicationContext)
    private val repository = LuckyRepository(client, sessionStore)

    private val _uiState = MutableStateFlow(
        LuckyUiState(isBackendConfigured = repository.isBackendConfigured)
    )
    val uiState: StateFlow<LuckyUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.languageFlow.collectLatest { lang ->
                _uiState.update { it.copy(language = lang) }
            }
        }
        viewModelScope.launch {
            repository.realtimeNotifications.collect { incoming ->
                _uiState.update { state ->
                    if (state.notifications.any { it.id == incoming.id }) state
                    else state.copy(notifications = listOf(incoming) + state.notifications)
                }
            }
        }
        refreshAll()
    }

    fun clearBannerMessages() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            repository.setLanguage(language)
            val user = _uiState.value.currentUser
            if (user != null) {
                repository.updateProfile(user.fullName, user.bio, null, language)
            }
        }
    }

    fun refreshAll() {
        if (!repository.isBackendConfigured) {
            _uiState.update { it.copy(isBackendConfigured = false) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingFeed = true, errorMessage = null) }
            val session = repository.getValidSession()
            val profile = repository.fetchCurrentProfile().getOrNull()
            if (session != null && profile != null) {
                repository.startRealtime(profile.id, session.accessToken, viewModelScope)
            } else {
                repository.stopRealtime()
            }

            val shorts = repository.fetchFeedVideos("short").getOrElse { emptyList() }
            val longs = repository.fetchFeedVideos("long").getOrElse { emptyList() }
            val rules = repository.fetchRewardRules().getOrElse { emptyList() }
            val liked = if (profile != null) repository.fetchLikedIds() else emptySet()
            val following = if (profile != null) repository.fetchFollowingIds() else emptySet()
            val notifs = if (profile != null) repository.fetchNotifications().getOrElse { emptyList() } else emptyList()
            val myVids = if (profile != null) repository.fetchMyVideos().getOrElse { emptyList() } else emptyList()
            val estimate = if (profile != null) repository.fetchCreatorRewardsEstimate().getOrNull() else null

            _uiState.update {
                it.copy(
                    isBackendConfigured = true,
                    isLoadingFeed = false,
                    currentUser = profile,
                    shortsFeed = shorts,
                    longVideosFeed = longs,
                    myVideos = myVids,
                    likedVideoIds = liked,
                    followingUserIds = following,
                    notifications = notifs,
                    rewardRules = rules,
                    rewardsEstimate = estimate
                )
            }
        }
    }

    fun signIn(email: String, password: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isAuthBusy = true, errorMessage = null, statusMessage = null) }
            repository.signIn(email, password)
                .onSuccess { profile ->
                    _uiState.update { it.copy(isAuthBusy = false, currentUser = profile) }
                    refreshAll()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isAuthBusy = false, errorMessage = err.message) }
                }
        }
    }

    fun signUp(email: String, password: String, username: String, fullName: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isAuthBusy = true, errorMessage = null, statusMessage = null) }
            repository.signUp(email, password, username, fullName, _uiState.value.language)
                .onSuccess { profile ->
                    _uiState.update {
                        it.copy(
                            isAuthBusy = false,
                            currentUser = profile,
                            statusMessage = "Account created!"
                        )
                    }
                    refreshAll()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isAuthBusy = false, errorMessage = err.message) }
                }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            repository.signOut()
            _uiState.update {
                it.copy(
                    currentUser = null,
                    likedVideoIds = emptySet(),
                    followingUserIds = emptySet(),
                    notifications = emptyList(),
                    myVideos = emptyList(),
                    rewardsEstimate = null,
                    adminSnapshot = null
                )
            }
        }
    }

    fun updateProfile(fullName: String, bio: String, avatarUri: Uri?) {
        viewModelScope.launch {
            _uiState.update { it.copy(isAuthBusy = true, errorMessage = null) }
            repository.updateProfile(fullName, bio, avatarUri, _uiState.value.language)
                .onSuccess { updated ->
                    _uiState.update {
                        it.copy(
                            isAuthBusy = false,
                            currentUser = updated,
                            statusMessage = "Profile saved"
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isAuthBusy = false, errorMessage = err.message) }
                }
        }
    }

    fun uploadVideo(
        videoUri: Uri,
        thumbnailUri: Uri?,
        title: String,
        description: String,
        videoType: String,
        durationSeconds: Int,
        tagsRaw: String,
        onUploaded: () -> Unit
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isUploading = true, errorMessage = null, statusMessage = null) }
            repository.uploadVideo(
                videoUri = videoUri,
                thumbnailUri = thumbnailUri,
                title = title,
                description = description,
                videoType = videoType,
                durationSeconds = durationSeconds,
                tagsRaw = tagsRaw,
                language = _uiState.value.language
            ).onSuccess {
                _uiState.update {
                    it.copy(
                        isUploading = false,
                        statusMessage = "Video submitted for moderation."
                    )
                }
                refreshAll()
                onUploaded()
            }.onFailure { err ->
                _uiState.update { it.copy(isUploading = false, errorMessage = err.message) }
            }
        }
    }

    fun toggleLike(video: VideoItem) {
        val currentlyLiked = _uiState.value.likedVideoIds.contains(video.id)
        viewModelScope.launch {
            repository.toggleLike(video.id, currentlyLiked)
                .onSuccess { nowLiked ->
                    val delta = if (nowLiked) 1L else -1L
                    _uiState.update { state ->
                        val newSet = if (nowLiked) state.likedVideoIds + video.id else state.likedVideoIds - video.id
                        state.copy(
                            likedVideoIds = newSet,
                            shortsFeed = state.shortsFeed.map {
                                if (it.id == video.id) it.copy(likesCount = (it.likesCount + delta).coerceAtLeast(0)) else it
                            },
                            longVideosFeed = state.longVideosFeed.map {
                                if (it.id == video.id) it.copy(likesCount = (it.likesCount + delta).coerceAtLeast(0)) else it
                            }
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.message) }
                }
        }
    }

    fun toggleFollow(creatorId: String) {
        val currentlyFollowing = _uiState.value.followingUserIds.contains(creatorId)
        viewModelScope.launch {
            repository.toggleFollow(creatorId, currentlyFollowing)
                .onSuccess { nowFollowing ->
                    _uiState.update { state ->
                        val newSet = if (nowFollowing) state.followingUserIds + creatorId else state.followingUserIds - creatorId
                        state.copy(followingUserIds = newSet)
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.message) }
                }
        }
    }

    fun openComments(video: VideoItem) {
        _uiState.update { it.copy(activeCommentsVideo = video, isLoadingComments = true, comments = emptyList()) }
        viewModelScope.launch {
            repository.fetchComments(video.id)
                .onSuccess { list ->
                    _uiState.update { it.copy(isLoadingComments = false, comments = list) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isLoadingComments = false, errorMessage = err.message) }
                }
        }
    }

    fun closeComments() {
        _uiState.update { it.copy(activeCommentsVideo = null, comments = emptyList()) }
    }

    fun postComment(videoId: String, content: String) {
        if (content.isBlank()) return
        viewModelScope.launch {
            repository.postComment(videoId, content)
                .onSuccess { item ->
                    _uiState.update { state ->
                        state.copy(
                            comments = listOf(item) + state.comments,
                            shortsFeed = state.shortsFeed.map {
                                if (it.id == videoId) it.copy(commentsCount = it.commentsCount + 1) else it
                            },
                            longVideosFeed = state.longVideosFeed.map {
                                if (it.id == videoId) it.copy(commentsCount = it.commentsCount + 1) else it
                            }
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.message) }
                }
        }
    }

    fun recordView(videoId: String, watchSeconds: Int = 5) {
        viewModelScope.launch {
            repository.recordView(videoId, watchSeconds)
        }
    }

    fun recordShare(videoId: String) {
        viewModelScope.launch {
            repository.recordShare(videoId)
            _uiState.update { state ->
                state.copy(
                    shortsFeed = state.shortsFeed.map {
                        if (it.id == videoId) it.copy(sharesCount = it.sharesCount + 1) else it
                    },
                    longVideosFeed = state.longVideosFeed.map {
                        if (it.id == videoId) it.copy(sharesCount = it.sharesCount + 1) else it
                    }
                )
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        if (query.trim().length < 2) {
            _uiState.update { it.copy(searchUsers = emptyList(), searchVideos = emptyList()) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSearching = true) }
            repository.search(query)
                .onSuccess { (users, videos) ->
                    _uiState.update { it.copy(isSearching = false, searchUsers = users, searchVideos = videos) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isSearching = false, errorMessage = err.message) }
                }
        }
    }

    fun markNotificationsRead() {
        viewModelScope.launch {
            repository.markAllNotificationsRead()
                .onSuccess {
                    _uiState.update { state ->
                        state.copy(notifications = state.notifications.map { it.copy(isRead = true) })
                    }
                }
        }
    }

    fun submitReport(videoId: String, reason: String, details: String) {
        viewModelScope.launch {
            repository.submitReport(videoId, reason, details)
                .onSuccess {
                    _uiState.update { it.copy(statusMessage = "Report submitted for admin review.") }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.message) }
                }
        }
    }

    // Admin actions
    fun loadAdminDashboard() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingAdmin = true) }
            repository.fetchAdminDashboard()
                .onSuccess { snap ->
                    _uiState.update { it.copy(isLoadingAdmin = false, adminSnapshot = snap) }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isLoadingAdmin = false, errorMessage = err.message) }
                }
        }
    }

    fun moderateVideo(videoId: String, status: String, reason: String? = null) {
        viewModelScope.launch {
            repository.moderateVideo(videoId, status, reason)
                .onSuccess {
                    loadAdminDashboard()
                    refreshAll()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.message) }
                }
        }
    }

    fun setUserSuspended(userId: String, suspended: Boolean) {
        viewModelScope.launch {
            repository.setUserSuspended(userId, suspended)
                .onSuccess { loadAdminDashboard() }
                .onFailure { err -> _uiState.update { it.copy(errorMessage = err.message) } }
        }
    }

    fun resolveReport(reportId: String, status: String) {
        viewModelScope.launch {
            repository.resolveReport(reportId, status)
                .onSuccess { loadAdminDashboard() }
                .onFailure { err -> _uiState.update { it.copy(errorMessage = err.message) } }
        }
    }

    fun updateRewardRule(ruleId: String, pointsPerUnit: Double, isActive: Boolean) {
        viewModelScope.launch {
            repository.updateRewardRule(ruleId, pointsPerUnit, isActive)
                .onSuccess {
                    loadAdminDashboard()
                    refreshAll()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(errorMessage = err.message) }
                }
        }
    }

    override fun onCleared() {
        super.onCleared()
        repository.stopRealtime()
    }
}
