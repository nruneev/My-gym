package com.nruneev.mygym

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas as NativeCanvas
import android.graphics.Paint
import android.graphics.RectF
import android.provider.MediaStore
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.DirectionsBike
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.nruneev.mygym.data.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import java.text.SimpleDateFormat
import java.io.File
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

private val Bg = Color(0xFFF0F2ED)
private val Panel = Color(0xFFFAFBF8)
private val Green = Color(0xFF72B88A)
private val AccentRed = Color(0xFFE45D62)
private val AccentYellow = Color(0xFFE8C96D)
private val AccentPurple = Color(0xFF9276A8)
private val AccentBlue = Color(0xFF80BEFF)
private val Muted = Color(0xFF737A73)
private val Ink = Color(0xFF252A27)
private val sports = listOf("Велосипед", "Бег", "Плавание", "Силовая", "Другое")
private val SportColors = listOf(
    Color(0xFF80BEFF), Color(0xFF72B88A), Color(0xFFE8C96D),
    Color(0xFF9276A8), Color(0xFFE49A9D)
)
private fun sportColor(sport: String): Color =
    SportColors[sports.indexOf(sport).takeIf { it >= 0 } ?: 0]
private fun activityShade(index: Int): Color =
    AccentBlue.copy(alpha = (1f - index * 0.13f).coerceIn(0.38f, 1f))

private val metricOptions = listOf("Вес" to "кг", "Рост" to "см", "Пульс покоя" to "уд/мин", "Максимальный пульс" to "уд/мин", "FTP" to "Вт", "Размер ноги" to "EU")
private data class DisplayUnits(val distance: String = "км", val weight: String = "кг", val pool: String = "м") {
    companion object {
        fun load(context: Context): DisplayUnits {
            val p = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
            return DisplayUnits(p.getString("distance", "км") ?: "км", p.getString("weight", "кг") ?: "кг", p.getString("pool", "м") ?: "м")
        }
    }
}
private val LocalDisplayUnits = staticCompositionLocalOf { DisplayUnits() }
private const val KM_TO_MILES = 0.621371
private const val KG_TO_POUNDS = 2.2046226218
private fun distanceUnit(sport: String, units: DisplayUnits) = if (sport == "Плавание") units.pool else units.distance
private fun distanceValue(meters: Double, sport: String, units: DisplayUnits): Double = when {
    sport == "Плавание" && units.pool == "ярды" -> meters * 1.0936133
    sport != "Плавание" && units.distance == "мили" -> meters / 1000.0 * KM_TO_MILES
    else -> meters / 1000.0
}
private fun formatDistance(meters: Double, sport: String, units: DisplayUnits): String =
    String.format(Locale.getDefault(), if (sport == "Плавание") "%.0f %s" else "%.2f %s", distanceValue(meters, sport, units), distanceUnit(sport, units))
private fun weightValue(kg: Double, units: DisplayUnits) = if (units.weight == "фунты") kg * KG_TO_POUNDS else kg

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MyGymApp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MyGymApp() {
    val context = LocalContext.current
    val db = remember { AppDatabase.get(context) }
    val dao = remember { db.workoutDao() }
    val workouts by dao.observeWorkouts().collectAsState(initial = emptyList())
    val exercises by dao.observeExercises().collectAsState(initial = emptyList())
    val metrics by dao.observeMetrics().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var displayUnits by remember { mutableStateOf(DisplayUnits.load(context)) }
    var tab by remember { mutableIntStateOf(0) }
    var selectedWorkout by remember { mutableStateOf<String?>(null) }
    var showAddWorkout by remember { mutableStateOf(false) }
    var showAddExercise by remember { mutableStateOf(false) }
    var showMetric by remember { mutableStateOf(false) }
    var selectedMonth by remember { mutableStateOf(YearMonth.now()) }
    var filterSport by remember { mutableStateOf("Все") }
    var message by remember { mutableStateOf<String?>(null) }
    var selectedMetric by remember { mutableStateOf("Длительность") }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        if (uris.isNotEmpty()) scope.launch {
            var imported = 0
            var mergedCount = 0
            val errors = mutableListOf<String>()
            val knownWorkouts = workouts.toMutableList()
            uris.forEach { uri ->
                runCatching {
                    val parsed = FitImporter.parse(context, uri)
                    val existing = knownWorkouts.firstOrNull {
                        (it.sport == parsed.workout.sport || it.sport == "Другое") &&
                            kotlin.math.abs(it.startTime - parsed.workout.startTime) < 5 * 60 * 1000 &&
                            kotlin.math.abs(it.durationSeconds - parsed.workout.durationSeconds) < 15 * 60
                    }
                    if (existing == null) {
                        dao.upsertWorkout(parsed.workout)
                        dao.upsertSamples(parsed.samples)
                        knownWorkouts.add(parsed.workout)
                        imported++
                    } else {
                        val merged = existing.copy(
                            sport = parsed.workout.sport,
                            subtype = parsed.workout.subtype,
                            durationSeconds = parsed.workout.durationSeconds.takeIf { it > 0 } ?: existing.durationSeconds,
                            activeSeconds = parsed.workout.activeSeconds.takeIf { it > 0 } ?: existing.activeSeconds,
                            distanceMeters = parsed.workout.distanceMeters ?: existing.distanceMeters,
                            avgHeartRate = parsed.workout.avgHeartRate ?: existing.avgHeartRate,
                            maxHeartRate = parsed.workout.maxHeartRate ?: existing.maxHeartRate,
                            avgPower = parsed.workout.avgPower ?: existing.avgPower,
                            maxPower = parsed.workout.maxPower ?: existing.maxPower,
                            avgCadence = parsed.workout.avgCadence ?: existing.avgCadence,
                            source = if (existing.source == "manual") "manual + FIT" else existing.source + " + FIT",
                            sourceKey = parsed.workout.sourceKey
                        )
                        dao.upsertWorkout(merged)
                        dao.upsertSamples(parsed.samples.map { it.copy(workoutId = existing.id) })
                        val index = knownWorkouts.indexOfFirst { it.id == existing.id }
                        if (index >= 0) knownWorkouts[index] = merged
                        mergedCount++
                    }
                }.onFailure { errors.add("${uri.lastPathSegment ?: "FIT"}: ${it.message ?: "ошибка файла"}") }
            }
            message = buildString {
                append("Обработка FIT завершена. Новых: $imported, объединено: $mergedCount.")
                if (errors.isNotEmpty()) append("\nОшибок: ${errors.size}\n").append(errors.take(3).joinToString("\n"))
            }
        }
    }

    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) scope.launch {
            runCatching {
                db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { cursor -> cursor.moveToFirst() }
                val databaseFile = context.getDatabasePath("mygym.db")
                context.contentResolver.openOutputStream(uri)?.use { output ->
                    ZipOutputStream(output).use { zip ->
                        zip.putNextEntry(ZipEntry("mygym.db"))
                        databaseFile.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                        zip.putNextEntry(ZipEntry("backup-info.txt"))
                        zip.write("My Gym backup v1".toByteArray())
                        zip.closeEntry()
                    }
                } ?: error("Не удалось создать файл")
                message = "Резервная копия создана"
            }.onFailure { message = "Ошибка резервного копирования: ${it.message}" }
        }
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            runCatching {
                val temp = File(context.cacheDir, "restore-mygym.db")
                var found = false
                context.contentResolver.openInputStream(uri)?.use { input ->
                    ZipInputStream(input).use { zip ->
                        while (true) {
                            val entry = zip.nextEntry ?: break
                            if (entry.name == "mygym.db") {
                                temp.outputStream().use { zip.copyTo(it) }
                                found = true
                            }
                            zip.closeEntry()
                        }
                    }
                } ?: error("Не удалось открыть архив")
                require(found) { "В архиве нет базы My Gym" }
                AppDatabase.closeInstance()
                temp.copyTo(context.getDatabasePath("mygym.db"), overwrite = true)
                File(context.getDatabasePath("mygym.db").path + "-wal").delete()
                File(context.getDatabasePath("mygym.db").path + "-shm").delete()
                message = "Копия восстановлена. Перезапусти приложение для обновления данных."
            }.onFailure { message = "Не удалось восстановить копию: ${it.message}" }
        }
    }

    LaunchedEffect(Unit) {
        if (dao.observeExercises().first().isEmpty()) {
            listOf(
                ExerciseEntity("pullup", "Гравитрон на брусьях", "Грудь, трицепс", "Контролируемо опускайся и выжимай себя вверх без рывка.", "Не раскачивайся, плечи держи стабильно."),
                ExerciseEntity("legpress", "Жим ногами в тренажёре", "Квадрицепс, ягодицы", "Плавно опускай платформу и выжимай без резкого разгибания коленей.", "Не отрывай таз от спинки."),
                ExerciseEntity("curl", "Сгибания на бицепс с гантелями", "Бицепс", "Держи локти рядом с корпусом, сгибай руки без раскачивания.", "Не помогай себе корпусом."),
                ExerciseEntity("pulldown", "Верхняя тяга", "Широчайшие", "Тяни рукоять к верхней части груди, направляя локти вниз.", "Не тяни за голову."),
                ExerciseEntity("lateral", "Разведение рук на дельты", "Дельты", "Плавно разводи слегка согнутые руки в стороны.", "Не поднимай плечи.")
            ).forEach { dao.upsertExercise(it) }
        }
        val prefs = context.getSharedPreferences("mygym", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("legacy_migrated", false)) {
            if (dao.observeWorkouts().first().isEmpty()) migrateLegacySessions(context, dao)
            prefs.edit().putBoolean("legacy_migrated", true).apply()
        }
    }

    val baseTypography = Typography()
    val gymTypography = baseTypography.copy(
        bodyLarge = baseTypography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
        bodyMedium = baseTypography.bodyMedium.copy(fontWeight = FontWeight.Medium),
        bodySmall = baseTypography.bodySmall.copy(fontWeight = FontWeight.Medium),
        titleLarge = baseTypography.titleLarge.copy(fontWeight = FontWeight.Bold),
        titleMedium = baseTypography.titleMedium.copy(fontWeight = FontWeight.Bold),
        titleSmall = baseTypography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = baseTypography.labelLarge.copy(fontWeight = FontWeight.Bold),
        labelMedium = baseTypography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        labelSmall = baseTypography.labelSmall.copy(fontWeight = FontWeight.Medium)
    )
    BackHandler(enabled = true) {
        when {
            message != null -> message = null
            showAddWorkout -> showAddWorkout = false
            showAddExercise -> showAddExercise = false
            showMetric -> showMetric = false
            selectedWorkout != null -> selectedWorkout = null
            tab != 0 -> tab = 0
            else -> Unit
        }
    }
    MaterialTheme(
        colorScheme = lightColorScheme(
            background = Bg, surface = Panel, primary = AccentBlue, onPrimary = Color.White,
            onBackground = Ink, onSurface = Ink, secondary = AccentPurple,
            tertiary = AccentBlue, error = AccentRed, outline = AccentBlue
        ),
        typography = gymTypography
    ) {
        CompositionLocalProvider(LocalDisplayUnits provides displayUnits) {
        Scaffold(
            containerColor = Bg,
            bottomBar = {                NavigationBar(containerColor = Panel, contentColor = Ink) {
                    NavigationBarItem(selected = tab == 0, onClick = { tab = 0; selectedWorkout = null }, icon = { Icon(Icons.Default.Analytics, null) }, label = { Text("Статистика") })
                    NavigationBarItem(selected = tab == 1, onClick = { tab = 1; selectedWorkout = null }, icon = { Icon(Icons.Default.History, null) }, label = { Text("Тренировки") })
                    NavigationBarItem(selected = tab == 2, onClick = { tab = 2; selectedWorkout = null }, icon = { Icon(Icons.Default.FitnessCenter, null) }, label = { Text("Упражнения") })
                    NavigationBarItem(selected = tab == 3, onClick = { tab = 3; selectedWorkout = null }, icon = { Icon(Icons.Default.Person, null) }, label = { Text("Профиль") })
                    NavigationBarItem(selected = tab == 4, onClick = { tab = 4; selectedWorkout = null }, icon = { Icon(Icons.Default.MoreHoriz, null) }, label = { Text("Ещё") })
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("RIGEQY", color = AccentRed, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        Text(
                            if (selectedWorkout != null) "Тренировка" else listOf("Статистика", "Тренировки", "Упражнения", "Профиль", "Настройки")[tab],
                            style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold
                        )
                    }
                    if (tab == 0 && selectedWorkout == null) {
                        IconButton(onClick = { exportStatisticsImage(context, workouts, selectedMonth) }) {
                            Icon(Icons.Default.Share, contentDescription = "Экспорт статистики")
                        }
                    }
                    if (tab == 2) IconButton(onClick = { showAddExercise = true }) { Icon(Icons.Default.Add, "Добавить упражнение") }
                    if (selectedWorkout != null) IconButton(onClick = { selectedWorkout = null }) { Icon(Icons.Default.ArrowBack, "Назад") }
                }
                when {
                    selectedWorkout != null -> {
                        val workout = workouts.firstOrNull { it.id == selectedWorkout }
                        if (workout != null) WorkoutDetails(workout, dao, onMessage = { message = it }, onBack = { selectedWorkout = null })
                    }
                    tab == 0 -> StatisticsScreen(workouts, selectedMonth, { selectedMonth = selectedMonth.minusMonths(1) }, { selectedMonth = selectedMonth.plusMonths(1) })
                    tab == 1 -> WorkoutsScreen(workouts, filterSport, { filterSport = it }, onOpen = { selectedWorkout = it }, onImport = { importLauncher.launch(arrayOf("application/octet-stream", "application/vnd.ant.fit", "*/*")) }, onAdd = { showAddWorkout = true })
                    tab == 2 -> ExercisesScreen(exercises, workouts, onAdd = { showAddExercise = true })
                    tab == 3 -> ProfileScreen(metrics, onAdd = { showMetric = true })
                    else -> SettingsScreen(
                        units = displayUnits,
                        onUnitsChange = { updated ->
                            displayUnits = updated
                            context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit()
                                .putString("distance", updated.distance).putString("weight", updated.weight).putString("pool", updated.pool).apply()
                        },
                        onBackup = { backupLauncher.launch("mygym-backup-${System.currentTimeMillis()}.zip") },
                        onRestore = { restoreLauncher.launch(arrayOf("application/zip", "application/octet-stream")) },
                     )
                }
            }
        }
    }

    if (showAddWorkout) AddWorkoutDialog(
        onDismiss = { showAddWorkout = false },
        onSave = { sport, date, duration, distance, hr, rpe, notes ->
            scope.launch {
                dao.upsertWorkout(WorkoutEntity(
                    id = UUID.randomUUID().toString(),
                    startTime = date,
                    sport = sport,
                    durationSeconds = duration * 60L,
                    activeSeconds = duration * 60L,
                    distanceMeters = distance.takeIf { it > 0.0 }?.let { value ->
                        (when {
                            sport == "Плавание" && displayUnits.pool == "ярды" -> value / 1.0936133
                            sport != "Плавание" && displayUnits.distance == "мили" -> value / KM_TO_MILES
                            else -> value
                        }) * 1000.0
                    },
                    avgHeartRate = hr.takeIf { it > 0 },
                    rpe = rpe,
                    notes = notes,
                    source = "manual",
                    isManual = true
                ))
                showAddWorkout = false
                message = "Тренировка сохранена"
            }
        }
    )
    if (showAddExercise) AddExerciseDialog(onDismiss = { showAddExercise = false }, onSave = { name, muscles, technique ->
        scope.launch {
            dao.upsertExercise(ExerciseEntity(UUID.randomUUID().toString(), name, muscles, technique, ""))
            showAddExercise = false
            message = "Упражнение добавлено"
        }
    })
    if (showMetric) AddMetricDialog(onDismiss = { showMetric = false }, onSave = { key, value, unit ->
        scope.launch { dao.upsertMetric(ProfileMetricEntity(metricKey = key, value = value, unit = unit, effectiveAt = System.currentTimeMillis())); showMetric = false }
    })
    message?.let { msg ->
        AlertDialog(onDismissRequest = { message = null }, title = { Text("My Gym") }, text = { Text(msg) }, confirmButton = { TextButton(onClick = { message = null }) { Text("ОК") } })
    }
        }
}

@Composable
private fun StatisticsScreen(
    workouts: List<WorkoutEntity>, month: YearMonth, previous: () -> Unit, next: () -> Unit,
 ) {
    val monthWorkouts = workouts.filter { YearMonth.from(Instant.ofEpochMilli(it.startTime).atZone(ZoneId.systemDefault())) == month }
    val activeByDay = workouts.filter { it.activeSeconds > 0 }.groupBy {
        Instant.ofEpochMilli(it.startTime).atZone(ZoneId.systemDefault()).toLocalDate()
    }.mapValues { it.value.sumOf { w -> w.activeSeconds } }
    val values = activeByDay.values.sorted()
    val thresholds = if (values.isEmpty()) listOf(0L, 0L, 0L, 0L) else listOf(
        values[(values.size * .25).toInt().coerceAtMost(values.lastIndex)],
        values[(values.size * .50).toInt().coerceAtMost(values.lastIndex)],
        values[(values.size * .75).toInt().coerceAtMost(values.lastIndex)],
        values.last()
    )
    val dayCount = month.lengthOfMonth()
    val firstOffset = (month.atDay(1).dayOfWeek.value + 6) % 7
    val calendarCells = (0 until firstOffset).map { 0 } + (1..dayCount).toList()
    val totalMinutes = monthWorkouts.sumOf { it.activeSeconds } / 60
    val sportsDuration = sports.map { s -> s to monthWorkouts.filter { it.sport == s }.sumOf { it.activeSeconds } }.filter { it.second > 0 }
    val avgHr = sports.mapNotNull { s ->
        val ws = monthWorkouts.filter { it.sport == s && it.avgHeartRate != null && it.activeSeconds > 0 }
        if (ws.isEmpty()) null else s to (ws.sumOf { it.avgHeartRate!!.toLong() * it.activeSeconds } / ws.sumOf { it.activeSeconds }).toInt()
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = previous) { Icon(Icons.Default.ArrowBack, null) }
            Text(month.format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale("ru"))).replaceFirstChar { it.uppercase() }, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center, fontWeight = FontWeight.SemiBold)
            IconButton(onClick = next) { Icon(Icons.Default.ArrowForward, null) }
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel, contentColor = Ink)) {
                    Column(Modifier.padding(16.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Активность", modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold)
                            Text("${monthWorkouts.size} тренировок", color = Muted, style = MaterialTheme.typography.labelMedium)
                        }
                        Text("${totalMinutes / 60} ч ${totalMinutes % 60} мин за месяц", color = Green, style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) { listOf("Пн","Вт","Ср","Чт","Пт","Сб","Вс").forEach { Text(it, modifier = Modifier.weight(1f), color = Muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.labelSmall) } }
                        val rows = calendarCells.chunked(7)
                        rows.forEach { week ->
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.padding(top = 5.dp)) {
                                week.forEach { day ->
                                    val seconds = if (day == 0) 0L else activeByDay[month.atDay(day)] ?: 0L
                                    val level = when {
                                        seconds <= 0 -> 0
                                        seconds <= thresholds[0] -> 1
                                        seconds <= thresholds[1] -> 2
                                        seconds <= thresholds[2] -> 3
                                        else -> 4
                                    }
                                    Box(Modifier.weight(1f).aspectRatio(1f).background(
                                        listOf(
                                            Color(0xFFE9E9E2),
                                            AccentBlue.copy(alpha = 0.22f),
                                            AccentBlue.copy(alpha = 0.40f),
                                            AccentBlue.copy(alpha = 0.64f),
                                            AccentBlue
                                        )[level],
                                        RoundedCornerShape(4.dp)
                                    ), contentAlignment = Alignment.Center) {
                                        if (day > 0) Text(day.toString(), style = MaterialTheme.typography.labelSmall, color = if (level >= 3) Bg else Color.White)
                                    }
                                }
                                repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                        Text("Шкала адаптируется по всей истории тренировок", color = Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            }
            item {
                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Распределение времени по видам спорта", fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(22.dp))
                        if (sportsDuration.isEmpty()) {
                            Text("Пока нет данных", color = Muted)
                        } else {
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                DonutChart(
                                    sportsDuration.map { it.second.toFloat() },
                                    Modifier.size(164.dp),
                                    colors = sportsDuration.map { sportColor(it.first) }
                                )
                            }
                            Spacer(Modifier.height(22.dp))
                            Column(
                                Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(9.dp)
                            ) {
                                sportsDuration.forEach { (sport, seconds) ->
                                    SportLegendRow(
                                        sport = sport,
                                        value = "${seconds / 3600}ч ${seconds % 3600 / 60}м",
                                        color = sportColor(sport)
                                    )
                                }
                            }
                        }
                    }
                }
            }
            item {
                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Средний пульс по видам спорта", fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(22.dp))
                        if (avgHr.isEmpty()) {
                            Text("Нет тренировок с пульсом за этот месяц", color = Muted)
                        } else {
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                DonutChart(
                                    avgHr.map { it.second.toFloat() },
                                    Modifier.size(164.dp),
                                    colors = avgHr.map { sportColor(it.first) }
                                )
                            }
                            Spacer(Modifier.height(22.dp))
                            Column(
                                Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(9.dp)
                            ) {
                                avgHr.forEach { (sport, hr) ->
                                    SportLegendRow(
                                        sport = sport,
                                        value = "$hr уд/мин · ${monthWorkouts.count { it.sport == sport && it.avgHeartRate != null }} тр.",
                                        color = sportColor(sport)
                                    )
                                }
                            }
                        }
                    }
                }
            }
            item {
                val rpeGroups = sports.mapNotNull { sport ->
                    val sessions = monthWorkouts.filter { it.sport == sport && it.rpe != null }
                    val load = sessions.sumOf { (it.activeSeconds / 60L) * (it.rpe ?: 0) }
                    if (load <= 0L) null else sport to (load to sessions)
                }
                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Распределение нагрузки · RPE", fontWeight = FontWeight.Bold)
                        if (rpeGroups.isEmpty()) {
                            Text("Добавляй RPE к тренировкам, чтобы увидеть распределение нагрузки", color = Muted)
                        } else {
                            Spacer(Modifier.height(22.dp))
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                DonutChart(
                                    rpeGroups.map { it.second.first.toFloat() },
                                    Modifier.size(164.dp),
                                    colors = rpeGroups.map { sportColor(it.first) }
                                )
                            }
                            Spacer(Modifier.height(22.dp))
                            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                rpeGroups.forEach { (sport, data) ->
                                    val sessions = data.second
                                    val averageRpe = sessions.mapNotNull { it.rpe }.average()
                                    SportLegendRow(
                                        sport,
                                        "${data.first} ед. · RPE ${String.format(Locale.getDefault(), "%.1f", averageRpe)} · ${sessions.size} тр.",
                                        sportColor(sport)
                                    )
                                }
                            }
                        }
                    }
                }
            }
            item {
                val sportSessions = sports.map { sport ->
                    sport to monthWorkouts.count { it.sport == sport }
                }.filter { it.second > 0 }
                Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Распределение тренировок по видам спорта", fontWeight = FontWeight.Bold)
                        if (sportSessions.isEmpty()) {
                            Text("Пока нет тренировок", color = Muted)
                        } else {
                            Spacer(Modifier.height(22.dp))
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                DonutChart(
                                    sportSessions.map { it.second.toFloat() },
                                    Modifier.size(164.dp),
                                    colors = sportSessions.map { sportColor(it.first) }
                                )
                            }
                            Spacer(Modifier.height(22.dp))
                            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                sportSessions.forEach { (sport, count) ->
                                    SportLegendRow(sport, "${count} тр.", sportColor(sport))
                                }
                            }
                        }
                    }
                }
            }
         }
    }
}

@Composable
private fun WorkoutsScreen(workouts: List<WorkoutEntity>, filter: String, onFilter: (String) -> Unit, onOpen: (String) -> Unit, onImport: () -> Unit, onAdd: () -> Unit) {
    val units = LocalDisplayUnits.current
    val zone = ZoneId.systemDefault()
    val shown = workouts
        .filter { filter == "Все" || it.sport == filter }
        .sortedByDescending { it.startTime }
    val monthlyGroups = shown.groupBy { workout ->
        Instant.ofEpochMilli(workout.startTime).atZone(zone).let { YearMonth.of(it.year, it.monthValue) }
    }.toSortedMap(compareByDescending { it })

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val filters = listOf("Все") + sports
            filters.forEach { f -> FilterChip(selected = filter == f, onClick = { onFilter(f) }, label = { Text(f) }) }
        }
        Row(Modifier.fillMaxWidth().offset(y = (-24).dp).padding(horizontal = 18.dp).padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onImport, modifier = Modifier.weight(1f)) { Icon(Icons.Default.FileOpen, null); Text("Импорт FIT") }
            Button(onClick = onAdd, modifier = Modifier.weight(1f)) { Icon(Icons.Default.Add, null); Text("Вручную") }
        }
        if (shown.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Пока нет тренировок", color = Muted) }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, top = 10.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                monthlyGroups.forEach { (month, monthWorkouts) ->
                    item(key = "month-${month}") {
                        val totalDistance = monthWorkouts.sumOf { it.distanceMeters ?: 0.0 }
                        val totalActiveSeconds = monthWorkouts.sumOf { it.activeSeconds.toLong() }
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = Panel)
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    month.format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale("ru"))).replaceFirstChar { it.titlecase(Locale("ru")) },
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Column(horizontalAlignment = Alignment.End) {
                                    if (totalDistance > 0.0) {
                                        Text(formatDistance(totalDistance, "Велосипед", units), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    }
                                    Text("${monthWorkouts.size} тренировок", color = Muted, style = MaterialTheme.typography.bodySmall)
                                    val hours = totalActiveSeconds / 3600
                                    val minutes = (totalActiveSeconds % 3600) / 60
                                    Text("${hours} ч ${minutes} мин", color = Muted, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                    items(monthWorkouts, key = { it.id }) { w ->
                        Card(
                            Modifier.fillMaxWidth().clickable { onOpen(w.id) },
                            colors = CardDefaults.cardColors(containerColor = Panel)
                        ) {
                            Column(Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(w.sport, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                    Text(if (w.source.contains("FIT")) "FIT" else "Ручная", color = Green, style = MaterialTheme.typography.labelSmall)
                                }
                                Text(
                                    DateTimeFormatter.ofPattern("dd.MM.yyyy · HH:mm").withZone(zone).format(Instant.ofEpochMilli(w.startTime)),
                                    color = Muted
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 8.dp)) {
                                    Text("${w.activeSeconds / 60} мин")
                                    w.distanceMeters?.let { Text(formatDistance(it, w.sport, units)) }
                                    w.avgHeartRate?.let { Text("$it уд/мин") }
                                    w.rpe?.let { Text("RPE $it/10") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkoutDetails(workout: WorkoutEntity, dao: WorkoutDao, onMessage: (String) -> Unit, onBack: () -> Unit) {
    val units = LocalDisplayUnits.current
    val scope = rememberCoroutineScope()
    var currentWorkout by remember(workout.id) { mutableStateOf(workout) }
    var samples by remember(currentWorkout.id) { mutableStateOf<List<WorkoutSampleEntity>>(emptyList()) }
    var sets by remember(currentWorkout.id) { mutableStateOf<List<ExerciseSetEntity>>(emptyList()) }
    var allExercises by remember { mutableStateOf<List<ExerciseEntity>>(emptyList()) }
    var showRpe by remember { mutableStateOf(false) }
    var showEdit by remember { mutableStateOf(false) }
    var showAddSet by remember { mutableStateOf(false) }
    var rpe by remember(currentWorkout.id) { mutableIntStateOf(currentWorkout.rpe ?: 5) }
    LaunchedEffect(currentWorkout.id) {
        samples = dao.getSamples(currentWorkout.id)
        sets = dao.getExerciseSets(currentWorkout.id)
        dao.observeExercises().collect { allExercises = it }
    }
    val orderedSamples = samples.sortedBy { it.timestamp }
    val altitudeValues = orderedSamples.mapNotNull { it.altitudeMeters }
    val elevationGain = altitudeValues.zipWithNext().sumOf { (before, after) -> (after - before).coerceAtLeast(0.0) }
    val workoutDistanceMeters = currentWorkout.distanceMeters
    val averageSpeed = when {
        workoutDistanceMeters != null && currentWorkout.activeSeconds > 0 ->
            workoutDistanceMeters / currentWorkout.activeSeconds * 3.6
        else -> orderedSamples.mapNotNull { it.speedMetersPerSecond }.takeIf { it.isNotEmpty() }?.average()?.times(3.6)
    }
    val durationText = String.format(
        Locale.getDefault(), "%02d:%02d:%02d",
        currentWorkout.activeSeconds / 3600,
        (currentWorkout.activeSeconds % 3600) / 60,
        currentWorkout.activeSeconds % 60
    )
    val metrics = buildList {
        add("Время активности" to durationText)
        currentWorkout.distanceMeters?.let { add("Дистанция" to formatDistance(it, currentWorkout.sport, units)) }
        averageSpeed?.let {
            val speed = if (currentWorkout.sport == "Плавание") it * (if (units.pool == "ярды") 1.0936133 else 1.0) else if (units.distance == "мили") it * KM_TO_MILES else it
            val speedUnit = if (currentWorkout.sport == "Плавание") "${units.pool}/с" else if (units.distance == "мили") "миль/ч" else "км/ч"
            add("Средняя скорость" to String.format(Locale.getDefault(), "%.1f %s", speed, speedUnit))
        }
        currentWorkout.avgHeartRate?.let { add("Средний пульс" to "$it уд/мин") }
        currentWorkout.maxHeartRate?.let { add("Максимальный пульс" to "$it уд/мин") }
        currentWorkout.avgPower?.let { add("Средняя мощность" to "$it Вт") }
        currentWorkout.maxPower?.let { add("Максимальная мощность" to "$it Вт") }
        currentWorkout.avgCadence?.let { add("Средний каденс" to "$it об/мин") }
        if (elevationGain > 0.0) add("Набор высоты" to "${elevationGain.toInt()} м")
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(currentWorkout.sport, color = Green, fontWeight = FontWeight.Bold)
                    Text(DateTimeFormatter.ofPattern("dd MMMM yyyy, HH:mm", Locale("ru")).withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(currentWorkout.startTime)), color = Muted)
                    Text("Общие показатели", fontWeight = FontWeight.SemiBold)
                    metrics.chunked(2).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { (label, value) ->
                                Column(Modifier.weight(1f).padding(vertical = 5.dp)) {
                                    Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                                    Text(label, color = Muted, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                    Text("Источник: ${currentWorkout.source}", color = Muted, style = MaterialTheme.typography.labelSmall)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { showRpe = true }) { Text("RPE: ${currentWorkout.rpe?.let { "$it/10" } ?: "не задан"} · изменить") }
                        TextButton(onClick = { showEdit = true }) { Text("Редактировать") }
                    }
                }
            }
        }
        val heartRatePoints = orderedSamples.mapNotNull { s -> s.heartRate?.toFloat()?.let { s.timestamp to it } }
        val powerPoints = orderedSamples.mapNotNull { s -> s.power?.toFloat()?.let { s.timestamp to it } }
        val speedFactor = if (currentWorkout.sport == "Плавание") (if (units.pool == "ярды") 1.0936133 else 1.0) else if (units.distance == "мили") KM_TO_MILES else 1.0
        val speedPoints = orderedSamples.mapNotNull { s -> s.speedMetersPerSecond?.times(3.6 * speedFactor)?.toFloat()?.let { s.timestamp to it } }
        val cadencePoints = orderedSamples.mapNotNull { s -> s.cadence?.toFloat()?.let { s.timestamp to it } }
        val altitudePoints = orderedSamples.mapNotNull { s -> s.altitudeMeters?.toFloat()?.let { s.timestamp to it } }

        if (heartRatePoints.size > 1) item { MetricChart("Пульс", "уд/мин", heartRatePoints) }
        if (powerPoints.size > 1) item { MetricChart("Мощность", "Вт", powerPoints) }
        if (speedPoints.size > 1) item { MetricChart("Скорость", if (currentWorkout.sport == "Плавание") "${units.pool}/ч" else if (units.distance == "мили") "миль/ч" else "км/ч", speedPoints) }
        if (cadencePoints.size > 1) item { MetricChart("Каденс", "об/мин", cadencePoints) }
        if (altitudePoints.size > 1) item { MetricChart("Высота", "м", altitudePoints) }
        if (currentWorkout.sport == "Силовая") item {
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(16.dp)) {
                    Text("Упражнения и подходы", fontWeight = FontWeight.Bold)
                    sets.forEach { set ->
                        val name = allExercises.firstOrNull { it.id == set.exerciseId }?.name ?: "Упражнение"
                        Text("$name · ${set.kind}: ${set.weightKg?.let { String.format(Locale.getDefault(), "%.1f", weightValue(it, units)) } ?: "—"} ${units.weight} × ${set.reps ?: "—"}")
                    }
                    TextButton(onClick = { showAddSet = true }) { Icon(Icons.Default.Add, null); Text("Добавить подход") }
                }
            }
        }
    }
    if (showAddSet) AddWorkoutSetDialog(exercises = allExercises, onDismiss = { showAddSet = false }, onSave = { exerciseId, kind, weight, reps ->
        scope.launch {
            val storedKg = weight?.let { if (units.weight == "фунты") it / KG_TO_POUNDS else it }
            dao.upsertExerciseSets(listOf(ExerciseSetEntity(workoutId = currentWorkout.id, exerciseId = exerciseId, position = sets.size, kind = kind, weightKg = storedKg, reps = reps)))
            sets = dao.getExerciseSets(currentWorkout.id)
            showAddSet = false
        }
    })
    if (showEdit) EditWorkoutDialog(workout = currentWorkout, onDismiss = { showEdit = false }, onSave = { duration, distance, hr, notes ->
        scope.launch {
            val updated = currentWorkout.copy(
                durationSeconds = duration * 60L,
                activeSeconds = duration * 60L,
                distanceMeters = distance?.let { value ->
                    (when {
                        currentWorkout.sport == "Плавание" && units.pool == "ярды" -> value / 1.0936133
                        currentWorkout.sport != "Плавание" && units.distance == "мили" -> value / KM_TO_MILES
                        else -> value
                    }) * 1000.0
                },
                avgHeartRate = hr,
                notes = notes
            )
            dao.upsertWorkout(updated)
            currentWorkout = updated
            showEdit = false
        }
    })
    if (showRpe) AlertDialog(
        onDismissRequest = { showRpe = false },
        title = { Text("Оценка нагрузки (RPE)") },
        text = { Column {
            Text("$rpe / 10", color = Green, style = MaterialTheme.typography.headlineMedium)
            Slider(value = rpe.toFloat(), onValueChange = { rpe = it.toInt() }, valueRange = 1f..10f, steps = 8)
            Text("1 — очень легко · 10 — максимальное усилие", color = Muted)
        } },
        confirmButton = { TextButton(onClick = {
            scope.launch {
                val updated = currentWorkout.copy(rpe = rpe)
                dao.upsertWorkout(updated)
                currentWorkout = updated
                showRpe = false
                onMessage("RPE сохранён")
            }
        }) { Text("Сохранить") } },
        dismissButton = { TextButton(onClick = { showRpe = false }) { Text("Отмена") } }
    )
}

@Composable
private fun AddWorkoutSetDialog(exercises: List<ExerciseEntity>, onDismiss: () -> Unit, onSave: (String, String, Double?, Int?) -> Unit) {
    val units = LocalDisplayUnits.current
    var exerciseId by remember { mutableStateOf(exercises.firstOrNull()?.id.orEmpty()) }
    var kind by remember { mutableStateOf("Основной") }
    var weight by remember { mutableStateOf("") }
    var reps by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Добавить подход") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            exercises.forEach { ex -> Row(verticalAlignment = Alignment.CenterVertically) { RadioButton(selected = exerciseId == ex.id, onClick = { exerciseId = ex.id }); Text(ex.name) } }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { listOf("Разминка", "Основной", "Заминка").forEach { value -> FilterChip(selected = kind == value, onClick = { kind = value }, label = { Text(value) }) } }
            OutlinedTextField(weight, { weight = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } }, label = { Text("Вес, ${units.weight}") }, singleLine = true)
            OutlinedTextField(reps, { reps = it.filter(Char::isDigit) }, label = { Text("Повторения") }, singleLine = true)
        }
    }, confirmButton = { TextButton(enabled = exerciseId.isNotBlank(), onClick = { onSave(exerciseId, kind, weight.replace(',', '.').toDoubleOrNull(), reps.toIntOrNull()) }) { Text("Сохранить") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } })
}

@Composable
private fun ExercisesScreen(exercises: List<ExerciseEntity>, workouts: List<WorkoutEntity>, onAdd: () -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(exercises, key = { it.id }) { ex ->
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(16.dp)) {
                    Text(ex.name, fontWeight = FontWeight.Bold)
                    Text(ex.muscleGroups, color = Green, style = MaterialTheme.typography.labelSmall)
                    if (ex.technique.isNotBlank()) Text(ex.technique, color = Muted, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item { OutlinedButton(onClick = onAdd, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentRed), border = androidx.compose.foundation.BorderStroke(1.dp, AccentRed)) { Icon(Icons.Default.Add, null); Text("Добавить упражнение") } }
    }
}

@Composable
private fun ProfileScreen(metrics: List<ProfileMetricEntity>, onAdd: () -> Unit) {
    val units = LocalDisplayUnits.current
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(16.dp)) {
                    Text("Физические показатели", fontWeight = FontWeight.Bold)
                    Text("Изменения сохраняются с датой и используются для анализа прогресса.", color = Muted, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = onAdd) { Icon(Icons.Default.Add, null); Text("Добавить показатель") }
                }
            }
        }
        items(metricOptions, key = { it.first }) { (key, defaultUnit) ->
            val latest = metrics.filter { it.metricKey == key }.maxByOrNull { it.effectiveAt }
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(key, fontWeight = FontWeight.SemiBold)
                        Text(latest?.let {
                            val v = if (key == "Вес") weightValue(it.value, units) else it.value
                            val u = if (key == "Вес") units.weight else it.unit
                            "${String.format(Locale.getDefault(), "%.1f", v)} $u · ${DateTimeFormatter.ofPattern("dd.MM.yyyy").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(it.effectiveAt))}"
                        } ?: "Не указано", color = Muted)
                    }
                    if (latest != null) {
                        val v = if (key == "Вес") weightValue(latest.value, units) else latest.value
                        Text(String.format(Locale.getDefault(), "%.1f", v), color = Green, style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    units: DisplayUnits,
    onUnitsChange: (DisplayUnits) -> Unit,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
 ) {
    var confirmRestore by remember { mutableStateOf(false) }
      LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(16.dp)) {
                    Text("Резервное копирование", fontWeight = FontWeight.Bold)
                    Button(onClick = onBackup, modifier = Modifier.fillMaxWidth()) { Text("Создать копию ZIP") }
                    OutlinedButton(onClick = { confirmRestore = true }, modifier = Modifier.fillMaxWidth()) { Text("Восстановить из ZIP") }
                }
            }
        }
        item {
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(16.dp)) {
                    Text("Единицы измерения", fontWeight = FontWeight.Bold)
                    UnitRow("Дистанция", units.distance, listOf("км", "мили")) { onUnitsChange(units.copy(distance = it)) }
                    UnitRow("Вес", units.weight, listOf("кг", "фунты")) { onUnitsChange(units.copy(weight = it)) }
                    UnitRow("Плавание", units.pool, listOf("м", "ярды")) { onUnitsChange(units.copy(pool = it)) }
                }
            }
        }
        item {
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(16.dp)) {
                    Text("О приложении", fontWeight = FontWeight.Bold)
                    Text("Rigeqy 1.0", color = Green)
                }
            }
        }
    }
    if (confirmRestore) AlertDialog(
        onDismissRequest = { confirmRestore = false },
        title = { Text("Восстановить резервную копию?") },
        text = { Text("Текущая локальная база данных будет заменена данными из выбранного архива. Перед продолжением убедись, что у тебя есть актуальная копия.") },
        confirmButton = { TextButton(onClick = { confirmRestore = false; onRestore() }) { Text("Продолжить") } },
        dismissButton = { TextButton(onClick = { confirmRestore = false }) { Text("Отмена") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditWorkoutDialog(workout: WorkoutEntity, onDismiss: () -> Unit, onSave: (Int, Double?, Int?, String) -> Unit) {
    var duration by remember { mutableStateOf((workout.activeSeconds / 60).toString()) }
    val units = LocalDisplayUnits.current
    var distance by remember { mutableStateOf(workout.distanceMeters?.let { distanceValue(it, workout.sport, units) }?.toString().orEmpty()) }
    var hr by remember { mutableStateOf(workout.avgHeartRate?.toString().orEmpty()) }
    var notes by remember { mutableStateOf(workout.notes) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Редактировать тренировку") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(duration, { duration = it.filter(Char::isDigit) }, label = { Text("Активное время, мин") }, singleLine = true)
            OutlinedTextField(distance, { distance = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } }, label = { Text("Дистанция, ${distanceUnit(workout.sport, units)}") }, singleLine = true)
            OutlinedTextField(hr, { hr = it.filter(Char::isDigit) }, label = { Text("Средний пульс") }, singleLine = true)
            OutlinedTextField(notes, { notes = it }, label = { Text("Заметки") }, minLines = 2)
        }
    }, confirmButton = { TextButton(onClick = {
        onSave(duration.toIntOrNull() ?: 0, distance.replace(',', '.').toDoubleOrNull(), hr.toIntOrNull(), notes)
    }) { Text("Сохранить") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } })
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddWorkoutDialog(onDismiss: () -> Unit, onSave: (String, Long, Int, Double, Int, Int?, String) -> Unit) {
    val units = LocalDisplayUnits.current
    var sport by remember { mutableStateOf("Велосипед") }
    var duration by remember { mutableStateOf("45") }
    var distance by remember { mutableStateOf("") }
    var hr by remember { mutableStateOf("") }
    var rpe by remember { mutableIntStateOf(5) }
    var notes by remember { mutableStateOf("") }
    var dateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showDatePicker by remember { mutableStateOf(false) }
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = dateMillis)
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Новая тренировка") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { showDatePicker = true }) {
                Text("Дата: " + DateTimeFormatter.ofPattern("dd.MM.yyyy").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(dateMillis)))
            }
            sports.forEach { s -> Row(verticalAlignment = Alignment.CenterVertically) { RadioButton(selected = sport == s, onClick = { sport = s }); Text(s) } }
            OutlinedTextField(duration, { duration = it.filter(Char::isDigit) }, label = { Text("Активное время, мин") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
            OutlinedTextField(distance, { distance = it.filter { c -> c.isDigit() || c == '.' || c == ',' } }, label = { Text("Дистанция, ${distanceUnit(sport, units)} (если есть)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
            OutlinedTextField(hr, { hr = it.filter(Char::isDigit) }, label = { Text("Средний пульс (если есть)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
            Text("RPE: $rpe/10")
            Slider(value = rpe.toFloat(), onValueChange = { rpe = it.toInt() }, valueRange = 1f..10f, steps = 8)
            OutlinedTextField(notes, { notes = it }, label = { Text("Заметка") })
        }
    }, confirmButton = { TextButton(onClick = {
        onSave(sport, dateMillis, duration.toIntOrNull() ?: 0, distance.replace(',', '.').toDoubleOrNull() ?: 0.0, hr.toIntOrNull() ?: 0, rpe, notes)
    }) { Text("Сохранить") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } })
    if (showDatePicker) DatePickerDialog(
        onDismissRequest = { showDatePicker = false },
        confirmButton = { TextButton(onClick = { datePickerState.selectedDateMillis?.let { selected -> dateMillis = Instant.ofEpochMilli(selected).atZone(ZoneOffset.UTC).toLocalDate().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() }; showDatePicker = false }) { Text("Выбрать") } },
        dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Отмена") } }
    ) { DatePicker(state = datePickerState) }
}

@Composable
private fun AddExerciseDialog(onDismiss: () -> Unit, onSave: (String, String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var muscles by remember { mutableStateOf("") }
    var technique by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Новое упражнение") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(name, { name = it }, label = { Text("Название") })
            OutlinedTextField(muscles, { muscles = it }, label = { Text("Группы мышц") })
            OutlinedTextField(technique, { technique = it }, label = { Text("Техника выполнения") }, minLines = 3)
        }
    }, confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onSave(name.trim(), muscles, technique) }) { Text("Добавить") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } })
}

@Composable
private fun AddMetricDialog(onDismiss: () -> Unit, onSave: (String, Double, String) -> Unit) {
    var key by remember { mutableStateOf(metricOptions.first().first) }
    var value by remember { mutableStateOf("") }
    val units = LocalDisplayUnits.current
    val unit = if (key == "Вес") units.weight else metricOptions.firstOrNull { it.first == key }?.second ?: ""
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Новый показатель") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            metricOptions.forEach { (label, _) -> Row(verticalAlignment = Alignment.CenterVertically) { RadioButton(selected = key == label, onClick = { key = label }); Text(label) } }
            OutlinedTextField(value, { value = it.filter { c -> c.isDigit() || c == '.' || c == ',' } }, label = { Text("Значение ($unit)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        }
    }, confirmButton = { TextButton(enabled = value.isNotBlank(), onClick = { value.replace(',', '.').toDoubleOrNull()?.let {
            val canonical = if (key == "Вес" && units.weight == "фунты") it / KG_TO_POUNDS else it
            onSave(key, canonical, if (key == "Вес") "кг" else unit)
        } }) { Text("Сохранить") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } })
}

@Composable
private fun UnitRow(title: String, selected: String, options: List<String>, onSelect: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, modifier = Modifier.weight(1f))
        Row(Modifier.width(112.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            options.forEach { option ->
                FilterChip(
                    selected = selected == option,
                    onClick = { onSelect(option) },
                    modifier = Modifier.weight(1f),
                    label = {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text(option, maxLines = 1)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun SportLegendRow(sport: String, value: String, color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(9.dp).background(color, RoundedCornerShape(50)))
        Spacer(Modifier.width(7.dp))
        Text(
            sport,
            modifier = Modifier.weight(1f),
            color = Ink,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            softWrap = false
        )
        Spacer(Modifier.width(5.dp))
        Text(
            value,
            color = Muted,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun DonutChart(
    values: List<Float>,
    modifier: Modifier = Modifier,
    colors: List<Color> = emptyList()
) {
    Canvas(modifier) {
        val total = values.sum().takeIf { it > 0f } ?: return@Canvas
        var angle = -90f
        values.forEachIndexed { i, value ->
            val sweep = value / total * 360f
            val color = when {
                colors.isNotEmpty() -> colors[i % colors.size]
                else -> listOf(AccentBlue, Green, AccentYellow, AccentPurple)[i % 4]
            }
            drawArc(color, angle, sweep, false, style = Stroke(width = 22.dp.toPx(), cap = StrokeCap.Butt))
            angle += sweep
        }
    }
}

@Composable
private fun MetricChart(
    title: String,
    unit: String,
    points: List<Pair<Long, Float>>,
    timeLabels: Boolean = false
) {
    if (points.size < 2) return
    val sorted = points.sortedBy { it.first }
    val values = sorted.map { it.second }
    val minValue = values.minOrNull() ?: return
    val maxValue = values.maxOrNull() ?: return
    val middleValue = values.average().toFloat()
    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel, contentColor = Ink)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Мин. ${String.format(Locale.getDefault(), "%.1f", minValue)} $unit", color = AccentBlue, style = MaterialTheme.typography.labelMedium)
                Text("Середина ${String.format(Locale.getDefault(), "%.1f", middleValue)} $unit", color = AccentPurple, style = MaterialTheme.typography.labelMedium)
                Text("Макс. ${String.format(Locale.getDefault(), "%.1f", maxValue)} $unit", color = AccentRed, style = MaterialTheme.typography.labelMedium)
            }
            MetricLineChart(sorted, unit, timeLabels, Modifier.fillMaxWidth().height(176.dp))
        }
    }
}

@Composable
private fun MetricLineChart(
    points: List<Pair<Long, Float>>,
    unit: String,
    timeLabels: Boolean,
    modifier: Modifier = Modifier
) {
    val minValue = points.minOf { it.second }
    val maxValue = points.maxOf { it.second }
    val midValue = points.map { it.second }.average().toFloat()
    val firstTime = points.first().first
    Canvas(modifier) {
        val left = 58.dp.toPx()
        val right = 16.dp.toPx()
        val top = 28.dp.toPx()
        val bottom = 34.dp.toPx()
        val width = (size.width - left - right).coerceAtLeast(1f)
        val height = (size.height - top - bottom).coerceAtLeast(1f)
        val range = (maxValue - minValue).takeIf { it > 0f } ?: 1f
        fun y(value: Float) = top + height - ((value - minValue) / range) * height
        val axisPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.DKGRAY
            textSize = 10.dp.toPx()
        }
        val gridPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.LTGRAY
            strokeWidth = 1.dp.toPx()
            pathEffect = android.graphics.DashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()), 0f)
        }
        val yLabels = listOf(maxValue, midValue, minValue)
        yLabels.forEach { value ->
            val py = y(value)
            val label = String.format(Locale.getDefault(), "%.1f", value)
            val labelWidth = axisPaint.measureText(label)
            drawContext.canvas.nativeCanvas.drawText(
                label,
                left - 8.dp.toPx() - labelWidth, py + 4.dp.toPx(), axisPaint
            )
        }
        val midY = y(midValue)
        drawContext.canvas.nativeCanvas.drawLine(left, midY, left + width, midY, gridPaint)
        val timeSpan = (points.last().first - firstTime).takeIf { it > 0L } ?: 1L
        val coords = points.mapIndexed { index, point ->
            val x = left + width * ((point.first - firstTime).toFloat() / timeSpan.toFloat())
            androidx.compose.ui.geometry.Offset(x, y(point.second))
        }
        for (index in 0 until coords.lastIndex) {
            drawLine(AccentBlue, coords[index], coords[index + 1], strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round)
        }
        val xLabels = listOf(points.first().first, points[points.size / 2].first, points.last().first)
        xLabels.forEachIndexed { index, timestamp ->
            val x = left + width * ((timestamp - firstTime).toFloat() / timeSpan.toFloat())
            val label = if (timeLabels) {
                DateTimeFormatter.ofPattern("dd.MM", Locale.getDefault()).withZone(ZoneId.systemDefault())
                    .format(Instant.ofEpochMilli(timestamp))
            } else {
                val elapsed = ((timestamp - firstTime).coerceAtLeast(0L) / 1000L)
                String.format(Locale.getDefault(), "%d:%02d", elapsed / 60, elapsed % 60)
            }
            val textWidth = axisPaint.measureText(label)
            drawContext.canvas.nativeCanvas.drawText(label, x - textWidth / 2f, size.height - 2.dp.toPx(), axisPaint)
        }
    }
}


@Composable
private fun SimpleLineChart(values: List<Float>, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        if (values.size < 2) return@Canvas
        val horizontalPadding = 4.dp.toPx()
        val verticalPadding = 8.dp.toPx()
        val min = values.minOrNull() ?: 0f
        val max = values.maxOrNull() ?: 1f
        val range = (max - min).takeIf { it > 0f } ?: 1f
        val plotWidth = (size.width - horizontalPadding * 2).coerceAtLeast(1f)
        val plotHeight = (size.height - verticalPadding * 2).coerceAtLeast(1f)
        val pts = values.mapIndexed { i, v ->
            androidx.compose.ui.geometry.Offset(
                horizontalPadding + plotWidth * i / (values.size - 1),
                verticalPadding + plotHeight - ((v - min) / range * plotHeight)
            )
        }
        for (i in 0 until pts.lastIndex) {
            drawLine(Green, pts[i], pts[i + 1], strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
        }
        pts.forEach { drawCircle(Green, 1.1.dp.toPx(), it) }
    }
}

private suspend fun migrateLegacySessions(context: Context, dao: WorkoutDao) {
    val raw = context.getSharedPreferences("mygym", Context.MODE_PRIVATE).getString("sessions", "[]") ?: "[]"
    val sessions = runCatching { JSONArray(raw) }.getOrNull() ?: return
    val exercises = dao.observeExercises().first()
    val byName = exercises.associateBy { it.name }
    val dateParser = SimpleDateFormat("d MMMM yyyy", Locale("ru"))
    for (i in 0 until sessions.length()) {
        val session = sessions.optJSONObject(i) ?: continue
        val dateText = session.optString("date")
        val start = runCatching { dateParser.parse(dateText)?.time }.getOrNull() ?: System.currentTimeMillis()
        val workoutId = "legacy-" + UUID.randomUUID().toString()
        dao.upsertWorkout(WorkoutEntity(
            id = workoutId,
            startTime = start,
            sport = "Силовая",
            source = "legacy",
            isManual = true,
            activeSeconds = 0,
            durationSeconds = 0,
            notes = "Перенесено из предыдущей версии My Gym"
        ))
        val entries = session.optJSONArray("entries") ?: continue
        val newSets = mutableListOf<ExerciseSetEntity>()
        var position = 0
        for (j in 0 until entries.length()) {
            val exercise = entries.optJSONObject(j) ?: continue
            val exerciseId = byName[exercise.optString("name")]?.id ?: continue
            val oldSets = exercise.optJSONArray("sets") ?: continue
            for (k in 0 until oldSets.length()) {
                val set = oldSets.optJSONObject(k) ?: continue
                val weight = set.optString("kg").replace(',', '.').toDoubleOrNull()
                val reps = set.optString("reps").toIntOrNull()
                newSets += ExerciseSetEntity(
                    workoutId = workoutId,
                    exerciseId = exerciseId,
                    position = position++,
                    kind = "Основной",
                    weightKg = weight,
                    reps = reps
                )
            }
        }
        if (newSets.isNotEmpty()) dao.upsertExerciseSets(newSets)
    }
}

private fun exportStatisticsImage(context: Context, workouts: List<WorkoutEntity>, month: YearMonth) {
    try {
        val zone = ZoneId.systemDefault()
        val selected = workouts.filter { YearMonth.from(Instant.ofEpochMilli(it.startTime).atZone(zone)) == month }
        val width = 1080
        val margin = 56f
        val cardLeft = 36f
        val cardRight = width - 36f
        val cardHeight = 330f
        val gap = 26f
        val calendarHeight = 820f
        val height = (190 + calendarHeight + gap + (cardHeight + gap) * 4 + 80).toInt()
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = NativeCanvas(bitmap)
        canvas.drawColor(android.graphics.Color.rgb(240, 242, 237))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val ink = android.graphics.Color.rgb(37, 42, 39)
        val muted = android.graphics.Color.rgb(115, 122, 115)
        val panel = android.graphics.Color.rgb(250, 251, 248)
        val palette = intArrayOf(android.graphics.Color.rgb(128,190,255), android.graphics.Color.rgb(114,184,138), android.graphics.Color.rgb(232,201,109), android.graphics.Color.rgb(146,118,168), android.graphics.Color.rgb(228,154,157))
        fun drawText(value: String, x: Float, y: Float, size: Float, color: Int = ink, bold: Boolean = false) {
            paint.color = color; paint.textSize = size
            paint.typeface = android.graphics.Typeface.create("sans-serif", if (bold) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
            paint.style = Paint.Style.FILL
            canvas.drawText(value, x, y, paint)
        }
        fun drawCard(top: Float, bottom: Float) {
            paint.color = panel; paint.style = Paint.Style.FILL
            canvas.drawRoundRect(RectF(cardLeft, top, cardRight, bottom), 28f, 28f, paint)
        }
        val title = month.format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale("ru"))).replaceFirstChar { it.uppercase(Locale("ru")) }
        drawText("MY GYM  ·  СТАТИСТИКА", margin, 72f, 30f, android.graphics.Color.rgb(114,184,138), true)
        drawText(title, margin, 145f, 54f, ink, true)
        val activeByDay = workouts.filter { it.activeSeconds > 0 }.groupBy { Instant.ofEpochMilli(it.startTime).atZone(zone).toLocalDate() }.mapValues { entry -> entry.value.sumOf { it.activeSeconds } }
        val minutes = selected.sumOf { it.activeSeconds } / 60
        val calendarTop = 190f
        drawCard(calendarTop, calendarTop + calendarHeight)
        drawText("Активность", 72f, 252f, 34f, ink, true)
        drawText((minutes / 60).toString() + " ч " + (minutes % 60).toString() + " мин · " + selected.size + " тренировок", 72f, 316f, 37f, android.graphics.Color.rgb(114,184,138), true)
        val cell = 122f; val cellGap = 8f; val gridY = 374f
        listOf("Пн","Вт","Ср","Чт","Пт","Сб","Вс").forEachIndexed { index, label -> drawText(label, 72f + index * (cell + cellGap), gridY, 22f, muted) }
        val offset = (month.atDay(1).dayOfWeek.value + 6) % 7
        val maxSeconds = (1..month.lengthOfMonth()).map { activeByDay[month.atDay(it)] ?: 0L }.maxOrNull()?.coerceAtLeast(1L) ?: 1L
        for (day in 1..month.lengthOfMonth()) {
            val index = offset + day - 1; val x = 72f + (index % 7) * (cell + cellGap); val y = gridY + 28f + (index / 7) * 126f
            val seconds = activeByDay[month.atDay(day)] ?: 0L
            val level = if (seconds == 0L) 0 else (1 + (seconds.toDouble() / maxSeconds * 3).toInt()).coerceIn(1,4)
            val shades = intArrayOf(android.graphics.Color.rgb(232,233,226), android.graphics.Color.rgb(211,232,248), android.graphics.Color.rgb(169,211,242), android.graphics.Color.rgb(125,181,225), android.graphics.Color.rgb(70,145,205))
            paint.color = shades[level]; canvas.drawRoundRect(RectF(x,y,x+cell,y+cell),12f,12f,paint)
            drawText(day.toString(), x + 49f, y + 74f, 27f, if (level >= 3) android.graphics.Color.WHITE else ink, true)
        }
        val timeBySport = sports.map { sport -> sport to selected.filter { it.sport == sport }.sumOf { it.activeSeconds.toLong() } }.filter { it.second > 0L }
        val heartRate = sports.mapNotNull { sport -> val list = selected.filter { it.sport == sport && it.avgHeartRate != null && it.activeSeconds > 0 }; if (list.isEmpty()) null else sport to (list.sumOf { it.avgHeartRate!!.toLong() * it.activeSeconds } / list.sumOf { it.activeSeconds }) }
        val rpe = sports.mapNotNull { sport -> val list = selected.filter { it.sport == sport && it.rpe != null }; val load = list.sumOf { (it.activeSeconds / 60L) * (it.rpe ?: 0) }; if (load <= 0L) null else sport to load }
        val counts = sports.map { sport -> sport to selected.count { it.sport == sport }.toLong() }.filter { it.second > 0L }
        val charts = listOf(Triple("Распределение времени по видам спорта", timeBySport.map { it.first to it.second }, "time"), Triple("Средний пульс по видам спорта", heartRate, "hr"), Triple("Распределение нагрузки · RPE", rpe, "rpe"), Triple("Распределение тренировок по видам спорта", counts, "count"))
        var top = calendarTop + calendarHeight + gap
        charts.forEach { (chartTitle, values, kind) ->
            drawCard(top, top + cardHeight)
            drawText(chartTitle, 72f, top + 58f, 30f, ink, true)
            if (values.isEmpty()) drawText("Нет данных за этот месяц", 72f, top + 140f, 26f, muted)
            else {
                val total = values.sumOf { it.second }.toFloat().coerceAtLeast(1f)
                // Keep the donut fully inside its card; legend occupies the right side.
                val bounds = RectF(92f, top + 104f, 292f, top + 304f)
                var angle = -90f
                values.forEach { (sport, value) ->
                    val sweep = value.toFloat() / total * 360f
                    paint.color = palette[sports.indexOf(sport).coerceAtLeast(0)]; paint.style = Paint.Style.STROKE; paint.strokeWidth = 30f
                    canvas.drawArc(bounds, angle, sweep, false, paint); angle += sweep
                }
                paint.style = Paint.Style.FILL
                values.forEachIndexed { index, pair ->
                    val y = top + 126f + index * 43f
                    paint.color = palette[sports.indexOf(pair.first).coerceAtLeast(0)]; canvas.drawCircle(430f, y - 8f, 9f, paint)
                    drawText(pair.first, 455f, y, 24f, ink)
                    val label = when (kind) { "time" -> (pair.second / 3600).toString() + "ч " + (pair.second % 3600 / 60) + "м"; "hr" -> pair.second.toString() + " уд/мин"; "rpe" -> pair.second.toString() + " ед."; else -> pair.second.toString() + " тр." }
                    drawText(label, 760f, y, 23f, muted)
                }
            }
            top += cardHeight + gap
        }
        val values = android.content.ContentValues().apply { put(MediaStore.Images.Media.DISPLAY_NAME, "MyGym-statistics-" + month + ".png"); put(MediaStore.Images.Media.MIME_TYPE, "image/png"); put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/My Gym") }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: error("Не удалось сохранить изображение")
        context.contentResolver.openOutputStream(uri)?.use { stream -> if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) error("Ошибка записи PNG") }
        bitmap.recycle()
        val shareIntent = Intent(Intent.ACTION_SEND).apply { type = "image/png"; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        context.startActivity(Intent.createChooser(shareIntent, "Поделиться статистикой"))
    } catch (error: Exception) {
        android.widget.Toast.makeText(context, "Не удалось экспортировать статистику: " + (error.message ?: "ошибка"), android.widget.Toast.LENGTH_LONG).show()
    }
}
