package org.ekusa.ekusapp.core.network

import androidx.compose.runtime.*
import org.ekusa.ekusapp.navigation.rememberInternetAvailability

/** Refresh visible content once connectivity returns. */
@Composable
fun RefreshOnReconnect(onReconnect: () -> Unit) {
    val online = rememberInternetAvailability()
    val callback by rememberUpdatedState(onReconnect)
    var wasOnline by remember { mutableStateOf(online) }
    LaunchedEffect(online) {
        if (online && !wasOnline) callback()
        wasOnline = online
    }
}

