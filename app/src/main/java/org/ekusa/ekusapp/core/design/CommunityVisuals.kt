package org.ekusa.ekusapp.core.design

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.animation.core.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.ekusa.ekusapp.core.media.RemoteImage
import org.ekusa.ekusapp.core.media.imageStore

@Composable
fun ImmersiveGallery(keys: List<String>, initial: Int = 0, onClose: () -> Unit) {
    if (keys.isEmpty()) return
    val pager = rememberPagerState(initialPage = initial.coerceIn(keys.indices), pageCount = { keys.size })
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Color(0xFF090A10)).padding(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onClose) { Text("Close", color = Color.White) }
                Spacer(Modifier.weight(1f))
                Text("${pager.currentPage + 1} / ${keys.size}", color = Color.White)
            }
            HorizontalPager(state = pager, modifier = Modifier.fillMaxWidth().weight(1f),
                userScrollEnabled = true) { page ->
                var zoom by remember(keys[page]) { mutableFloatStateOf(1f) }
                var pan by remember(keys[page]) { mutableStateOf(Offset.Zero) }
                var down by remember { mutableFloatStateOf(0f) }
                Box(Modifier.fillMaxSize().pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.count { it.pressed }
                            if (pressed > 1 || zoom > 1f) {
                                zoom = (zoom * event.calculateZoom()).coerceIn(1f, 5f)
                                pan = if (zoom > 1f) pan + event.calculatePan() else Offset.Zero
                                event.changes.forEach { it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }.pointerInput(zoom) {
                    if (zoom == 1f) detectVerticalDragGestures(
                        onVerticalDrag = { change, amount -> change.consume(); down += amount },
                        onDragEnd = { if (down > 100.dp.toPx()) onClose(); down = 0f },
                        onDragCancel = { down = 0f })
                }) {
                    RemoteImage(keys[page], Modifier.fillMaxSize().graphicsLayer {
                        scaleX = zoom; scaleY = zoom; translationX = pan.x; translationY = pan.y
                    }, showStatus = true)
                }
            }
            Text("Pinch to zoom · swipe to browse", Modifier.align(Alignment.CenterHorizontally).padding(8.dp),
                color = Color.LightGray, style = MaterialTheme.typography.labelSmall)
        }
    }
}

/** Uses a small sample of an authorized image to tint the surrounding surface. */
@Composable
fun PhotoTint(key: String?, fallback: Color = MaterialTheme.colorScheme.primary) : Color {
    val context = LocalContext.current.applicationContext
    val color by produceState(fallback, key, context, fallback) {
        if (key != null) {
            val bitmap = runCatching { imageStore(context).bitmap(key) }.getOrNull()
            if (bitmap != null && bitmap.width > 0 && bitmap.height > 0) {
                var r = 0; var g = 0; var b = 0; var n = 0
                for (y in 0 until bitmap.height step (bitmap.height / 8).coerceAtLeast(1))
                    for (x in 0 until bitmap.width step (bitmap.width / 8).coerceAtLeast(1)) {
                        val pixel = bitmap.getPixel(x, y)
                        r += android.graphics.Color.red(pixel); g += android.graphics.Color.green(pixel)
                        b += android.graphics.Color.blue(pixel); n++
                    }
                if (n > 0) value = Color(r / n, g / n, b / n)
            }
        }
    }
    return color
}

@Composable
fun CommunityEmptyState(title: String, description: String) {
    val scale = if (ThemePreference.reducedMotion) 1f else {
        val transition = rememberInfiniteTransition(label = "Empty state")
        transition.animateFloat(.94f, 1.06f, infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "Float").value
    }
    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(88.dp).clip(CircleShape).background(Brush.linearGradient(
            listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.tertiaryContainer))),
            contentAlignment = Alignment.Center) {
            Icon(
                when {
                    title.contains("chat", ignoreCase = true) || title.contains("conversation", ignoreCase = true) -> Icons.Outlined.ChatBubbleOutline
                    title.contains("caught up", ignoreCase = true) -> Icons.Outlined.Notifications
                    else -> Icons.Outlined.PhotoLibrary
                },
                contentDescription = null,
                modifier = Modifier.size(42.dp).graphicsLayer { scaleX = scale; scaleY = scale },
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreationSheet(onClose: () -> Unit, onPost: () -> Unit, onStory: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, containerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Create", style = MaterialTheme.typography.headlineSmall)
            Text("Share with your campus", color = MaterialTheme.colorScheme.onSurfaceVariant)
            listOf(Triple("✦", "Community post", onPost), Triple("◉", "Instant story", onStory)).forEach { (symbol, title, action) ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant).clickable(onClick = action).padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(Modifier.size(44.dp).clip(CircleShape).background(Brush.linearGradient(EkusBrandColors.loginGradient)),
                        contentAlignment = Alignment.Center) { Text(symbol, color = Color.White) }
                    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Text("›", style = MaterialTheme.typography.headlineSmall)
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

object LauncherAppearance {
    private val names = mapOf("Classic" to "DefaultLauncher", "Dark" to "DarkLauncher", "Gradient" to "GradientLauncher")
    fun selected(context: android.content.Context): String =
        context.getSharedPreferences("launcher_icon", 0).getString("selected", "Classic") ?: "Classic"
    fun change(context: android.content.Context, selection: String): Boolean = runCatching {
        val target = names.getValue(selection)
        val manager = context.packageManager
        fun set(name: String, state: Int) = manager.setComponentEnabledSetting(
            android.content.ComponentName(context.packageName, context.packageName + "." + name),
            state, android.content.pm.PackageManager.DONT_KILL_APP)
        set(target, android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
        names.values.filterNot { it == target }.forEach {
            set(it, android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
        }
        context.getSharedPreferences("launcher_icon", 0).edit().putString("selected", selection).apply()
    }.isSuccess
    @Composable fun Settings() {
        val context = LocalContext.current
        var selected by remember { mutableStateOf(selected(context)) }
        var failed by remember { mutableStateOf(false) }
        Text("App icon", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            names.keys.forEach { name ->
                FilterChip(selected = selected == name, onClick = {
                    if (change(context, name)) { selected = name; failed = false } else failed = true
                }, label = { Text(name) })
            }
        }
        if (failed) Text("The launcher could not change the icon.", color = MaterialTheme.colorScheme.error)
    }
}
