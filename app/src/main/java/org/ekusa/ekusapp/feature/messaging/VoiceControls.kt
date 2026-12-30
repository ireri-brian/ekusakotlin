package org.ekusa.ekusapp.feature.messaging

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Send
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun VoiceComposer(
    enabled: Boolean,
    hasText: Boolean = false,
    onSendText: () -> Unit = {},
    onActiveChanged: (Boolean) -> Unit,
    onSend: (File) -> Unit,
    accentColor: Color = Color(0xFF00A884),
) {
    val context = LocalContext.current
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var recordingFile by remember { mutableStateOf<File?>(null) }
    var ready by remember { mutableStateOf<File?>(null) }
    var seconds by remember { mutableIntStateOf(0) }
    val levels = remember { mutableStateListOf<Float>() }
    var error by remember { mutableStateOf<String?>(null) }

    fun start() {
        error = null
        val file = File.createTempFile("voice_record_", ".m4a", context.cacheDir)
        @Suppress("DEPRECATION")
        val next = MediaRecorder()
        try {
            next.setAudioSource(MediaRecorder.AudioSource.MIC)
            next.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            next.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            next.setAudioSamplingRate(44100)
            next.setAudioEncodingBitRate(64000)
            next.setOutputFile(file.absolutePath)
            next.prepare()
            next.start()
            recordingFile = file
            recorder = next
            seconds = 0
            levels.clear()
        } catch (_: Exception) {
            next.release()
            file.delete()
            error = "Could not start recording."
        }
    }
    fun stop() {
        val current = recorder ?: return
        val file = recordingFile
        val success = runCatching { current.stop() }.isSuccess
        current.release()
        recorder = null
        recordingFile = null
        if (success && file != null && file.length() > 0) ready = file
        else { file?.delete(); error = "Recording was too short. Try again." }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) start() else error = "Microphone permission is needed to record."
    }
    LaunchedEffect(recorder) {
        if (recorder != null) {
            var ticks = 0
            while (ticks < 600) {
                delay(100)
                val amplitude = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
                levels.add((amplitude / 32767f).coerceIn(0f, 1f))
                if (levels.size > 24) levels.removeAt(0)
                ticks++
                seconds = ticks / 10
            }
            stop()
        }
    }
    LaunchedEffect(recorder, ready) { onActiveChanged(recorder != null || ready != null) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, recorder) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP && recorder != null) stop()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    DisposableEffect(Unit) {
        onDispose {
            recorder?.let { runCatching { it.stop() }; it.release() }
            recordingFile?.delete()
            ready?.delete()
        }
    }
    Column(Modifier.widthIn(max = 220.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        when {
            recorder != null -> Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Recording · ${seconds}s", color = MaterialTheme.colorScheme.error)
                    val color = MaterialTheme.colorScheme.error
                    Canvas(Modifier.fillMaxWidth().height(22.dp)) {
                        repeat(24) { index ->
                            val x = size.width * (index + .5f) / 24
                            val h = size.height * (.15f + .85f * (levels.getOrNull(index) ?: 0f))
                            drawLine(color, Offset(x, (size.height-h)/2), Offset(x, (size.height+h)/2), 3.dp.toPx())
                        }
                    }
                }
                TextButton(onClick = { stop(); ready?.delete(); ready = null }) { Text("Cancel") }
                Button(onClick = ::stop) { Text("Stop") }
            }
            ready != null -> Row(verticalAlignment = Alignment.CenterVertically) {
                VoicePlayer(file = ready, modifier = Modifier.weight(1f))
                TextButton(enabled = enabled, onClick = { ready?.delete(); ready = null }) { Text("Discard") }
                Button(enabled = enabled, onClick = { ready?.let(onSend) }) { Text("Send") }
            }
            else -> IconButton(
                enabled = enabled,
                onClick = {
                    if (hasText) onSendText()
                    else if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) start()
                    else permission.launch(Manifest.permission.RECORD_AUDIO)
                },
                modifier = Modifier.size(48.dp),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = accentColor,
                    contentColor = Color.White,
                ),
            ) {
                if (hasText) Icon(Icons.Outlined.Send, "Send message", modifier = Modifier.size(21.dp))
                else Icon(Icons.Outlined.Mic, "Record voice message", modifier = Modifier.size(22.dp))
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
fun VoicePlayer(file: File? = null, modifier: Modifier = Modifier, load: (suspend () -> File)? = null) {
    val scope = rememberCoroutineScope()
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var temporary by remember { mutableStateOf<File?>(null) }
    var playing by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        onDispose { player?.release(); temporary?.delete() }
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        TextButton(enabled = !busy, onClick = {
            val existing = player
            if (existing != null) {
                runCatching { if (playing) existing.pause() else existing.start(); playing = !playing }
                    .onFailure { failed = true }
            } else scope.launch {
                busy = true
                failed = false
                try {
                    val source = file ?: load?.invoke()?.also { temporary = it } ?: error("No audio")
                    val next = MediaPlayer()
                    try {
                        next.setDataSource(source.absolutePath)
                        next.setOnCompletionListener { playing = false }
                        next.setOnErrorListener { _, _, _ ->
                            playing = false; busy = false; failed = true
                            player?.release(); player = null
                            true
                        }
                        next.setOnPreparedListener { it.start(); playing = true; busy = false }
                        player = next
                        next.prepareAsync()
                    } catch (error: Exception) { next.release(); player = null; throw error }
                } catch (_: Exception) { failed = true; busy = false }
            }
        }) { Text(if (busy) "Loading…" else if (playing) "Pause" else "Play") }
        Text(if (failed) "Audio unavailable" else "Voice message", style = MaterialTheme.typography.labelMedium)
    }
}
