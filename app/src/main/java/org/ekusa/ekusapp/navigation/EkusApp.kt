package org.ekusa.ekusapp.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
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
import org.ekusa.ekusapp.feature.messaging.MessagingScreen
import org.ekusa.ekusapp.feature.notifications.NotificationsScreen
import org.ekusa.ekusapp.feature.notifications.NotificationViewModel
import org.ekusa.ekusapp.feature.administration.AdministrationScreen
import org.ekusa.ekusapp.feature.administration.AdministrationViewModel
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import org.ekusa.ekusapp.MainActivity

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
    val authViewModel: AuthViewModel = hiltViewModel()
    val authState by authViewModel.state.collectAsStateWithLifecycle()
    val activity = LocalContext.current as? MainActivity
    when {
        authState.loading -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) { CircularProgressIndicator() }
        !authState.signedIn -> AuthScreen(authState, authViewModel)
        else -> MainNavigation(
            authState.userId.orEmpty(), authState.email, authViewModel::signOut,
            activity?.pendingNotificationId,
            activity?.let { currentActivity -> currentActivity::clearPendingNotification } ?: {},
        )
    }
}

@Composable
private fun MainNavigation(userId: String, email: String, onSignOut: () -> Unit, pendingNotificationId: String?, clearPendingNotification: () -> Unit) {
    val navController = rememberNavController()
    val notificationViewModel: NotificationViewModel = hiltViewModel()
    val administrationViewModel: AdministrationViewModel = hiltViewModel()
    val administrationState by administrationViewModel.state.collectAsStateWithLifecycle()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route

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
            NavigationBar {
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
                                showAdministration = administrationState.capabilities.hasAdministrationAccess || administrationState.capabilities.isSuspended,
                                onOpenAdministration = { navController.navigate("administration") },
                            )
                            "home" -> AnnouncementsScreen(onOpenNotifications = { navController.navigate("notifications") })
                            "messages" -> MessagingScreen()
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
            }
        }
    }
}

@Composable
private fun ConnectScreen() {
    var showDirectory by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxSize()) {
        androidx.compose.material3.TextButton(onClick = { showDirectory = !showDirectory }, modifier = Modifier.padding(start = 12.dp, top = 4.dp)) {
            Text(if (showDirectory) "Back to feed" else "Discover members")
        }
        if (showDirectory) MemberDirectoryScreen() else SocialFeedScreen()
    }
}

@Composable
private fun AccountScreen(userId: String, email: String, onSignOut: () -> Unit, showAdministration: Boolean, onOpenAdministration: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Your account", style = androidx.compose.material3.MaterialTheme.typography.headlineMedium)
        Text(email, style = androidx.compose.material3.MaterialTheme.typography.bodyLarge)
        ProfileEditorScreen(userId)
        if (showAdministration) androidx.compose.material3.OutlinedButton(onClick = onOpenAdministration) { Text("Administration") }
        androidx.compose.material3.OutlinedButton(onClick = onSignOut) { Text("Sign out") }
        Text("Profile photo upload is waiting on the secure R2 upload service.", style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
    }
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
