package org.ekusa.ekusapp.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

@Composable
fun AuthScreen(state: AuthUiState, viewModel: AuthViewModel) {
    var registering by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf(state.email) }
    var password by remember { mutableStateOf("") }
    var fullName by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var course by remember { mutableStateOf("") }
    var year by remember { mutableStateOf("") }
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = MaterialTheme.colorScheme.onSurface,
        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
        focusedLabelColor = MaterialTheme.colorScheme.primary,
        unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        focusedBorderColor = MaterialTheme.colorScheme.primary,
        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
        focusedContainerColor = MaterialTheme.colorScheme.surface,
        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
        cursorColor = MaterialTheme.colorScheme.primary,
    )

    Column(
        modifier = Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 40.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("EKUSA", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
        Text(if (state.awaitingEmailVerification) "Verify your email" else if (registering) "Join EKUSA" else "Welcome back", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
        Text("Growing Into Greatness as a Team.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (state.awaitingEmailVerification) {
                    Text(state.info ?: "Check your inbox, verify your address, then sign in.")
                    TextButton(onClick = { registering = false }) { Text("Return to sign in") }
                } else {
                    if (registering) {
                        OutlinedTextField(fullName, { fullName = it }, label = { Text("Full name") }, singleLine = true, colors = fieldColors, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(username, { username = it }, label = { Text("Username") }, singleLine = true, colors = fieldColors, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(course, { course = it }, label = { Text("Course or department") }, singleLine = true, colors = fieldColors, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(year, { year = it.filter(Char::isDigit) }, label = { Text("Year of study") }, singleLine = true, colors = fieldColors, modifier = Modifier.fillMaxWidth())
                    }
                    OutlinedTextField(email, { email = it }, label = { Text("Email") }, singleLine = true, colors = fieldColors, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(password, { password = it }, label = { Text("Password") }, singleLine = true, colors = fieldColors, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
                    state.info?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium) }
                    Button(
                        enabled = !state.loading,
                        onClick = {
                            if (registering) viewModel.register(email, password, fullName, username, course, year)
                            else viewModel.signIn(email, password)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (state.loading) CircularProgressIndicator()
                        else Text(if (registering) "Create account" else "Sign in")
                    }
                    if (!registering) TextButton(enabled = !state.loading, onClick = { viewModel.resetPassword(email) }) { Text("Forgot password?") }
                    TextButton(enabled = !state.loading, onClick = { registering = !registering }) {
                        Text(if (registering) "Already a member? Sign in" else "New to EKUSApp? Create an account")
                    }
                    Text("Profile photo setup will be completed with secure media uploads. Your account and profile details are saved through Supabase.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
