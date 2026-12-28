package org.ekusa.ekusapp.navigation

import kotlinx.coroutines.launch

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.background
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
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
import org.ekusa.ekusapp.feature.auth.AuthScreen
import org.ekusa.ekusapp.feature.auth.AuthViewModel
import org.ekusa.ekusapp.feature.membership.MemberDirectoryScreen
import org.ekusa.ekusapp.feature.profile.ProfileEditorScreen
import org.ekusa.ekusapp.feature.posts.CommunitySearchScreen
import org.ekusa.ekusapp.feature.posts.SavedCollectionsScreen
import org.ekusa.ekusapp.feature.posts.CreatePostScreen
import org.ekusa.ekusapp.feature.posts.SocialFeedScreen
import org.ekusa.ekusapp.feature.posts.HomeCommunityPreview
import org.ekusa.ekusapp.feature.announcements.AnnouncementsScreen
import org.ekusa.ekusapp.feature.announcements.CampusEventsScreen
import org.ekusa.ekusapp.core.design.CommunityHero
import org.ekusa.ekusapp.core.design.ThemePreference
import org.ekusa.ekusapp.core.design.CommunityOnboarding
import org.ekusa.ekusapp.core.design.communityWallpaper
import org.ekusa.ekusapp.core.data.InterestPreferences
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import org.ekusa.ekusapp.feature.announcements.AnnouncementViewModel
import org.ekusa.ekusapp.feature.messaging.MessagingScreen
import org.ekusa.ekusapp.feature.notifications.NotificationsScreen
import org.ekusa.ekusapp.feature.notifications.NotificationViewModel
import org.ekusa.ekusapp.feature.administration.AdministrationScreen
import org.ekusa.ekusapp.feature.administration.AdministrationViewModel
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import org.ekusa.ekusapp.MainActivity
import org.ekusa.ekusapp.BuildConfig
import org.ekusa.ekusapp.core.design.EkusLoadingIndicator
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.pager.rememberPagerState

private data class Destination(val route: String, val label: String, val icon: ImageVector)

private val destinations = listOf(
    Destination("home", "Home", Icons.Outlined.Home),
    Destination("connect", "Connect", Icons.Outlined.Groups),
    Destination("create", "Create", Icons.Outlined.AddBox),
    Destination("messages", "Messages", Icons.Outlined.ChatBubbleOutline),
    Destination("profile", "Profile", Icons.Outlined.PersonOutline),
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
            kotlinx.coroutines.delay(8_000)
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
            authState.userId.orEmpty(), authState.email, authViewModel::signOut,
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
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    var createMenu by remember { mutableStateOf(false) }
    Scaffold(
        floatingActionButton = {
            if (currentRoute != "messages" && currentRoute != "create" && currentRoute != "compose-post" && currentRoute != "compose-instant" && currentRoute != "community-search" && currentRoute != "saved-collections" && !chatOpen) {
                Box {
                    FloatingActionButton(onClick = {
                        haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                        createMenu = true
                    }, containerColor = androidx.compose.ui.graphics.Color.Transparent) {
                        Box(Modifier.size(56.dp).clip(CircleShape)
                            .background(androidx.compose.ui.graphics.Brush.linearGradient(
                                org.ekusa.ekusapp.core.design.EkusBrandColors.loginGradient))
                            .semantics { contentDescription = "Create" }, contentAlignment = Alignment.Center) {
                            androidx.compose.animation.AnimatedContent(targetState = createMenu, label = "Create button") { open ->
                                if (open) Text("×", color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.headlineMedium)
                                else org.ekusa.ekusapp.core.design.CreateSpark(Modifier.size(34.dp), androidx.compose.ui.graphics.Color.White, active = true)
                            }
                        }
                    }
                    if (createMenu) org.ekusa.ekusapp.core.design.CreationSheet(
                        onClose = { createMenu = false },
                        onPost = { createMenu = false; navController.navigate("compose-post") },
                        onStory = { createMenu = false; navController.navigate("compose-instant") },
                    )
                }
            }
        },
        bottomBar = {
            if (currentRoute != "messages" || !chatOpen) NavigationBar(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(30.dp)).background(MaterialTheme.colorScheme.surface.copy(alpha = .94f)),
                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = .90f),
            ) {
                destinations.filter { it.route != "create" }.forEach { destination ->
                    NavigationBarItem(
                        selected = currentRoute == destination.route,
                        onClick = {
                            haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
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
                        },
                        icon = {
                            val scale by animateFloatAsState(if (currentRoute == destination.route && !ThemePreference.reducedMotion) 1.12f else 1f, label = "Navigation icon")
                            Box(Modifier.size(42.dp).clip(CircleShape)
                                .background(androidx.compose.ui.graphics.Brush.radialGradient(listOf(
                                    MaterialTheme.colorScheme.primary.copy(alpha = if (currentRoute == destination.route) .32f else 0f),
                                    MaterialTheme.colorScheme.primary.copy(alpha = if (currentRoute == destination.route) .06f else 0f)
                                ))), contentAlignment = Alignment.Center) {
                            if (destination.route == "create") {
                                org.ekusa.ekusapp.core.design.CreateSpark(
                                    Modifier.size(26.dp).graphicsLayer { scaleX = scale; scaleY = scale },
                                    androidx.compose.material3.LocalContentColor.current, currentRoute == destination.route)
                            } else Icon(destination.icon, contentDescription = destination.label,
                                modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale })
                            }
                        },
                        label = { Text(destination.label) },
                    )
                }
            }
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().communityWallpaper().padding(padding)) {
            pendingAuthMessage?.let { message ->
                Card(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                ) {
                    Text(message, modifier = Modifier.padding(12.dp), color = MaterialTheme.colorScheme.primary)
                }
            }
            if (!internetAvailable) {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                ) {
                    Text(
                        "Offline mode. Saved content is available. Updates resume when you reconnect.",
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            if (administrationState.capabilities.isSuspended) {
                Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Account temporarily suspended", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                        Text("Member actions are restricted until ${administrationState.capabilities.suspensionEndsAt.orEmpty().take(10)}.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            NavHost(navController = navController, startDestination = "home", modifier = Modifier.weight(1f),
                enterTransition = { if (ThemePreference.reducedMotion) androidx.compose.animation.EnterTransition.None else
                    fadeIn() + androidx.compose.animation.slideInHorizontally { it / 14 } },
                exitTransition = { if (ThemePreference.reducedMotion) androidx.compose.animation.ExitTransition.None else
                    fadeOut() + androidx.compose.animation.slideOutHorizontally { -it / 14 } },
                popEnterTransition = { if (ThemePreference.reducedMotion) androidx.compose.animation.EnterTransition.None else fadeIn() },
                popExitTransition = { if (ThemePreference.reducedMotion) androidx.compose.animation.ExitTransition.None else fadeOut() }) {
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
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("EKUSA", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        androidx.compose.foundation.layout.Box {
            IconButton(onClick = { expanded = true }) { Icon(Icons.Outlined.Menu, contentDescription = "Home menu") }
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
    val pager = androidx.compose.foundation.pager.rememberPagerState(pageCount = { 2 })
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    Column(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Feed", "Members").forEachIndexed { index, label ->
                androidx.compose.material3.FilterChip(selected = pager.currentPage == index,
                    onClick = { scope.launch { pager.animateScrollToPage(index) } }, label = { Text(label) })
            }
        }
        androidx.compose.foundation.pager.HorizontalPager(state = pager, modifier = Modifier.weight(1f)) { page ->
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
    Column(modifier = Modifier.fillMaxSize().verticalScroll(profileScroll).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            if (settings) {
                androidx.compose.material3.TextButton(onClick = { settings = false }) { Text("Back") }
                Text("Settings", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            } else {
                Text("Profile", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                androidx.compose.foundation.layout.Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.Menu, contentDescription = "Profile menu") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Settings") }, onClick = { menu = false; settings = true })
                        DropdownMenuItem(text = { Text("Log out") }, onClick = { menu = false; confirmLogout = true })
                    }
                }
            }
        }
        if (settings) {
            Text(email, style = MaterialTheme.typography.bodyMedium)
            androidx.compose.material3.Card(shape = RoundedCornerShape(24.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Appearance", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    val context = LocalContext.current
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("System", "Light", "Dark", "OLED", "Pearl").forEach { mode ->
                            androidx.compose.material3.FilterChip(selected = ThemePreference.mode == mode,
                                onClick = { ThemePreference.save(context, mode) }, label = { Text(mode) })
                        }
                    }
                    Text("Accent")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ThemePreference.accents.keys.forEach { accent ->
                            androidx.compose.material3.FilterChip(selected = ThemePreference.accent == accent,
                                onClick = { ThemePreference.appearance(context, newAccent = accent) }, label = { Text(accent) })
                        }
                    }
                    Text("Wallpaper")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Plain", "Glow", "Dew").forEach { wallpaper ->
                            androidx.compose.material3.FilterChip(selected = ThemePreference.wallpaper == wallpaper,
                                onClick = { ThemePreference.appearance(context, newWallpaper = wallpaper) }, label = { Text(wallpaper) })
                        }
                    }
                    org.ekusa.ekusapp.core.design.LauncherAppearance.Settings()
                    Text("Feed layout")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(false, true).forEach { compact ->
                            androidx.compose.material3.FilterChip(selected = ThemePreference.compactFeed == compact,
                                onClick = { ThemePreference.feedLayout(context, compact) }, label = { Text(if (compact) "Compact" else "Photos") })
                        }
                    }
                    Text("Accessibility", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Reduce motion")
                        androidx.compose.material3.Switch(checked = ThemePreference.reducedMotion,
                            onCheckedChange = { ThemePreference.accessibility(context, motion = it) })
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("High contrast")
                        androidx.compose.material3.Switch(checked = ThemePreference.highContrast,
                            onCheckedChange = { ThemePreference.accessibility(context, contrast = it) })
                    }
                    Text("Text size")
                    androidx.compose.material3.Slider(value = ThemePreference.textScale,
                        onValueChange = { ThemePreference.accessibility(context, scale = it) }, valueRange = 1f..1.5f)
                    org.ekusa.ekusapp.core.update.AppVersionSettings()
                    androidx.compose.material3.TextButton(onClick = onInterests) { Text("Personalize interests") }
                }
            }
        }
        ProfileEditorScreen(userId, settings = settings, collapsed = profileScroll.value > 120)
    }
    if (confirmLogout) androidx.compose.material3.AlertDialog(
        onDismissRequest = { confirmLogout = false },
        title = { Text("Log out of EKUSApp?") },
        text = { Text("You will need to sign in again on this device.") },
        confirmButton = { androidx.compose.material3.TextButton(onClick = { confirmLogout = false; onSignOut() }) { Text("Log out") } },
        dismissButton = { androidx.compose.material3.TextButton(onClick = { confirmLogout = false }) { Text("Cancel") } },
    )
}

@Composable
private fun FoundationScreen(destination: Destination) {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        Text("EKUSA", fontWeight = FontWeight.SemiBold, color = androidx.compose.material3.MaterialTheme.colorScheme.primary)
        Text(destination.label, style = androidx.compose.material3.MaterialTheme.typography.headlineMedium)
        Text("Growing Into Greatness as a Team.", style = androidx.compose.material3.MaterialTheme.typography.bodyLarge)
        Text("${destination.label} is ready for its feature implementation.", style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
    }
}
