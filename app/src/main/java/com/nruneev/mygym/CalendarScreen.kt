package com.nruneev.mygym

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nruneev.mygym.data.CalendarEventEntity
import com.nruneev.mygym.data.WorkoutEntity
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

@Composable
fun CalendarScreen(
    events: List<CalendarEventEntity>,
    workouts: List<WorkoutEntity>,
    onSave: (CalendarEventEntity) -> Unit,
    onDelete: (String) -> Unit
) {
    var month by remember { mutableStateOf(YearMonth.now()) }
    var selectedDate by remember { mutableStateOf(LocalDate.now()) }
    var editing by remember { mutableStateOf<CalendarEventEntity?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    val zone = ZoneId.systemDefault()
    val days = remember(month) {
        val first = month.atDay(1)
        val offset = first.dayOfWeek.value - 1
        val count = ((offset + month.lengthOfMonth() + 6) / 7) * 7
        (0 until count).map { first.minusDays(offset.toLong()).plusDays(it.toLong()) }
    }
    val selectedEvents = events.filter { it.linkedWorkoutId == null && Instant.ofEpochMilli(it.startTime).atZone(zone).toLocalDate() == selectedDate }.sortedBy { it.startTime }
    val selectedWorkouts = workouts.filter { Instant.ofEpochMilli(it.startTime).atZone(zone).toLocalDate() == selectedDate }.sortedBy { it.startTime }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { month = month.minusMonths(1) }) { Icon(Icons.Default.ArrowBack, "Предыдущий месяц") }
            Text(month.format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale("ru"))).replaceFirstChar { it.titlecase(Locale("ru")) }, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            TextButton(onClick = { month = YearMonth.now(); selectedDate = LocalDate.now() }) { Text("Сегодня") }
            IconButton(onClick = { month = month.plusMonths(1) }) { Icon(Icons.Default.ArrowForward, "Следующий месяц") }
        }
        Row(Modifier.fillMaxWidth()) {
            listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс").forEach { Text(it, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        days.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { day ->
                    val hasEvent = events.any { Instant.ofEpochMilli(it.startTime).atZone(zone).toLocalDate() == day }
                    val hasWorkout = workouts.any { Instant.ofEpochMilli(it.startTime).atZone(zone).toLocalDate() == day }
                    Column(
                        Modifier.weight(1f).padding(2.dp).background(if (day == selectedDate) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface, RoundedCornerShape(10.dp)).clickable { selectedDate = day }.padding(vertical = 7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(day.dayOfMonth.toString(), color = if (day.month == month.month) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f), fontWeight = if (day == LocalDate.now()) FontWeight.Bold else FontWeight.Normal)
                        Row(Modifier.height(7.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            if (hasEvent) Box(Modifier.size(5.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(50)))
                            if (hasWorkout) Box(Modifier.size(5.dp).background(MaterialTheme.colorScheme.tertiary, RoundedCornerShape(50)))
                        }
                    }
                }
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 10.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(selectedDate.format(DateTimeFormatter.ofPattern("d MMMM", Locale("ru"))).replaceFirstChar { it.titlecase(Locale("ru")) }, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            FilledTonalButton(onClick = { editing = null; showEditor = true }) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(4.dp)); Text("Добавить") }
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (selectedEvents.isEmpty() && selectedWorkouts.isEmpty()) item { Text("На этот день пока ничего нет", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 18.dp)) }
            if (selectedEvents.isNotEmpty()) item { Text("План и отдых", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(selectedEvents.size) { index ->
                val event = selectedEvents[index]
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(if (event.type == "REST") "Отдых" else event.title.ifBlank { event.sport }, fontWeight = FontWeight.SemiBold)
                            val time = DateTimeFormatter.ofPattern("HH:mm").withZone(zone).format(Instant.ofEpochMilli(event.startTime))
                            Text(time + if (event.type == "REST") " · День восстановления" else " · " + event.sport + " · " + event.durationMinutes + " мин", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (event.notes.isNotBlank()) Text(event.notes, style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = { editing = event; showEditor = true }) { Icon(Icons.Default.Edit, "Изменить") }
                        IconButton(onClick = { onDelete(event.id) }) { Icon(Icons.Default.Delete, "Удалить") }
                    }
                }
            }
            if (selectedWorkouts.isNotEmpty()) item { Text("Фактические тренировки", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(selectedWorkouts.size) { index ->
                val workout = selectedWorkouts[index]
                Card {
                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        Text(workout.sport, fontWeight = FontWeight.SemiBold)
                        val time = DateTimeFormatter.ofPattern("HH:mm").withZone(zone).format(Instant.ofEpochMilli(workout.startTime))
                        Text(time + " · " + (workout.activeSeconds / 60) + " мин", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
    if (showEditor) CalendarEventDialog(editing, selectedDate, { showEditor = false }, {
        onSave(it)
        selectedDate = Instant.ofEpochMilli(it.startTime).atZone(zone).toLocalDate()
        month = YearMonth.from(selectedDate)
        showEditor = false
    })
}

@Composable
private fun CalendarEventDialog(
    initial: CalendarEventEntity?,
    selectedDate: LocalDate,
    onDismiss: () -> Unit,
    onSave: (CalendarEventEntity) -> Unit
) {
    val zone = ZoneId.systemDefault()
    var type by remember(initial) { mutableStateOf(initial?.type ?: "TRAINING") }
    var sport by remember(initial) { mutableStateOf(initial?.sport ?: "Велосипед") }
    var title by remember(initial) { mutableStateOf(initial?.title ?: "") }
    var date by remember(initial, selectedDate) { mutableStateOf(initial?.let { Instant.ofEpochMilli(it.startTime).atZone(zone).toLocalDate().toString() } ?: selectedDate.toString()) }
    var time by remember(initial) { mutableStateOf(initial?.let { DateTimeFormatter.ofPattern("HH:mm").withZone(zone).format(Instant.ofEpochMilli(it.startTime)) } ?: "18:00") }
    var duration by remember(initial) { mutableStateOf(initial?.durationMinutes?.toString() ?: "60") }
    var notes by remember(initial) { mutableStateOf(initial?.notes ?: "") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Новое событие" else "Изменить событие") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(type == "TRAINING", { type = "TRAINING" }, label = { Text("Тренировка") })
                    FilterChip(type == "REST", { type = "REST" }, label = { Text("Отдых") })
                }
                if (type == "TRAINING") {
                    OutlinedTextField(sport, { sport = it }, label = { Text("Вид спорта") }, singleLine = true)
                    OutlinedTextField(title, { title = it }, label = { Text("Название") }, singleLine = true)
                    OutlinedTextField(duration, { duration = it.filter(Char::isDigit) }, label = { Text("Длительность, мин") }, singleLine = true)
                }
                OutlinedTextField(date, { date = it }, label = { Text("Дата (ГГГГ-ММ-ДД)") }, singleLine = true)
                OutlinedTextField(time, { time = it }, label = { Text("Время (ЧЧ:ММ)") }, singleLine = true)
                OutlinedTextField(notes, { notes = it }, label = { Text("Заметки") }, minLines = 2)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                runCatching {
                    val timestamp = LocalDateTime.of(LocalDate.parse(date), java.time.LocalTime.parse(time)).atZone(zone).toInstant().toEpochMilli()
                    val minutes = duration.toIntOrNull() ?: 60
                    require(type == "REST" || (sport.isNotBlank() && minutes > 0)) { "Укажи вид спорта и длительность" }
                    onSave(CalendarEventEntity(
                        id = initial?.id ?: UUID.randomUUID().toString(),
                        startTime = timestamp,
                        type = type,
                        sport = sport.ifBlank { "Другое" },
                        title = title,
                        durationMinutes = minutes.coerceAtLeast(1),
                        notes = notes,
                        status = initial?.status ?: "PLANNED",
                        linkedWorkoutId = initial?.linkedWorkoutId
                    ))
                }.onFailure { error = it.message ?: "Проверь дату, время и длительность" }
            }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}
