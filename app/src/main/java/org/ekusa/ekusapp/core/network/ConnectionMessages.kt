package org.ekusa.ekusapp.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.io.IOException

const val CONNECT_TO_INTERNET = "Connect to the internet and try again."

fun hasInternetConnection(context: Context): Boolean {
    val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val network = manager.activeNetwork ?: return false
    val capabilities = manager.getNetworkCapabilities(network) ?: return false
    return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}

fun Throwable.userMessage(fallback: String): String {
    val networkFailure = generateSequence(this) { it.cause }.take(8).any { it is IOException }
    if (networkFailure) return CONNECT_TO_INTERNET
    val detail = message ?: return fallback
    // SDK exceptions may include request headers and session credentials.
    if (detail.contains("Authorization", ignoreCase = true) || detail.contains("Bearer ", ignoreCase = true) ||
        detail.contains("Headers:", ignoreCase = true) || detail.contains("URL:", ignoreCase = true)) return fallback
    return detail.lineSequence().firstOrNull()?.takeIf { it.length <= 180 } ?: fallback
}
