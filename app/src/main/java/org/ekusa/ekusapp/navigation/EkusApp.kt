package org.ekusa.ekusapp.navigation

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.ekusa.ekusapp.BuildConfig
import org.ekusa.ekusapp.MainActivity
import org.ekusa.ekusapp.R
import org.ekusa.ekusapp.core.data.InterestPreferences
import org.ekusa.ekusapp.core.design.CommunityHero
import org.ekusa.ekusapp.core.design.CommunityOnboarding
import org.ekusa.ekusapp.core.design.CreateSpark
import org.ekusa.ekusapp.core.design.CreationSheet
import org.ekusa.ekusapp.core.design.EkusBrandColors
import org.ekusa.ekusapp.core.design.EkusDesign
import org.ekusa.ekusapp.core.design.EkusLoadingIndicator
import org.ekusa.ekusapp.core.design.LauncherAppearance
import org.ekusa.ekusapp.core.design.ThemePreference
import org.ekusa.ekusapp.core.design.communityWallpaper
import org.ekusa.ekusapp.core.update.AppVersionSettings
import org.ekusa.ekusapp.feature.administration.AdministrationScreen
import org.ekusa.ekusapp.feature.administration.AdministrationViewModel
import org.ekusa.ekusapp.feature.announcements.AnnouncementViewModel
import org.ekusa.ekusapp.feature.announcements.AnnouncementsScreen
import org.ekusa.ekusapp.feature.announcements.CampusEventsScreen
import org.ekusa.ekusapp.feature.auth.AuthScreen
import org.ekusa.ekusapp.feature.auth.AuthViewModel
import org.ekusa.ekusapp.feature.membership.MemberDirectoryScreen
import org.ekusa.ekusapp.feature.messaging.MessagingScreen
import org.ekusa.ekusapp.feature.notifications.NotificationViewModel
import org.ekusa.ekusapp.feature.notifications.NotificationsScreen
import org.ekusa.ekusapp.feature.posts.CommunitySearchScreen
import org.ekusa.ekusapp.feature.posts.CreatePostScreen
import org.ekusa.ekusapp.feature.posts.HomeCommunityPreview
import org.ekusa.ekusapp.feature.posts.SavedCollectionsScreen
import org.ekusa.ekusapp.feature.posts.SocialFeedScreen
import org.ekusa.ekusapp.feature.profile.ProfileEditorScreen

private data class Destination(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector = icon,
)

private val destinations = listOf(
    Destination("home", "Home", Icons.Outlined.Home, Icons.Filled.Home),
    Destination("connect", "Connect", Icons.Outlined.Groups, Icons.Filled.Groups),
    Destination("create", "Create", Icons.Outlined.AddBox, Icons.Outlined.AddBox),
    Destination("messages", "Messages", Icons.Outlined.ChatBubbleOutline, Icons.Filled.ChatBubble),
    Destination("profile", "Profile", Icons.Outlined.PersonOutline, Icons.Filled.Person),
)

@Composable
fun EkusApp() {
    if (BuildConfig.SUPABASE_URL.isBlank() || BuildConfig.SUPABASE_ANON_KEY.isBlank()) {
        BackendConfigurationRequired()
        return
    }
    val authViewModel: AuthViewModel = hiltViewModel()
    val authState by authViewModel.state.collectAsStateWithLifecycle()
    val activity = LocalContext.current as? MainActivity
    val internetAvailable = rememberInternetAvailability()
    LaunchedEffect(activity?.pendingAuthMessage) {
        val currentActivity = activity
        if (currentActivity?.pendingAuthMessage != null) {
            delay(8_000)
            currentActivity.clearPendingAuthMessage()
        }
    }
    when {
        authState.loading -> EkusLoadingIndicator()
        !authState.signedIn -> AuthScreen(
            authState.copy(info = activity?.pendingAuthMessage ?: authState.info),
            authViewModel,
            internetAvailable = internetAvailable,
        )
        else -> MainNavigation(
            authState.userId.orEmpty(),
            authState.email,
            authViewModel::signOut,
            activity?.pendingNotificationId,
            activity?.let { currentActivity -> currentActivity::clearPendingNotification } ?: {},
            activity?.pendingAuthMessage,
        )
    }
}

@Composable
private fun BackendConfigurationRequired() {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Connect EKUSApp", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        Text(
            "Backend configuration is missing. Add supabaseUrl and supabaseAnonKey to your user-local Gradle properties, then rebuild the app.",
            modifier = Modifier.padding(top = 12.dp),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

@Composable
private fun MainNavigation(
    userId: String,
    email: String,
    onSignOut: () -> Unit,
    pendingNotificationId: String?,
    clearPendingNotification: () -> Unit,
    pendingAuthMessage: String?,
) {
    val navController = rememberNavController()
    val notificationViewModel: NotificationViewModel = hiltViewModel()
    val administrationViewModel: AdministrationViewModel = hiltViewModel()
    val administrationState by administrationViewModel.state.collectAsStateWithLifecycle()
    val announcementViewModel: AnnouncementViewModel = hiltViewModel()
    val announcementState by announcementViewModel.state.collectAsStateWithLifecycle()
    val internetAvailable = rememberInternetAvailability()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    var chatOpen by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var interests by remember(userId) { mutableStateOf(InterestPreferences.get(context, userId)) }
    var onboarding by remember(userId) { mutableStateOf(interests == null) }
    if (onboarding) CommunityOnboarding(interests.orEmpty()) { selected ->
        InterestPreferences.save(context, userId, selected)
        interests = selected
        onboarding = false
    }

    LaunchedEffect(userId) {
        notificationViewModel.registerPushInstallation()
        administrationViewModel.refresh(resetForAccount = true)
    }
    LaunchedEffect(internetAvailable) {
        if (internetAvailable) announcementViewModel.refresh()
    }
    LaunchedEffect(userId, pendingNotificationId) {
        if (!pendingNotificationId.isNullOrBlank()) {
            navController.navigate("notifications") { launchSingleTop = true }
            clearPendingNotification()
        }
    }
    val haptics = LocalHapticFeedback.current
    var createMenu by remember { mutableStateOf(false) }
    Scaffold(
        floatingActionButton = {
            if (currentRoute != "messages" && currentRoute != "create" && currentRoute != "compose-post" && currentRoute != "compose-instant" && currentRoute != "community-search" && currentRoute != "saved-collections" && !chatOpen) {
                Box {
                    Surface(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            createMenu = true
                        },
                        shape = CircleShape,
                        color = Color.Transparent,
                        shadowElevation = 10.dp,
                        modifier = Modifier
                            .size(58.dp)
                            .semantics { contentDescription = "Create" },
                    ) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(Brush.linearGradient(EkusBrandColors.loginGradient))
                                .border(BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            AnimatedContent(targetState = createMenu, label = "Create button") { open ->
                                if (open) Text("×", color = Color.White, style = MaterialTheme.typography.headlineMedium)
                                else CreateSpark(Modifier.size(34.dp), Color.White, active = true)
                            }
                        }
                    }
                    if (createMenu) CreationSheet(
                        onClose = { createMenu = false },
                        onPost = { createMenu = false; navController.navigate("compose-post") },
                        onStory = { createMenu = false; navController.navigate("compose-instant") },
                    )
                }
            }
        },
        bottomBar = {
            if (currentRoute != "messages" || !chatOpen) {
                val dockShape = RoundedCornerShape(28.dp)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .shadow(12.dp, dockShape, ambientColor = Color.Black.copy(alpha = 0.12f), spotColor = Color.Black.copy(alpha = 0.14f)),
                    shape = dockShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    border = EkusDesign.hairline(alpha = 0.75f),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        destinations.filter { it.route != "create" }.forEach { destination ->
                            val selected = currentRoute == destination.route
                            val scale by animateFloatAsState(
                                if (selected && !ThemePreference.reducedMotion) 1.08f else 1f,
                                label = "Navigation icon",
                            )
                            val tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)
                                        else Color.Transparent
                                    )
                                    .clickable {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (destination.route == "home") {
                                            if (currentRoute != "home" && !navController.popBackStack("home", inclusive = false)) {
                                                navController.navigate("home") { launchSingleTop = true }
                                            }
                                        } else {
                                            navController.navigate(destination.route) {
                                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        }
                                    }
                                    .padding(vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Icon(
                                    if (selected) destination.selectedIcon else destination.icon,
                                    contentDescription = destination.label,
                                    tint = tint,
                                    modifier = Modifier.size(22.dp).graphicsLayer { scaleX = scale; scaleY = scale },
                                )
                                Text(
                                    destination.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = tint,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().communityWallpaper().padding(padding)) {
            pendingAuthMessage?.let { message ->
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = EkusDesign.accentHairline(alpha = 0.2f),
                ) {
                    Text(
                        message,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
            if (!internetAvailable) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                ) {
                    Row(
                        Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Outlined.WifiOff, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size(18.dp))
                        Text(
                            "Offline mode · Saved content is available.",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            }
            if (administrationState.capabilities.isSuspended) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "Account temporarily suspended",
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            "Member actions are restricted until ${administrationState.capabilities.suspensionEndsAt.orEmpty().take(10)}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            }
            NavHost(
                navController = navController,
                startDestination = "home",
                modifier = Modifier.weight(1f),
                enterTransition = {
                    if (ThemePreference.reducedMotion) EnterTransition.None
                    else fadeIn() + slideInHorizontally { it / 16 }
                },
                exitTransition = {
                    if (ThemePreference.reducedMotion) ExitTransition.None
                    else fadeOut() + slideOutHorizontally { -it / 16 }
                },
                popEnterTransition = { if (ThemePreference.reducedMotion) EnterTransition.None else fadeIn() },
                popExitTransition = { if (ThemePreference.reducedMotion) ExitTransition.None else fadeOut() },
            ) {
                destinations.forEach { destination ->
                    composable(destination.route) {
                        when (destination.route) {
                            "connect" -> ConnectScreen()
                            "create" -> CreatePostScreen()
                            "profile" -> AccountScreen(
                                userId = userId,
                                email = email,
                                onSignOut = onSignOut,
                                onInterests = { onboarding = true },
                            )
                            "home" -> Column(Modifier.fillMaxSize()) {
                                HomeMenu(
                                    canManageAnnouncements = announcementState.permissions.canPublish || announcementState.permissions.canPin || announcementState.permissions.canReadership,
                                    canAdminister = administrationState.capabilities.hasAdministrationAccess || administrationState.capabilities.isSuspended,
                                    onSearch = { navController.navigate("community-search") },
                                    onSaved = { navController.navigate("saved-collections") },
                                    onNotifications = { navController.navigate("notifications") },
                                    onAnnouncements = { navController.navigate("manage-announcements") },
                                    onAdministration = { navController.navigate("administration") },
                                )
                                CommunityHero(
                                    onConnect = { navController.navigate("connect") },
                                    onEvents = { navController.navigate("events") },
                                    updates = announcementState.announcements.filter { it.publishedAt != null }
                                        .sortedByDescending { a -> interests.orEmpty().any { it.equals(a.category.replace("_", " "), ignoreCase = true) } }
                                        .map { it.title },
                                    interests = interests.orEmpty(),
                                )
                                HomeCommunityPreview(onConnect = { navController.navigate("connect") }, interests = interests.orEmpty())
                                AnnouncementsScreen(
                                    onOpenNotifications = { navController.navigate("notifications") },
                                    viewModel = announcementViewModel,
                                )
                            }
                            "messages" -> MessagingScreen(onChatOpenChanged = { chatOpen = it })
                            else -> FoundationScreen(destination)
                        }
                    }
                }
                composable("community-search") { CommunitySearchScreen(onBack = { navController.popBackStack() }) }
                composable("saved-collections") { SavedCollectionsScreen(onBack = { navController.popBackStack() }) }
                composable("compose-post") { CreatePostScreen(initialMode = "post") }
                composable("compose-instant") { CreatePostScreen(initialMode = "instant") }
                composable("notifications") {
                    NotificationsScreen(onBack = { navController.popBackStack() }, viewModel = notificationViewModel)
                }
                composable("events") {
                    CampusEventsScreen(announcements = announcementState, onBack = { navController.popBackStack() })
                }
                composable("administration") {
                    AdministrationScreen(onBack = { navController.popBackStack() }, viewModel = administrationViewModel)
                }
                composable("manage-announcements") {
                    AnnouncementsScreen(
                        onOpenNotifications = { navController.navigate("notifications") },
                        viewModel = announcementViewModel,
                        managementMode = true,
                        onBack = { navController.popBackStack() },
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeMenu(
    canManageAnnouncements: Boolean,
    canAdminister: Boolean,
    onSearch: () -> Unit,
    onSaved: () -> Unit,
    onNotifications: () -> Unit,
    onAnnouncements: () -> Unit,
    onAdministration: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Image(
                painter = painterResource(R.drawable.ekusa_logo),
                contentDescription = "EKUSA logo",
                modifier = Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)),
            )
            Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                Text(
                    "EKUSA",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    "Campus Community",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onSearch) {
                Icon(Icons.Outlined.Search, contentDescription = "Search community", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onNotifications) {
                Icon(Icons.Outlined.Notifications, contentDescription = "Notifications", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box {
                IconButton(onClick = { expanded = true }) {
                    Icon(Icons.Outlined.Menu, contentDescription = "Home menu", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    DropdownMenuItem(text = { Text("Search community") }, onClick = { expanded = false; onSearch() })
                    DropdownMenuItem(text = { Text("Saved collections") }, onClick = { expanded = false; onSaved() })
                    DropdownMenuItem(text = { Text("Notifications") }, onClick = { expanded = false; onNotifications() })
                    if (canManageAnnouncements) {
                        DropdownMenuItem(text = { Text("Publish and manage announcements") }, onClick = { expanded = false; onAnnouncements() })
                    }
                    if (canAdminister) {
                        DropdownMenuItem(text = { Text("Administration") }, onClick = { expanded = false; onAdministration() })
                    }
                }
            }
        }
    }
}

@Composable
internal fun rememberInternetAvailability(): Boolean {
    val context = LocalContext.current
    val connectivityManager = remember(context) {
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    }
    var available by remember(connectivityManager) { mutableStateOf(hasValidatedNetwork(connectivityManager)) }
    DisposableEffect(connectivityManager) {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                available = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            }

            override fun onLost(network: Network) {
                available = hasValidatedNetwork(connectivityManager)
            }
        }
        connectivityManager.registerDefaultNetworkCallback(callback)
        available = hasValidatedNetwork(connectivityManager)
        onDispose { connectivityManager.unregisterNetworkCallback(callback) }
    }
    return available
}

private fun hasValidatedNetwork(connectivityManager: ConnectivityManager): Boolean {
    val network = connectivityManager.activeNetwork ?: return false
    val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
    return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}

@Composable
private fun ConnectScreen() {
    val pager = rememberPagerState(pageCount = { 2 })
    val scope = rememberCoroutineScope()
    Column(modifier = Modifier.fillMaxSize()) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = EkusDesign.hairline(alpha = 0.55f),
        ) {
            Row(modifier = Modifier.fillMaxWidth().padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("Feed", "Members").forEachIndexed { index, label ->
                    val selected = pager.currentPage == index
                    Surface(
                        onClick = { scope.launch { pager.animateScrollToPage(index) } },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
                        shadowElevation = if (selected) 2.dp else 0.dp,
                    ) {
                        Box(Modifier.padding(vertical = 9.dp), contentAlignment = Alignment.Center) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
        HorizontalPager(state = pager, modifier = Modifier.weight(1f)) { page ->
            if (page == 0) SocialFeedScreen() else MemberDirectoryScreen()
        }
    }
}

@Composable
private fun AccountScreen(userId: String, email: String, onSignOut: () -> Unit, onInterests: () -> Unit) {
    var settings by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var confirmLogout by remember { mutableStateOf(false) }
    val profileScroll = rememberScrollState()
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(profileScroll).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (settings) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = { settings = false }) {
                        Icon(Icons.Outlined.ArrowBack, contentDescription = "Back")
                    }
                    Text("Settings", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                }
            } else {
                Text("Profile", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Box {
                    IconButton(onClick = { menu = true }) {
                        Icon(Icons.Outlined.Menu, contentDescription = "Profile menu")
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Settings") }, onClick = { menu = false; settings = true })
                        DropdownMenuItem(
                            text = { Text("Log out", color = MaterialTheme.colorScheme.error) },
                            onClick = { menu = false; confirmLogout = true },
                        )
                    }
                }
            }
        }
        if (settings) {
            val context = LocalContext.current
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = EkusDesign.hairline(alpha = 0.65f),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Signed in as", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(email, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border = EkusDesign.hairline(alpha = 0.7f),
            ) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Appearance", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Theme", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("System", "Light", "Dark", "OLED", "Pearl").forEach { mode ->
                                FilterChip(
                                    selected = ThemePreference.mode == mode,
                                    onClick = { ThemePreference.save(context, mode) },
                                    label = { Text(mode) },
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Accent color", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemePreference.accents.forEach { (accent, color) ->
                                FilterChip(
                                    selected = ThemePreference.accent == accent,
                                    onClick = { ThemePreference.appearance(context, newAccent = accent) },
                                    leadingIcon = { Box(Modifier.size(12.dp).clip(CircleShape).background(color)) },
                                    label = { Text(accent) },
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Wallpaper", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Plain", "Glow", "Dew").forEach { wallpaper ->
                                FilterChip(
                                    selected = ThemePreference.wallpaper == wallpaper,
                                    onClick = { ThemePreference.appearance(context, newWallpaper = wallpaper) },
                                    label = { Text(wallpaper) },
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    LauncherAppearance.Settings()
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Feed layout", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(false, true).forEach { compact ->
                                FilterChip(
                                    selected = ThemePreference.compactFeed == compact,
                                    onClick = { ThemePreference.feedLayout(context, compact) },
                                    label = { Text(if (compact) "Compact" else "Photos") },
                                )
                            }
                        }
                    }
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border = EkusDesign.hairline(alpha = 0.7f),
            ) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Accessibility", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Reduce motion", style = MaterialTheme.typography.titleSmall)
                            Text("Minimize animations across the app", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = ThemePreference.reducedMotion,
                            onCheckedChange = { ThemePreference.accessibility(context, motion = it) },
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("High contrast", style = MaterialTheme.typography.titleSmall)
                            Text("Sharper borders and text contrast", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = ThemePreference.highContrast,
                            onCheckedChange = { ThemePreference.accessibility(context, contrast = it) },
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    Column {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Text size", style = MaterialTheme.typography.titleSmall)
                            Text("${(ThemePreference.textScale * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        }
                        Slider(
                            value = ThemePreference.textScale,
                            onValueChange = { ThemePreference.accessibility(context, scale = it) },
                            valueRange = 1f..1.5f,
                        )
                    }
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border = EkusDesign.hairline(alpha = 0.7f),
            ) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppVersionSettings()
                    TextButton(onClick = onInterests) { Text("Personalize interests") }
                }
            }
        }
        ProfileEditorScreen(userId, settings = settings, collapsed = profileScroll.value > 120)
    }
    if (confirmLogout) AlertDialog(
        onDismissRequest = { confirmLogout = false },
        title = { Text("Log out of EKUSApp?") },
        text = { Text("You will need to sign in again on this device.") },
        confirmButton = {
            TextButton(onClick = { confirmLogout = false; onSignOut() }) {
                Text("Log out", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text("Cancel") } },
    )
}

@Composable
private fun FoundationScreen(destination: Destination) {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        Text("EKUSA", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
        Text(destination.label, style = MaterialTheme.typography.headlineMedium)
        Text("Growing Into Greatness as a Team.", style = MaterialTheme.typography.bodyLarge)
        Text("${destination.label} is ready for its feature implementation.", style = MaterialTheme.typography.bodyMedium)
    }
}
