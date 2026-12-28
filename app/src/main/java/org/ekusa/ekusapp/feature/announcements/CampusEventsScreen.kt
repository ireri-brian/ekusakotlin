package org.ekusa.ekusapp.feature.announcements

import android.content.Intent
import android.provider.CalendarContract
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.ekusa.ekusapp.core.design.EkusBrandColors
import org.ekusa.ekusapp.core.design.EkusDesign
import org.ekusa.ekusapp.core.design.CommunitySectionTitle
import org.ekusa.ekusapp.core.media.RemoteImage
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import java.time.Instant
import java.time.ZoneId
import java.time.YearMonth
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject

@Serializable
private data class Rsvp(@SerialName("announcement_id") val announcementId: String)

data class EventRsvpState(val attending: Set<String> = emptySet(), val busy: Boolean = false, val error: String? = null)

@HiltViewModel
class EventRsvpViewModel @Inject constructor(private val supabase: SupabaseClient) : ViewModel() {
    private val mutable = MutableStateFlow(EventRsvpState())
    val state = mutable.asStateFlow()
    init { viewModelScope.launch {
        try {
            val rows = supabase.from("event_rsvps").select(Columns.list("announcement_id")).decodeList<Rsvp>()
            mutable.value = mutable.value.copy(attending = rows.map { it.announcementId }.toSet())
        } catch (_: Exception) { mutable.value = mutable.value.copy(error = "Could not load RSVPs.") }
    } }
    fun toggle(id: String) { viewModelScope.launch {
        val me = supabase.auth.currentSessionOrNull()?.user?.id ?: return@launch
        mutable.value = mutable.value.copy(busy = true, error = null)
        try {
            val existing = id in mutable.value.attending
            if (existing) supabase.from("event_rsvps").delete { filter { eq("announcement_id", id); eq("member_id", me) } }
            else supabase.from("event_rsvps").insert(buildJsonObject { put("announcement_id", id); put("member_id", me) })
            mutable.value = mutable.value.copy(busy = false, attending = if (existing) mutable.value.attending - id else mutable.value.attending + id)
        } catch (_: Exception) { mutable.value = mutable.value.copy(busy = false, error = "Could not update RSVP.") }
    } }
}

@Composable
fun CampusEventsScreen(announcements: AnnouncementState, onBack: () -> Unit, viewModel: EventRsvpViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var calendar by remember { mutableStateOf(false) }
    var month by remember { mutableStateOf(YearMonth.now()) }
    var selectedDate by remember { mutableStateOf<LocalDate?>(null) }
    var now by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(Unit) {
        while (true) { kotlinx.coroutines.delay(60_000); now = Instant.now() }
    }
    val events = announcements.announcements.mapNotNull { a ->
        val time = a.eventStartsAt?.let { runCatching { Instant.parse(it) }.getOrNull() }
        if (a.publishedAt != null && time != null && time.isAfter(Instant.now())) a to time else null
    }.sortedBy { it.second }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        TextButton(onClick = onBack) { Text("Back") }
        CommunitySectionTitle("Campus events", "Upcoming activities from EKUSA")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !calendar, onClick = { calendar = false; selectedDate = null }, label = { Text("List") })
            FilterChip(selected = calendar, onClick = { calendar = true }, label = { Text("Calendar") })
        }
        if (calendar) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border = EkusDesign.hairline(alpha = 0.7f),
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { month = month.minusMonths(1); selectedDate = null }) { Text("‹", style = MaterialTheme.typography.titleLarge) }
                        Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy")), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        TextButton(onClick = { month = month.plusMonths(1); selectedDate = null }) { Text("›", style = MaterialTheme.typography.titleLarge) }
                    }
                    val offset = month.atDay(1).dayOfWeek.value - 1
                    (0 until offset + month.lengthOfMonth()).chunked(7).forEach { week ->
                        Row(Modifier.fillMaxWidth()) {
                            week.forEach { cell ->
                                val day = cell - offset + 1
                                if (day < 1) Spacer(Modifier.weight(1f))
                                else {
                                    val date = month.atDay(day)
                                    val hasEvent = events.any { it.second.atZone(ZoneId.systemDefault()).toLocalDate() == date }
                                    val isSelected = selectedDate == date
                                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                        Surface(
                                            onClick = { selectedDate = if (isSelected) null else date },
                                            shape = CircleShape,
                                            color = when {
                                                isSelected -> MaterialTheme.colorScheme.primary
                                                hasEvent -> MaterialTheme.colorScheme.primaryContainer
                                                else -> Color.Transparent
                                            },
                                            modifier = Modifier.size(38.dp),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    day.toString(),
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = when {
                                                        isSelected -> MaterialTheme.colorScheme.onPrimary
                                                        hasEvent -> MaterialTheme.colorScheme.onPrimaryContainer
                                                        else -> MaterialTheme.colorScheme.onSurface
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (events.isEmpty()) Text("No upcoming events yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        events.filter { !calendar || (YearMonth.from(it.second.atZone(ZoneId.systemDefault())) == month &&
            (selectedDate == null || it.second.atZone(ZoneId.systemDefault()).toLocalDate() == selectedDate)) }.forEach { (event, time) ->
            val local = time.atZone(ZoneId.systemDefault())
            Surface(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border = EkusDesign.hairline(alpha = 0.7f),
                shadowElevation = 2.dp,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .background(Brush.linearGradient(EkusBrandColors.loginGradient))
                            .padding(horizontal = 18.dp, vertical = 18.dp),
                    ) {
                        Text(
                            local.format(DateTimeFormatter.ofPattern("EEE, MMM d · HH:mm")),
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Column(Modifier.padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(event.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        event.eventLocation?.let { Text(it, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary) }
                        Text(event.body.take(240), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f))
                        announcements.imageLinks[event.id]?.let { RemoteImage(it, Modifier.fillMaxWidth().heightIn(max = 220.dp).clip(RoundedCornerShape(16.dp))) }
                        val remaining = java.time.Duration.between(now, time).toMinutes().coerceAtLeast(0)
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                when {
                                    remaining >= 1440 -> "Starts in ${remaining / 1440}d ${remaining % 1440 / 60}h"
                                    remaining >= 60 -> "Starts in ${remaining / 60}h ${remaining % 60}m"
                                    remaining > 0 -> "Starts in ${remaining}m"
                                    else -> "Starting now"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Button(
                                enabled = !state.busy,
                                onClick = { viewModel.toggle(event.id) },
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text(if (event.id in state.attending) "Going · Cancel" else "RSVP")
                            }
                            TextButton(onClick = {
                                val intent = Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI)
                                    .putExtra(CalendarContract.Events.TITLE, event.title)
                                    .putExtra(CalendarContract.Events.EVENT_LOCATION, event.eventLocation.orEmpty())
                                    .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, time.toEpochMilli())
                                    .putExtra(CalendarContract.Events.DESCRIPTION, event.body)
                                runCatching { context.startActivity(intent) }
                            }) { Text("Add to calendar") }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
    }
}
