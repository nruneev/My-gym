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
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.DirectionsBike
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Pool
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Sports
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nruneev.mygym.data.CalendarEventEntity
import com.nruneev.mygym.data.DailyCyclingLoad
import com.nruneev.mygym.data.ProfileMetricEntity
import com.nruneev.mygym.data.WorkoutEntity
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID


private data class RecoveryForecast(
    val score: Int?,
    val label: String,
    val description: String
)

private fun calculateRecoveryForecast(
    targetDate: LocalDate,
    isTomorrow: Boolean,
    metrics: List<ProfileMetricEntity>,
    trainingLoad: List<DailyCyclingLoad>,
    zone: ZoneId
): RecoveryForecast {
    val endDate = if (isTomorrow) targetDate.minusDays(1) else targetDate
    val sleepDate = endDate

    fun metricDate(metric: ProfileMetricEntity): LocalDate =
        Instant.ofEpochMilli(metric.effectiveAt).atZone(zone).toLocalDate()

    fun latest(key: String, date: LocalDate): ProfileMetricEntity? =
        metrics.asSequence()
            .filter { it.metricKey == key && it.source == "COROS" && metricDate(it) == date }
            .maxByOrNull { it.effectiveAt }

    fun median(values: List<Double>): Double? {
        if (values.isEmpty()) return null
        val sorted = values.sorted()
        val middle = sorted.size / 2
        return if (sorted.size % 2 == 0) {
            (sorted[middle - 1] + sorted[middle]) / 2.0
        } else {
            sorted[middle]
        }
    }

    // Use only the 28 days before the assessed day; today's value must not
    // influence its own baseline. Require at least seven distinct days.
    fun baseline(key: String): Double? {
        val dailyValues = metrics.asSequence()
            .filter {
                it.metricKey == key &&
                    it.source == "COROS" &&
                    it.value > 0.0 &&
                    metricDate(it) in endDate.minusDays(28)..endDate.minusDays(1)
            }
            .groupBy { metricDate(it) }
            .values
            .mapNotNull { entries -> entries.maxByOrNull { it.effectiveAt }?.value }
        return if (dailyValues.size >= 7) median(dailyValues) else null
    }

    val sleepScore = latest("Оценка сна", sleepDate)?.value?.coerceIn(0.0, 100.0)
    val sleepMinutes = latest("Продолжительность сна", sleepDate)?.value
    val hrv = latest("HRV", sleepDate)?.value?.takeIf { it > 0.0 }
    val restingHr = latest("Пульс в покое", endDate)?.value?.takeIf { it > 0.0 }
    val stress = latest("Стресс", endDate)?.value

    val components = mutableListOf<Pair<Double, Double>>()
    sleepScore?.let { components += it to 0.25 }
    sleepMinutes?.takeIf { it > 0.0 }?.let {
        val durationScore = ((it - 240.0) / 240.0 * 100.0).coerceIn(0.0, 100.0)
        components += durationScore to 0.10
    }

    hrv?.let { value ->
        baseline("HRV")?.let { reference ->
            val hrvScore = (75.0 + ((value / reference) - 1.0) * 100.0).coerceIn(0.0, 100.0)
            components += hrvScore to 0.20
        }
    }
    restingHr?.let { value ->
        baseline("Пульс в покое")?.let { reference ->
            val restingHrScore = (75.0 - (value - reference) * 4.0).coerceIn(0.0, 100.0)
            components += restingHrScore to 0.15
        }
    }
    stress?.let {
        components += (100.0 - it.coerceIn(0.0, 100.0)) to 0.10
    }

    // Today's TSB is the balance at the start of today. Tomorrow's balance
    // uses today's post-load CTL/ATL, and is omitted if today's load is unknown.
    val balanceRow = trainingLoad.firstOrNull { it.date == endDate }
    val tsb = if (isTomorrow) {
        balanceRow?.takeIf { it.isComplete }?.let { it.ctl - it.atl }
    } else {
        balanceRow?.tsb
    }
    val fitness = if (isTomorrow) {
        balanceRow?.ctl
    } else {
        trainingLoad.lastOrNull { it.date < endDate }?.ctl ?: balanceRow?.ctl
    }?.coerceAtLeast(20.0)
    if (tsb != null && fitness != null) {
        // Normalize TSB by fitness so the same absolute balance is not treated
        // identically for athletes with very different training loads.
        val relativeBalance = tsb / fitness
        val balanceScore = (70.0 + relativeBalance * 50.0).coerceIn(0.0, 100.0)
        components += balanceScore to 0.20
    }

    if (components.isEmpty()) return RecoveryForecast(
        score = null,
        label = "Недостаточно данных",
        description = "Пока недостаточно данных, чтобы оценить восстановление."
    )

    val score = (components.sumOf { it.first * it.second } / components.sumOf { it.second })
        .toInt().coerceIn(0, 100)
    return when {
        score >= 75 -> RecoveryForecast(score, "Хорошая готовность",
            "Организм выглядит достаточно восстановленным. Можно планировать обычную тренировку.")
        score >= 55 -> RecoveryForecast(score, "Умеренная готовность",
            "Восстановление ещё не полное. Ориентируйся на самочувствие.")
        else -> RecoveryForecast(score, "Низкая готовность",
            "Организму может потребоваться больше времени на восстановление.")
    }
}

@Composable
private fun RecoveryForecastCard(forecast: RecoveryForecast, isTomorrow: Boolean) {
    val tint = when {
        forecast.score == null -> MaterialTheme.colorScheme.onSurfaceVariant
        forecast.score >= 75 -> Color(0xFF20A65A)
        forecast.score >= 55 -> Color(0xFFE0A33B)
        else -> Color(0xFFD65B60)
    }
    Card(colors = CardDefaults.cardColors(containerColor = tint.copy(alpha = 0.10f))) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (isTomorrow) "Прогноз на завтра" else "Прогноз на сегодня",
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            CalendarStatusTag(forecast.label, tint)
            Text(forecast.score?.let { "$it/100" } ?: "—/100",
                style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = tint)
            Text(forecast.description, style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun calendarSportColor(sport: String): Color = when (sport.lowercase(Locale.ROOT)) {
    "велосипед", "велоспорт", "cycling" -> Color(0xFF4EA6D8)
    "бег", "running" -> Color(0xFF72B88A)
    "плавание", "swimming" -> Color(0xFF55A9C9)
    "силовая", "strength" -> Color(0xFF48A889)
    else -> Color(0xFF9A8BC2)
}

@Composable
private fun CalendarActivityIcon(sport: String, tint: Color) {
    val icon = when (sport.lowercase(Locale.ROOT)) {
        "велосипед", "велоспорт", "cycling" -> Icons.Default.DirectionsBike
        "бег", "running" -> Icons.Default.DirectionsRun
        "плавание", "swimming" -> Icons.Default.Pool
        "силовая", "strength" -> Icons.Default.FitnessCenter
        "отдых", "rest" -> Icons.Default.SelfImprovement
        else -> Icons.Default.Sports
    }
    Icon(icon, contentDescription = sport, tint = tint, modifier = Modifier.size(26.dp))
}

@Composable
private fun CalendarStatusTag(label: String, color: Color) {
    Surface(color = color.copy(alpha = 0.14f), shape = RoundedCornerShape(50)) {
        Text(label, Modifier.padding(horizontal = 11.dp, vertical = 6.dp), color = color, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun CalendarScreen(
    events: List<CalendarEventEntity>,
    workouts: List<WorkoutEntity>,
    metrics: List<ProfileMetricEntity>,
    trainingLoad: List<DailyCyclingLoad>,
    onSave: (CalendarEventEntity) -> Unit,
    onDelete: (String) -> Unit,
    onOpenWorkout: (String) -> Unit,
    month: YearMonth,
    onMonthChange: (YearMonth) -> Unit,
    selectedDate: LocalDate,
    onSelectedDateChange: (LocalDate) -> Unit
) {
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
    val sleepByDate = remember(metrics, zone) {
        metrics.asSequence()
            .filter { it.metricKey == "Продолжительность сна" && it.source == "COROS" && it.value > 0.0 }
            .groupBy { Instant.ofEpochMilli(it.effectiveAt).atZone(zone).toLocalDate() }
            .mapValues { (_, entries) -> entries.maxByOrNull { it.effectiveAt }!!.value.toInt() }
    }

    val selectedSleepMinutes = sleepByDate[selectedDate]
    val today = LocalDate.now(zone)
    val showRecoveryForecast = selectedDate == today || selectedDate == today.plusDays(1)
    val isTomorrowForecast = selectedDate == today.plusDays(1)
    val recoveryForecast = remember(metrics, trainingLoad, selectedDate, showRecoveryForecast) {
        if (showRecoveryForecast) calculateRecoveryForecast(selectedDate, isTomorrowForecast, metrics, trainingLoad, zone) else null
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onMonthChange(month.minusMonths(1)) }) { Icon(Icons.Default.ArrowBack, "Предыдущий месяц") }
            Text(month.format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale("ru"))).replaceFirstChar { it.titlecase(Locale("ru")) }, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            TextButton(onClick = { onMonthChange(YearMonth.now()); onSelectedDateChange(LocalDate.now()) }) { Text("Сегодня") }
            IconButton(onClick = { onMonthChange(month.plusMonths(1)) }) { Icon(Icons.Default.ArrowForward, "Следующий месяц") }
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
                        Modifier.weight(1f).padding(2.dp).background(if (day == selectedDate) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface, RoundedCornerShape(10.dp)).clickable { onSelectedDateChange(day) }.padding(vertical = 7.dp),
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
            if (selectedEvents.isEmpty() && selectedWorkouts.isEmpty() && selectedSleepMinutes == null && !showRecoveryForecast) item { Text("На этот день пока ничего нет", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 18.dp)) }
            selectedSleepMinutes?.let { sleepMinutes ->
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF8B78C6).copy(alpha = 0.12f))) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(Icons.Default.Bedtime, contentDescription = "Сон", tint = Color(0xFF9B86D8), modifier = Modifier.size(28.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Сон", fontWeight = FontWeight.SemiBold)
                                Text(sleepMinutes.div(60).toString() + " ч " + (sleepMinutes % 60) + " мин", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            CalendarStatusTag("COROS", Color(0xFF9B86D8))
                        }
                    }
                }
            }
            recoveryForecast?.let { forecast ->
                item { RecoveryForecastCard(forecast, isTomorrowForecast) }
            }
            if (selectedEvents.isNotEmpty()) item { Text("План и отдых", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(selectedEvents.size) { index ->
                val event = selectedEvents[index]
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    val isRest = event.type == "REST"
                    val tint = if (isRest) MaterialTheme.colorScheme.secondary else calendarSportColor(event.sport)
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CalendarActivityIcon(if (isRest) "Отдых" else event.sport, tint)
                        Column(Modifier.weight(1f)) {
                            Text(if (isRest) "Отдых" else event.title.ifBlank { event.sport }, fontWeight = FontWeight.SemiBold)
                            val time = DateTimeFormatter.ofPattern("HH:mm").withZone(zone).format(Instant.ofEpochMilli(event.startTime))
                            Text(time + if (isRest) " · День восстановления" else " · " + event.durationMinutes + " минут · " + event.sport, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (event.notes.isNotBlank()) Text(event.notes, style = MaterialTheme.typography.bodySmall)
                        }
                        CalendarStatusTag(if (isRest) "Отдых" else "План", if (isRest) MaterialTheme.colorScheme.secondary else Color(0xFF4C9FE8))
                        Column {
                            IconButton(onClick = { editing = event; showEditor = true }) { Icon(Icons.Default.Edit, "Изменить") }
                            IconButton(onClick = { onDelete(event.id) }) { Icon(Icons.Default.Delete, "Удалить") }
                        }
                    }
                }
            }
            if (selectedWorkouts.isNotEmpty()) item { Text("Фактические тренировки", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(selectedWorkouts.size) { index ->
                val workout = selectedWorkouts[index]
                Card {
                    Row(Modifier.fillMaxWidth().clickable { onOpenWorkout(workout.id) }.padding(horizontal = 12.dp, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CalendarActivityIcon(workout.sport, calendarSportColor(workout.sport))
                        Column(Modifier.weight(1f)) {
                            Text(workout.sport, fontWeight = FontWeight.SemiBold)
                            val time = DateTimeFormatter.ofPattern("HH:mm").withZone(zone).format(Instant.ofEpochMilli(workout.startTime))
                            Text(time + " · " + (workout.activeSeconds / 60) + " минут", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        CalendarStatusTag("Факт", Color(0xFF20A65A))
                    }
                }
            }
        }
    }
    if (showEditor) CalendarEventDialog(editing, selectedDate, { showEditor = false }, {
        onSave(it)
        onSelectedDateChange(Instant.ofEpochMilli(it.startTime).atZone(zone).toLocalDate())
        onMonthChange(YearMonth.from(Instant.ofEpochMilli(it.startTime).atZone(zone).toLocalDate()))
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
