package org.ekusa.ekusapp.navigation

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import org.ekusa.ekusapp.feature.posts.CreatePostScreen
import org.ekusa.ekusapp.feature.posts.SocialFeedScreen
import org.ekusa.ekusapp.feature.announcements.AnnouncementsScreen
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
import androidx.compose.foundation.rememberScrollState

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

    LaunchedEffect(userId) {
        notificationViewModel.registerPushInstallation()
        administrationViewModel.refresh(resetForAccount = true)
    }
    LaunchedEffect(userId, pendingNotificationId) {
        if (!pendingNotificationId.isNullOrBlank()) {
            navController.navigate("notifications") { launchSingleTop = true }
            clearPendingNotification()
        }
    }
    Scaffold(
        bottomBar = {
            if (currentRoute != "messages" || !chatOpen) NavigationBar {
                destinations.forEach { destination ->
                    NavigationBarItem(
                        selected = currentRoute == destination.route,
                        onClick = {
                            navController.navigate(destination.route) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(destination.icon, contentDescription = destination.label) },
                        label = { Text(destination.label) },
                    )
                }
            }
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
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
                        "No internet connection. Reconnect, then use Refresh or retry on the screen you were using.",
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
            NavHost(navController = navController, startDestination = "home", modifier = Modifier.weight(1f)) {
                destinations.forEach { destination ->
                    composable(destination.route) {
                        when (destination.route) {
                            "connect" -> ConnectScreen()
                            "create" -> CreatePostScreen()
                            "profile" -> AccountScreen(
                                userId = userId,
                                email = email,
                                onSignOut = onSignOut,
                            )
                            "home" -> Column(Modifier.fillMaxSize()) {
                                HomeMenu(
                                    canManageAnnouncements = announcementState.permissions.canPublish || announcementState.permissions.canPin || announcementState.permissions.canReadership,
                                    canAdminister = administrationState.capabilities.hasAdministrationAccess || administrationState.capabilities.isSuspended,
                                    onNotifications = { navController.navigate("notifications") },
                                    onAnnouncements = { navController.navigate("manage-announcements") },
                                    onAdministration = { navController.navigate("administration") },
                                )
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
                composable("notifications") {
                    NotificationsScreen(onBack = { navController.popBackStack() }, viewModel = notificationViewModel)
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
private fun rememberInternetAvailability(): Boolean {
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
    var showDirectory by rememberSaveable { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            androidx.compose.material3.FilterChip(selected = !showDirectory, onClick = { showDirectory = false }, label = { Text("Feed") })
            androidx.compose.material3.FilterChip(selected = showDirectory, onClick = { showDirectory = true }, label = { Text("Members") })
        }
        if (showDirectory) MemberDirectoryScreen() else SocialFeedScreen()
    }
}

@Composable
private fun AccountScreen(userId: String, email: String, onSignOut: () -> Unit) {
    var settings by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var confirmLogout by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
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
        if (settings) Text(email, style = MaterialTheme.typography.bodyMedium)
        ProfileEditorScreen(userId, settings = settings)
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
