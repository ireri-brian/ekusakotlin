package org.ekusa.ekusapp.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.Image
import androidx.compose.ui.unit.dp
import org.ekusa.ekusapp.R
import org.ekusa.ekusapp.core.design.EkusBrandColors

@Composable
fun AuthScreen(state: AuthUiState, viewModel: AuthViewModel, internetAvailable: Boolean) {
    var registering by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf(state.email) }
    var password by remember { mutableStateOf("") }
    var fullName by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var course by remember { mutableStateOf("") }
    var year by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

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
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Card(
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.linearGradient(EkusBrandColors.loginGradient))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Image(
                        painter = painterResource(R.drawable.ekusa_logo),
                        contentDescription = "EKUSA logo",
                        modifier = Modifier.size(76.dp).clip(RoundedCornerShape(18.dp)),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("EKUSA", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color.White)
                        Text("Embu Kimathi University", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.9f))
                        Text("Students Association", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.9f))
                    }
                }
                Text(
                    "Growing into greatness, together.",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                if (state.awaitingEmailVerification) "Check your inbox" else if (registering) "Create your account" else "Welcome back",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold,
            )
            Text(
                if (state.awaitingEmailVerification) "Confirm your email to finish joining EKUSA." else if (registering) "Join your campus community." else "Sign in to pick up where you left off.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(13.dp),
            ) {
                if (!internetAvailable) {
                    Text(
                        "Connect to the internet to continue.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (state.awaitingEmailVerification) {
                    Text(state.info ?: "Open the confirmation link in your email. EKUSApp will return here when your email is confirmed.", color = MaterialTheme.colorScheme.onSurface)
                    Button(onClick = { registering = false }, modifier = Modifier.fillMaxWidth()) { Text("Back to sign in") }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (!registering) {
                            Button(onClick = {}, modifier = Modifier.weight(1f)) { Text("Sign in") }
                            TextButton(onClick = { registering = true }, modifier = Modifier.weight(1f)) { Text("Create account") }
                        } else {
                            TextButton(onClick = { registering = false }, modifier = Modifier.weight(1f)) { Text("Sign in") }
                            Button(onClick = {}, modifier = Modifier.weight(1f)) { Text("Create account") }
                        }
                    }

                    if (registering) {
                        OutlinedTextField(fullName, { fullName = it }, label = { Text("Full name") }, singleLine = true, colors = fieldColors, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(username, { username = it }, label = { Text("Username") }, singleLine = true, colors = fieldColors, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(course, { course = it }, label = { Text("Course or department") }, singleLine = true, colors = fieldColors, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(year, { year = it.filter(Char::isDigit) }, label = { Text("Year of study") }, singleLine = true, colors = fieldColors, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth())
                    }
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("Email address") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        colors = fieldColors,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Password") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            TextButton(onClick = { showPassword = !showPassword }) { Text(if (showPassword) "Hide" else "Show") }
                        },
                        colors = fieldColors,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
                    state.info?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium) }
                    Button(
                        enabled = !state.loading,
                        onClick = {
                            if (registering) viewModel.register(email, password, fullName, username, course, year)
                            else viewModel.signIn(email, password)
                        },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        if (state.loading) CircularProgressIndicator(modifier = Modifier.size(22.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                        else Text(if (registering) "Create account" else "Sign in", fontWeight = FontWeight.SemiBold)
                    }
                    if (!registering) {
                        TextButton(enabled = !state.loading, onClick = { viewModel.resetPassword(email) }, modifier = Modifier.align(Alignment.End)) {
                            Text("Forgot password?")
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "By continuing, you agree to use EKUSA respectfully and keep your account details secure.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
