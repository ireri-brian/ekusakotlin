package org.ekusa.ekusapp.feature.auth

import org.ekusa.ekusapp.core.network.userMessage
import org.ekusa.ekusapp.core.network.CONNECT_TO_INTERNET
import org.ekusa.ekusapp.core.network.hasInternetConnection
import kotlinx.coroutines.CancellationException

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.ekusa.ekusapp.feature.notifications.EkusaFirebaseMessagingService
import javax.inject.Inject

data class AuthUiState(
    val loading: Boolean = true,
    val signedIn: Boolean = false,
    val userId: String? = null,
    val awaitingEmailVerification: Boolean = false,
    val email: String = "",
    val error: String? = null,
    val info: String? = null,
)

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val supabase: SupabaseClient,
    @ApplicationContext private val context: Context,
    private val offline: org.ekusa.ekusapp.core.data.OfflineCache,
    private val communityCache: org.ekusa.ekusapp.core.data.CommunityCache,
) : ViewModel() {
    private val mutableState = MutableStateFlow(AuthUiState())
    val state: StateFlow<AuthUiState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            supabase.auth.sessionStatus.collect { status ->
                if (status is SessionStatus.Authenticated) status.session.user?.id?.let(offline::rememberUser)
                mutableState.value = when (status) {
                    is SessionStatus.Authenticated -> AuthUiState(loading = false, signedIn = true, userId = status.session.user?.id, email = status.session.user?.email.orEmpty())
                    is SessionStatus.NotAuthenticated -> mutableState.value.copy(loading = false, signedIn = false)
                    is SessionStatus.Initializing -> mutableState.value.copy(loading = true)
                    is SessionStatus.RefreshFailure -> {
                        if (!hasInternetConnection(context) && offline.activeUser() != null) {
                            mutableState.value.copy(loading = false, signedIn = true, userId = offline.activeUser(), info = CONNECT_TO_INTERNET)
                        } else {
                            mutableState.value.copy(loading = false, signedIn = false, error = "Session expired. Please sign in again.")
                        }
                    }
                }
            }
        }
    }

    fun signIn(email: String, password: String) = runRequest {
        require(email.isValidEmail()) { "Enter a valid email address." }
        require(password.isNotBlank()) { "Enter your password." }
        supabase.auth.signInWith(Email) { this.email = email.trim(); this.password = password }
        mutableState.value = AuthUiState(loading = false, signedIn = true, userId = supabase.auth.currentSessionOrNull()?.user?.id, email = email.trim())
    }

    fun register(email: String, password: String, fullName: String, username: String, course: String, year: String) = runRequest {
        val cleanUsername = username.trim().lowercase()
        val studyYear = year.toIntOrNull()
        require(email.isValidEmail()) { "Enter a valid email address." }
        require(password.length >= 8) { "Use a password with at least 8 characters." }
        require(fullName.trim().length in 2..100) { "Enter your full name." }
        require(cleanUsername.matches(Regex("^[a-z0-9_]{3,30}$"))) { "Username must be 3–30 letters, numbers, or underscores." }
        require(course.trim().length in 2..120) { "Enter your course or department." }
        require(studyYear != null && studyYear in 1..12) { "Enter a valid year of study." }

        supabase.auth.signUpWith(Email, redirectUrl = "org.ekusa.ekusapp://auth/callback") {
            this.email = email.trim()
            this.password = password
            data = buildJsonObject {
                put("full_name", fullName.trim())
                put("username", cleanUsername)
                put("course_department", course.trim())
                put("study_year", studyYear)
            }
        }
        mutableState.value = AuthUiState(
            loading = false,
            awaitingEmailVerification = true,
            email = email.trim(),
            info = "Check your inbox to verify your email. Then return here and sign in.",
        )
    }

    fun resetPassword(email: String) = runRequest {
        require(email.isValidEmail()) { "Enter the email address for your account." }
        supabase.auth.resetPasswordForEmail(email.trim())
        mutableState.value = mutableState.value.copy(loading = false, info = "If an account exists for that address, a password reset email is on the way.", error = null)
    }

    fun signOut() = runRequest(requiresInternet = false) {
        val installationId = context.getSharedPreferences(EkusaFirebaseMessagingService.PREFERENCES, Context.MODE_PRIVATE)
            .getString(EkusaFirebaseMessagingService.INSTALLATION_ID, null)
        if (!installationId.isNullOrBlank()) {
            try {
                supabase.postgrest.rpc("unregister_push_installation", buildJsonObject {
                    put("target_installation_id", installationId)
                })
            } catch (_: Exception) {
                // Sign-out should still complete if the notification migration is not deployed yet.
            }
        }
        communityCache.clear()
        supabase.auth.signOut()
        mutableState.value = AuthUiState(loading = false)
    }

    private fun runRequest(requiresInternet: Boolean = true, block: suspend () -> Unit) {
        viewModelScope.launch {
            if (requiresInternet && !hasInternetConnection(context)) {
                mutableState.value = mutableState.value.copy(loading = false, error = CONNECT_TO_INTERNET, info = null)
                return@launch
            }
            mutableState.value = mutableState.value.copy(loading = true, error = null, info = null)
            try { block() }
            catch (error: CancellationException) { throw error }
            catch (error: Exception) {
                mutableState.value = mutableState.value.copy(loading = false, error = error.userMessage("Something went wrong. Try again."))
            }
        }
    }

    private fun String.isValidEmail() = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$").matches(trim())
}
