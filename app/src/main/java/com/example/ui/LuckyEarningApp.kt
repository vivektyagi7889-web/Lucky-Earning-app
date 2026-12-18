package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.core.i18n.AppLanguage
import com.example.core.i18n.EnglishStrings
import com.example.core.i18n.HindiStrings
import com.example.core.i18n.LocalAppStrings
import com.example.ui.components.LuckyTopBar
import com.example.ui.components.StatusToastBanner
import com.example.ui.screens.AdminScreen
import com.example.ui.screens.DiscoverScreen
import com.example.ui.screens.FeedScreen
import com.example.ui.screens.NotificationsSheet
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.UploadScreen
import com.example.ui.screens.WalletAndCreatorScreen
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.LuckyViewModel

object LuckyRoutes {
    const val FEED = "feed"
    const val DISCOVER = "discover"
    const val UPLOAD = "upload"
    const val WALLET = "wallet"
    const val PROFILE = "profile"
    const val ADMIN = "admin"
}

private data class NavTabItem(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val tag: String
)

@Composable
fun LuckyEarningApp(
    viewModel: LuckyViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val strings = if (state.language == AppLanguage.HI) HindiStrings else EnglishStrings
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: LuckyRoutes.FEED
    var showNotifications by remember { mutableStateOf(false) }

    val navItems = listOf(
        NavTabItem(LuckyRoutes.FEED, strings.navFeed, Icons.Filled.PlayCircle, "nav_feed"),
        NavTabItem(LuckyRoutes.DISCOVER, strings.navDiscover, Icons.Filled.Explore, "nav_discover"),
        NavTabItem(LuckyRoutes.UPLOAD, strings.navUpload, Icons.Filled.AddCircle, "nav_upload"),
        NavTabItem(LuckyRoutes.WALLET, strings.navWallet, Icons.Filled.AccountBalanceWallet, "nav_wallet"),
        NavTabItem(LuckyRoutes.PROFILE, strings.navProfile, Icons.Filled.Person, "nav_profile")
    )

    fun navigateTab(route: String) {
        navController.navigate(route) {
            popUpTo(LuckyRoutes.FEED) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    CompositionLocalProvider(LocalAppStrings provides strings) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 680.dp

            Scaffold(
                containerColor = ObsidianBlack,
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    if (!useRail && currentRoute != LuckyRoutes.ADMIN) {
                        NavigationBar(containerColor = ObsidianSurface) {
                            navItems.forEach { item ->
                                val selected = currentRoute == item.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTab(item.route) },
                                    modifier = Modifier.testTag(item.tag),
                                    icon = { Icon(item.icon, contentDescription = item.label) },
                                    label = {
                                        Text(
                                            text = item.label,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = GoldPrimary,
                                        selectedTextColor = GoldPrimary,
                                        indicatorColor = GoldContainer,
                                        unselectedIconColor = TextSecondary,
                                        unselectedTextColor = TextSecondary
                                    )
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail && currentRoute != LuckyRoutes.ADMIN) {
                        NavigationRail(
                            containerColor = ObsidianSurface,
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            navItems.forEach { item ->
                                val selected = currentRoute == item.route
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTab(item.route) },
                                    modifier = Modifier.testTag(item.tag),
                                    icon = { Icon(item.icon, contentDescription = item.label) },
                                    label = { Text(item.label, maxLines = 1) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = GoldPrimary,
                                        selectedTextColor = GoldPrimary,
                                        indicatorColor = GoldContainer,
                                        unselectedIconColor = TextSecondary,
                                        unselectedTextColor = TextSecondary
                                    )
                                )
                            }
                        }
                    }

                    Column(modifier = Modifier.fillMaxSize()) {
                        if (currentRoute != LuckyRoutes.ADMIN) {
                            LuckyTopBar(
                                language = state.language,
                                unreadNotifications = state.unreadNotificationsCount,
                                onToggleLanguage = {
                                    val next = if (state.language == AppLanguage.EN) AppLanguage.HI else AppLanguage.EN
                                    viewModel.setLanguage(next)
                                },
                                onOpenNotifications = { showNotifications = true }
                            )
                        }

                        StatusToastBanner(
                            statusMessage = state.statusMessage,
                            errorMessage = state.errorMessage,
                            onDismiss = { viewModel.clearBannerMessages() }
                        )

                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            NavHost(
                                navController = navController,
                                startDestination = LuckyRoutes.FEED,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(
                                        if (currentRoute != LuckyRoutes.FEED) {
                                            Modifier.widthIn(max = 720.dp)
                                        } else {
                                            Modifier
                                        }
                                    )
                            ) {
                                composable(LuckyRoutes.FEED) {
                                    FeedScreen(
                                        state = state,
                                        viewModel = viewModel,
                                        onNavigateToUpload = { navigateTab(LuckyRoutes.UPLOAD) }
                                    )
                                }
                                composable(LuckyRoutes.DISCOVER) {
                                    DiscoverScreen(state = state, viewModel = viewModel)
                                }
                                composable(LuckyRoutes.UPLOAD) {
                                    UploadScreen(
                                        state = state,
                                        viewModel = viewModel,
                                        onRequireAuth = { navigateTab(LuckyRoutes.PROFILE) },
                                        onUploaded = { navigateTab(LuckyRoutes.PROFILE) }
                                    )
                                }
                                composable(LuckyRoutes.WALLET) {
                                    WalletAndCreatorScreen(
                                        state = state,
                                        onRequireAuth = { navigateTab(LuckyRoutes.PROFILE) }
                                    )
                                }
                                composable(LuckyRoutes.PROFILE) {
                                    ProfileScreen(
                                        state = state,
                                        viewModel = viewModel,
                                        onOpenAdminPanel = { navController.navigate(LuckyRoutes.ADMIN) }
                                    )
                                }
                                composable(LuckyRoutes.ADMIN) {
                                    AdminScreen(
                                        state = state,
                                        viewModel = viewModel,
                                        onBack = { navController.popBackStack() }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (showNotifications) {
                NotificationsSheet(
                    state = state,
                    onDismiss = { showNotifications = false },
                    onMarkAllRead = { viewModel.markNotificationsRead() }
                )
            }
        }
    }
}
