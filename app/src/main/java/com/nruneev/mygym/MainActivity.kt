package com.nruneev.mygym

import android.content.Context
import android.content.Intent
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas as NativeCanvas
import android.graphics.Paint
import android.graphics.RectF
import android.provider.MediaStore
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.database.sqlite.SQLiteDatabase
import android.os.Process
import android.os.Build
import android.Manifest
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CalendarMonth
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
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.io.File
import java.time.LocalDate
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

private const val FTP_NOTIFICATION_CHANNEL = "ftp_estimates"
private fun postFtpEstimateNotification(context: Context, watts: Int) {
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) manager.createNotificationChannel(NotificationChannel(FTP_NOTIFICATION_CHANNEL, "Оценки FTP", NotificationManager.IMPORTANCE_DEFAULT))
    val intent = Intent(context, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP }
    val pending = PendingIntent.getActivity(context, 7102, intent, PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0)
    val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Notification.Builder(context, FTP_NOTIFICATION_CHANNEL) else Notification.Builder(context)
    manager.notify(7102, builder.setSmallIcon(R.mipmap.ic_launcher).setContentTitle("Новая оценка FTP").setContentText("Rigeqy рассчитала FTP: $watts Вт. Открой велоаналитику, чтобы проверить и подтвердить значение.").setContentIntent(pending).setAutoCancel(true).build())
}

private var Bg by mutableStateOf(Color(0xFFF0F2ED))
private var Panel by mutableStateOf(Color(0xFFFAFBF8))
private var Green by mutableStateOf(Color(0xFF72B88A))
private var AccentRed by mutableStateOf(Color(0xFFE45D62))
private var AccentYellow by mutableStateOf(Color(0xFFE8C96D))
private var AccentPurple by mutableStateOf(Color(0xFF9276A8))
private var AccentBlue by mutableStateOf(Color(0xFF80BEFF))
private var Muted by mutableStateOf(Color(0xFF737A73))
private var Ink by mutableStateOf(Color(0xFF252A27))

private enum class ThemeMode(val title: String) {
    LIGHT("Светлая"), DARK("Тёмная"), SYSTEM("Системная");
    companion object {
        fun load(context: Context): ThemeMode =
            entries.firstOrNull { it.name == context.getSharedPreferences("settings", Context.MODE_PRIVATE).getString("theme_mode", "SYSTEM") } ?: SYSTEM
    }
}

private fun applyPalette(dark: Boolean) {
    Bg = if (dark) Color(0xFF101412) else Color(0xFFF0F2ED)
    Panel = if (dark) Color(0xFF1B211E) else Color(0xFFFAFBF8)
    Green = if (dark) Color(0xFF83D6A0) else Color(0xFF72B88A)
    AccentRed = if (dark) Color(0xFFFF858A) else Color(0xFFE45D62)
    AccentYellow = if (dark) Color(0xFFF2D47B) else Color(0xFFE8C96D)
    AccentPurple = if (dark) Color(0xFFB69AD0) else Color(0xFF9276A8)
    AccentBlue = if (dark) Color(0xFF8FC7FF) else Color(0xFF80BEFF)
    Muted = if (dark) Color(0xFFA0AAA3) else Color(0xFF737A73)
    Ink = if (dark) Color(0xFFE7EDE8) else Color(0xFF252A27)
}
private val sports = listOf("Велосипед", "Бег", "Плавание", "Силовая", "Другое")
private val SportColors = listOf(
    Color(0xFF80BEFF), Color(0xFF72B88A), Color(0xFFE8C96D),
    Color(0xFF9276A8), Color(0xFFE49A9D)
)
private fun sportColor(sport: String): Color =
    SportColors[sports.indexOf(sport).takeIf { it >= 0 } ?: 0]
private fun activityShade(index: Int): Color =
    AccentBlue.copy(alpha = (1f - index * 0.13f).coerceIn(0.38f, 1f))

private val metricOptions = listOf("Вес" to "кг", "Рост" to "см", "Возраст" to "лет", "Процент жира" to "%", "Мышечная масса" to "кг", "Максимальный пульс" to "уд/мин", "FTP" to "Вт", "Размер ноги" to "EU")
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
    private val crashReportFile by lazy { File(filesDir, "last-crash.txt") }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        installCrashReporter()
        val previousCrash = runCatching { crashReportFile.takeIf { it.exists() }?.readText() }.getOrNull()
        setContent {
            if (previousCrash != null) {
                CrashReportScreen(
                    report = previousCrash,
                    onShare = {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "Rigeqy — отчёт о сбое")
                            putExtra(Intent.EXTRA_TEXT, previousCrash)
                        }
                        startActivity(Intent.createChooser(send, "Отправить отчёт"))
                    },
                    onContinue = {
                        crashReportFile.delete()
                        recreate()
                    }
                )
            } else {
                MyGymApp()
            }
        }
    }

    private fun installCrashReporter() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                crashReportFile.writeText(buildString {
                    appendLine("Rigeqy crash report")
                    appendLine("Time: ${java.time.Instant.now()}")
                    appendLine("Thread: ${thread.name}")
                    appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
                    appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
                    appendLine()
                    appendLine(error.stackTraceToString())
                })
            }
            previous?.uncaughtException(thread, error)
        }
    }

    override fun onStart() {
        super.onStart()
        if (CorosAuthManager.isConnected(this)) {
            CorosSyncWorker.syncOnAppOpen(this)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

}

@Composable
private fun CrashReportScreen(report: String, onShare: () -> Unit, onContinue: () -> Unit) {
    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = Bg) {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Обнаружен предыдущий сбой", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                Text(
                    "Rigeqy сохранил технический отчёт. Отправь его разработчику — по нему можно определить причину вылета.",
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(20.dp))
                Button(onClick = onShare, modifier = Modifier.fillMaxWidth()) { Text("Отправить отчёт") }
                OutlinedButton(onClick = onContinue, modifier = Modifier.fillMaxWidth()) { Text("Продолжить запуск") }
                Spacer(Modifier.height(8.dp))
                Text("Отчёт сохранён локально до продолжения запуска.", style = MaterialTheme.typography.bodySmall, color = Muted)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MyGymApp() {
    val context = LocalContext.current
    val db = remember { AppDatabase.get(context) }
    val dao = remember { db.workoutDao() }
    val calendarDao = remember { db.calendarDao() }
    val calendarEvents by calendarDao.observeEvents().collectAsState(initial = emptyList())
    val workouts by dao.observeWorkouts().collectAsState(initial = emptyList())
    LaunchedEffect(calendarEvents, workouts) {
        val unlinkedEvents = calendarEvents.filter {
            it.type == "TRAINING" && it.status == "PLANNED" && it.linkedWorkoutId == null
        }
        val linkedWorkoutIds = calendarEvents.mapNotNull { it.linkedWorkoutId }.toSet()
        val availableWorkouts = workouts.filter { it.id !in linkedWorkoutIds }
        val availableEvents = unlinkedEvents.toMutableList()
        val available = availableWorkouts.toMutableList()

        // Link only mutually-best, high-confidence matches. Ambiguous matches are
        // deliberately left for explicit confirmation in WorkoutDetails.
        for (event in unlinkedEvents) {
            if (event !in availableEvents) continue
            val ranked = available.mapNotNull { workout ->
                CalendarMatching.score(event, workout)?.let { workout to it }
            }.sortedByDescending { it.second }
            val best = ranked.firstOrNull() ?: continue
            val secondScore = ranked.getOrNull(1)?.second
            if (best.second < CalendarMatching.AUTO_MATCH_THRESHOLD) continue
            if (secondScore != null && best.second - secondScore < CalendarMatching.AMBIGUITY_MARGIN) continue

            val reverseRanked = availableEvents.mapNotNull { candidate ->
                CalendarMatching.score(candidate, best.first)?.let { candidate to it }
            }.sortedByDescending { it.second }
            val reverseBest = reverseRanked.firstOrNull() ?: continue
            val reverseSecond = reverseRanked.getOrNull(1)?.second
            if (reverseBest.first.id != event.id) continue
            if (reverseBest.second < CalendarMatching.AUTO_MATCH_THRESHOLD) continue
            if (reverseSecond != null && reverseBest.second - reverseSecond < CalendarMatching.AMBIGUITY_MARGIN) continue

            calendarDao.upsertEvent(event.copy(status = "COMPLETED", linkedWorkoutId = best.first.id))
            available.removeAll { it.id == best.first.id }
            availableEvents.removeAll { it.id == event.id }
        }
    }
    val exercises by dao.observeExercises().collectAsState(initial = emptyList())
    val metrics by dao.observeMetrics().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var displayUnits by remember { mutableStateOf(DisplayUnits.load(context)) }
    var themeMode by remember { mutableStateOf(ThemeMode.load(context)) }
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (themeMode) { ThemeMode.LIGHT -> false; ThemeMode.DARK -> true; ThemeMode.SYSTEM -> systemDark }
    SideEffect { applyPalette(darkTheme) }
    var tab by remember { mutableIntStateOf(0) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var analyticsPage by remember { mutableIntStateOf(0) }
    var progressMonth by remember { mutableStateOf(YearMonth.now()) }
    var loadMonth by remember { mutableStateOf(YearMonth.now()) }
    var bikeMonth by remember { mutableStateOf(YearMonth.now()) }
    var runMonth by remember { mutableStateOf(YearMonth.now()) }
    var selectedWorkout by remember { mutableStateOf<String?>(null) }
    var showWorkoutDeleteConfirm by remember { mutableStateOf(false) }
    var showAddWorkout by remember { mutableStateOf(false) }
    var showAddExercise by remember { mutableStateOf(false) }
    var showMetric by remember { mutableStateOf(false) }
    var selectedMonth by remember { mutableStateOf(YearMonth.now()) }
    var calendarMonth by remember { mutableStateOf(YearMonth.now()) }
    var calendarSelectedDate by remember { mutableStateOf(LocalDate.now()) }
    var filterSport by remember { mutableStateOf("Все") }
    var message by remember { mutableStateOf<String?>(null) }
    var corosConnected by remember { mutableStateOf(CorosAuthManager.isConnected(context)) }
    var corosLoginLoading by remember { mutableStateOf(false) }
    var corosSyncing by remember { mutableStateOf(false) }
    var corosMetricsSyncing by remember { mutableStateOf(false) }
    var lastMetricsSync by remember { mutableStateOf(context.getSharedPreferences("coros_metrics", Context.MODE_PRIVATE).getLong("last_sync", 0L)) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val prefs = context.getSharedPreferences("ftp_notifications", Context.MODE_PRIVATE)
        val watts = prefs.getInt("pending_watts", 0)
        if (granted && watts > 0) postFtpEstimateNotification(context, watts)
        prefs.edit().remove("pending_watts").apply()
    }
    var selectedMetric by remember { mutableStateOf("Длительность") }

    val sampleMonth = when {
        tab == 0 && analyticsPage == 3 -> bikeMonth
        tab == 0 && analyticsPage == 4 -> runMonth
        else -> YearMonth.now()
    }
    val sampleRangeStart = sampleMonth.atDay(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val sampleRangeEnd = sampleMonth.plusMonths(1).atDay(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val allWorkoutSamples by dao.observeSamplesBetween(sampleRangeStart, sampleRangeEnd)
        .collectAsState(initial = emptyList())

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

                // Validate the restored database before touching the current one.
                val validationDb = SQLiteDatabase.openDatabase(temp.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
                try {
                    validationDb.rawQuery("PRAGMA integrity_check", null).use { cursor ->
                        require(cursor.moveToFirst() && cursor.getString(0) == "ok") {
                            "Резервная копия содержит повреждённую базу данных"
                        }
                    }
                    val restoredVersion = validationDb.version
                    require(restoredVersion in 1..4) {
                        "Неподдерживаемая версия базы данных: $restoredVersion"
                    }
                } finally {
                    validationDb.close()
                }

                // Close Room, replace the database and restart the process. The old
                // Compose DAO/Flow instances must never be used after replacement.
                AppDatabase.closeInstance()
                val databaseFile = context.getDatabasePath("mygym.db")
                File(databaseFile.path + "-wal").delete()
                File(databaseFile.path + "-shm").delete()
                temp.copyTo(databaseFile, overwrite = true)

                message = "Копия восстановлена. Перезапускаю Rigeqy…"
                delay(500)
                val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
                    ?: error("Не удалось перезапустить Rigeqy")
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                context.startActivity(launchIntent)
                Process.killProcess(Process.myPid())
            }.onFailure { message = "Не удалось восстановить копию: ${it.message}" }
        }
    }

    LaunchedEffect(corosConnected) {
        if (corosConnected) {
            CorosSyncWorker.schedule(context)
        } else {
            CorosSyncWorker.cancel(context)
        }
    }

    // WorkManager выполняет синхронизацию в фоне. Обновляем метку времени,
    // пока открыт профиль, когда worker завершит запись в SharedPreferences.
    LaunchedEffect(tab, corosConnected) {
        if (tab == 4 && corosConnected) {
            while (true) {
                val stored = context.getSharedPreferences("coros_metrics", Context.MODE_PRIVATE)
                    .getLong("last_sync", 0L)
                if (stored != lastMetricsSync) lastMetricsSync = stored
                delay(1_000)
            }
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
            showMoreMenu -> showMoreMenu = false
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
        colorScheme = if (darkTheme) darkColorScheme(
            background = Bg, surface = Panel, primary = AccentBlue, onPrimary = Color(0xFF10202B),
            onBackground = Ink, onSurface = Ink, secondary = AccentPurple,
            tertiary = AccentBlue, error = AccentRed, outline = Muted
        ) else lightColorScheme(
            background = Bg, surface = Panel, primary = AccentBlue, onPrimary = Color.White,
            onBackground = Ink, onSurface = Ink, secondary = AccentPurple,
            tertiary = AccentBlue, error = AccentRed, outline = AccentBlue
        ),
        typography = gymTypography
    ) {
        CompositionLocalProvider(LocalDisplayUnits provides displayUnits) {
        Scaffold(
            containerColor = Bg,
            bottomBar = {
                NavigationBar(containerColor = Panel, contentColor = Ink) {
                    NavigationBarItem(selected = tab == 0, onClick = { tab = 0; selectedWorkout = null }, icon = { Icon(Icons.Default.Analytics, null) }, label = { Text("Аналитика") })
                    NavigationBarItem(selected = tab == 1, onClick = { tab = 1; selectedWorkout = null }, icon = { Icon(Icons.Default.History, null) }, label = { Text("Тренировки") })
                    NavigationBarItem(selected = tab == 2, onClick = { tab = 2; selectedWorkout = null }, icon = { Icon(Icons.Default.CalendarMonth, null) }, label = { Text("Календарь") })
                    NavigationBarItem(selected = showMoreMenu || tab >= 3, onClick = { showMoreMenu = true }, icon = { Icon(Icons.Default.MoreHoriz, null) }, label = { Text("Ещё") })
                }
            }
        ) { padding ->
            Column(Modifier.fillMaxSize().padding(padding)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("RIGEQY", color = AccentRed, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        Text(
                            if (selectedWorkout != null) "Тренировка" else listOf("Аналитика", "Тренировки", "Календарь", "Упражнения", "Профиль", "Настройки")[tab],
                            style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold
                        )
                    }
                    if (tab == 0 && selectedWorkout == null) {
                        if (analyticsPage == 0 || analyticsPage == 1) IconButton(onClick = {
                            if (analyticsPage == 0) exportStatisticsImage(context, workouts, selectedMonth)
                            else exportProgressImage(context, workouts, progressMonth, displayUnits)
                        }) {
                            Icon(Icons.Default.Share, contentDescription = if (analyticsPage == 0) "Экспорт статистики" else "Экспорт прогресса")
                        }
                    }
                    if (tab == 4) {
                        IconButton(onClick = { showMetric = true }) { Icon(Icons.Default.Add, contentDescription = "Добавить показатель", tint = AccentBlue) }
                    }
                    if (tab == 4 && corosConnected) {
                        IconButton(onClick = {
                            if (!corosMetricsSyncing) scope.launch {
                                corosMetricsSyncing = true
                                try {
                                    val result = CorosMetricsSync.sync(context, dao)
                                    lastMetricsSync = result.syncedAt
                                    context.getSharedPreferences("coros_metrics", Context.MODE_PRIVATE).edit().putLong("last_sync", result.syncedAt).apply()
                                    message = buildString {
                                        append("Синхронизация завершена.\nПолучено показателей: ").append(result.saved)
                                        if (result.errors.isNotEmpty()) append("\n\nОшибки:\n").append(result.errors.joinToString("\n"))
                                    }
                                } catch (e: Exception) {
                                    message = "Не удалось синхронизировать COROS: ${e.message ?: e.javaClass.simpleName}"
                                } finally { corosMetricsSyncing = false }
                            }
                        }, enabled = !corosMetricsSyncing) {
                            if (corosMetricsSyncing) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                            else Icon(Icons.Default.Refresh, contentDescription = "Синхронизировать физические показатели", tint = AccentBlue)
                        }
                    }
                    if (tab == 1 && selectedWorkout == null && corosConnected) {
                        IconButton(onClick = {
                            if (!corosSyncing) scope.launch {
                                corosSyncing = true
                                runCatching { CorosSyncManager.syncLastMonth(context, dao) }
                                    .onSuccess { result ->
                                        message = "COROS: добавлено ${result.imported}, уже было ${result.alreadyPresent}" +
                                            (if (result.unavailable > 0) ", недоступно FIT: ${result.unavailable}" else "") +
                                            "\n\nДИАГНОСТИКА\n${result.diagnostics}"
                                    }
                                    .onFailure { message = "Ошибка синхронизации COROS: ${it.message}" }
                                corosSyncing = false
                            }
                        }, enabled = !corosSyncing) {
                            if (corosSyncing) CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                            else Icon(Icons.Default.Refresh, contentDescription = "Синхронизировать COROS за месяц")
                        }
                    }
                    if (tab == 3) IconButton(onClick = { showAddExercise = true }) { Icon(Icons.Default.Add, "Добавить упражнение") }
                    if (selectedWorkout != null) IconButton(onClick = { showWorkoutDeleteConfirm = true }) { Icon(Icons.Default.Delete, "Удалить тренировку", tint = AccentRed) }
                }
                when {
                    selectedWorkout != null -> {
                        val workout = workouts.firstOrNull { it.id == selectedWorkout }
                        if (workout != null) WorkoutDetails(
                            workout = workout,
                            dao = dao,
                            calendarEvents = calendarEvents,
                            onLinkPlan = { event -> scope.launch { calendarDao.upsertEvent(event.copy(status = "COMPLETED", linkedWorkoutId = workout.id)); message = "План связан с тренировкой" } },
                            onUnlinkPlan = { event -> scope.launch { calendarDao.upsertEvent(event.copy(status = "UNLINKED", linkedWorkoutId = null)); message = "Связь с планом удалена" } },
                            showDeleteConfirm = showWorkoutDeleteConfirm,
                            onDeleteConfirmChange = { showWorkoutDeleteConfirm = it },
                            onMessage = { message = it },
                            onBack = { selectedWorkout = null },
                            onDeleted = {
                                scope.launch {
                                    calendarEvents.firstOrNull { it.linkedWorkoutId == workout.id }?.let { linked ->
                                        calendarDao.upsertEvent(linked.copy(status = "UNLINKED", linkedWorkoutId = null))
                                    }
                                }
                                selectedWorkout = null
                                showWorkoutDeleteConfirm = false
                            }
                        )
                    }
                    tab == 0 -> {
                        Column(Modifier.fillMaxSize()) {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp)
                                    .background(Panel, RoundedCornerShape(24.dp))
                                    .horizontalScroll(rememberScrollState()).padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                listOf("Статистика", "Прогресс", "Нагрузка", "Велосипед", "Бег").forEachIndexed { index, label ->
                                    Box(
                                        Modifier.widthIn(min = 104.dp).background(
                                            if (analyticsPage == index) AccentPurple.copy(alpha = 0.22f) else Color.Transparent,
                                            RoundedCornerShape(20.dp)
                                        ).clickable { analyticsPage = index }.padding(horizontal = 14.dp, vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) { Text(label, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false) }
                                }
                            }
                            when (analyticsPage) {
                                0 -> StatisticsScreen(workouts, dao, selectedMonth, darkTheme, { selectedMonth = selectedMonth.minusMonths(1) }, { selectedMonth = selectedMonth.plusMonths(1) })
                                1 -> MonthlyProgressScreen(workouts, progressMonth, { progressMonth = progressMonth.minusMonths(1) }, { progressMonth = progressMonth.plusMonths(1) })
                                2 -> TrainingLoadScreen(workouts, loadMonth, { loadMonth = loadMonth.minusMonths(1) }, { loadMonth = loadMonth.plusMonths(1) })
                                3 -> BikeAnalyticsScreen(workouts, allWorkoutSamples, metrics, bikeMonth, { bikeMonth = bikeMonth.minusMonths(1) }, { bikeMonth = bikeMonth.plusMonths(1) }, { value, at -> scope.launch { dao.upsertMetric(ProfileMetricEntity(metricKey = "FTP", value = value, unit = "Вт", effectiveAt = at, source = "MANUAL", sourceKey = "bike-analytics-" + at + "-" + UUID.randomUUID().toString())); message = "FTP " + value.toInt() + " Вт сохранён в профиле" } }, { value, _ ->
                                    val prefs = context.getSharedPreferences("ftp_notifications", Context.MODE_PRIVATE)
                                    if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                                        prefs.edit().putInt("pending_watts", value.toInt()).apply()
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else postFtpEstimateNotification(context, value.toInt())
                                })
                                4 -> RunAnalyticsScreen(workouts, allWorkoutSamples, runMonth, { runMonth = runMonth.minusMonths(1) }, { runMonth = runMonth.plusMonths(1) })
                            }
                        }
                    }
                    tab == 1 -> WorkoutsScreen(workouts, filterSport, { filterSport = it }, onOpen = { selectedWorkout = it }, onImport = { importLauncher.launch(arrayOf("application/octet-stream", "application/vnd.ant.fit", "*/*")) }, onAdd = { showAddWorkout = true })
                    tab == 2 -> CalendarScreen(
                        events = calendarEvents,
                        workouts = workouts,
                        metrics = metrics,
                        trainingLoad = remember(workouts) { calculateOverallTrainingLoad(workouts) },
                        onSave = { event -> scope.launch { calendarDao.upsertEvent(event); message = "Событие календаря сохранено" } },
                        onDelete = { id -> scope.launch { calendarDao.deleteEvent(id); message = "Событие удалено" } },
                        onOpenWorkout = { workoutId -> selectedWorkout = workoutId },
                        month = calendarMonth,
                        onMonthChange = { calendarMonth = it },
                        selectedDate = calendarSelectedDate,
                        onSelectedDateChange = { calendarSelectedDate = it }
                    )
                    tab == 3 -> ExercisesScreen(exercises, workouts, onAdd = { showAddExercise = true })
                    tab == 4 -> ProfileScreen(
                        metrics = metrics,
                        corosConnected = corosConnected,
                        syncing = corosMetricsSyncing,
                        lastSync = lastMetricsSync,
                        onAdd = { showMetric = true },
                        onGenderChange = { genderValue ->
                            scope.launch {
                                dao.upsertMetric(ProfileMetricEntity(metricKey = "Пол", value = genderValue, unit = "profile", effectiveAt = System.currentTimeMillis(), source = "MANUAL", sourceKey = "profile_gender"))
                            }
                        }
                    )
                    tab == 5 -> SettingsScreen(
                        units = displayUnits,
                        themeMode = themeMode,
                        onThemeModeChange = { updated ->
                            themeMode = updated
                            context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putString("theme_mode", updated.name).apply()
                        },
                        onUnitsChange = { updated ->
                            displayUnits = updated
                            context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit()
                                .putString("distance", updated.distance).putString("weight", updated.weight).putString("pool", updated.pool).apply()
                        },
                        onBackup = { backupLauncher.launch("mygym-backup-${System.currentTimeMillis()}.zip") },
                        onRestore = { restoreLauncher.launch(arrayOf("application/zip", "application/octet-stream")) },
                        corosConnected = corosConnected,
                        corosLoginLoading = corosLoginLoading,
                        onConnectCoros = {
                            if (!corosLoginLoading) scope.launch {
                                corosLoginLoading = true
                                try {
                                    runCatching {
                                        val auth = CorosAuthManager.startLogin(context)
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(auth.authorizationUrl)))
                                        CorosAuthManager.finishLogin(context)
                                        corosConnected = true
                                        if (Build.VERSION.SDK_INT >= 33) notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        message = "Аккаунт COROS успешно подключён"
                                    }.onFailure { message = "Не удалось подключить COROS: ${it.message}" }
                                } finally {
                                    corosLoginLoading = false
                                }
                            }
                        },
                        onDisconnectCoros = { CorosSyncWorker.cancel(context); CorosAuthManager.disconnect(context); corosConnected = false }
                     )
                }
            }
        }
    }

    if (showMoreMenu) {
        ModalBottomSheet(
            onDismissRequest = { showMoreMenu = false },
            containerColor = Panel,
            contentColor = Ink,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text("Дополнительные разделы", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 8.dp, bottom = 8.dp))
                ListItem(
                    headlineContent = { Text("Упражнения") },
                    leadingContent = { Icon(Icons.Default.FitnessCenter, null) },
                    modifier = Modifier.clickable { tab = 3; selectedWorkout = null; showMoreMenu = false },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                )
                ListItem(
                    headlineContent = { Text("Профиль") },
                    leadingContent = { Icon(Icons.Default.Person, null) },
                    modifier = Modifier.clickable { tab = 4; selectedWorkout = null; showMoreMenu = false },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                )
                ListItem(
                    headlineContent = { Text("Настройки") },
                    leadingContent = { Icon(Icons.Default.Settings, null) },
                    modifier = Modifier.clickable { tab = 5; selectedWorkout = null; showMoreMenu = false },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                )
                Spacer(Modifier.height(12.dp))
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
        scope.launch { dao.upsertMetric(ProfileMetricEntity(metricKey = key, value = value, unit = unit, effectiveAt = System.currentTimeMillis(), source = "MANUAL", sourceKey = UUID.randomUUID().toString())); showMetric = false }
    })
    message?.let { msg ->
        AlertDialog(onDismissRequest = { message = null }, title = { Text("Rigeqy") }, text = { Text(msg, modifier = Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) }, confirmButton = { TextButton(onClick = { message = null }) { Text("ОК") } })
    }
        }
}


@Composable
private fun CalendarPlaceholderScreen() {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(56.dp), tint = AccentBlue)
        Spacer(Modifier.height(16.dp))
        Text("Календарь", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text("Здесь появятся тренировочные планы и запланированные занятия.", color = Muted, textAlign = TextAlign.Center)
    }
}

@Composable
private fun MonthlyProgressScreen(
    workouts: List<WorkoutEntity>,
    currentMonth: YearMonth,
    previous: () -> Unit,
    next: () -> Unit
) {
    val zone = ZoneId.systemDefault()
    val previousMonth = currentMonth.minusMonths(1)
    val current = workouts.filter { YearMonth.from(Instant.ofEpochMilli(it.startTime).atZone(zone)) == currentMonth }
    val earlier = workouts.filter { YearMonth.from(Instant.ofEpochMilli(it.startTime).atZone(zone)) == previousMonth }
    val currentMinutes = current.sumOf { it.activeSeconds.coerceAtLeast(0) } / 60.0
    val previousMinutes = earlier.sumOf { it.activeSeconds.coerceAtLeast(0) } / 60.0
    val units = LocalDisplayUnits.current
    val currentHrRows = current.filter { it.avgHeartRate != null && it.activeSeconds > 0 }
    val previousHrRows = earlier.filter { it.avgHeartRate != null && it.activeSeconds > 0 }
    val currentHr = currentHrRows.takeIf { it.isNotEmpty() }?.let { rows -> rows.sumOf { it.avgHeartRate!!.toLong() * it.activeSeconds }.toDouble() / rows.sumOf { it.activeSeconds } }
    val previousHr = previousHrRows.takeIf { it.isNotEmpty() }?.let { rows -> rows.sumOf { it.avgHeartRate!!.toLong() * it.activeSeconds }.toDouble() / rows.sumOf { it.activeSeconds } }
    val currentRpe = current.mapNotNull { it.rpe }.takeIf { it.isNotEmpty() }?.average()
    val previousRpe = earlier.mapNotNull { it.rpe }.takeIf { it.isNotEmpty() }?.average()
    fun label(value: YearMonth) = value.format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale("ru"))).replaceFirstChar { it.uppercase(Locale("ru")) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = previous) { Icon(Icons.Default.ArrowBack, "Предыдущая пара месяцев") }
                        Text(label(currentMonth) + " — " + label(previousMonth), modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        IconButton(onClick = next, enabled = currentMonth < YearMonth.now()) { Icon(Icons.Default.ArrowForward, "Следующая пара месяцев") }
                    }
                    Text("Сравнение полных календарных месяцев", modifier = Modifier.align(Alignment.CenterHorizontally), color = Muted, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item { ProgressComparisonCard("Тренировки", current.size.toDouble(), earlier.size.toDouble(), "шт.") }
        item { ProgressComparisonCard("Активное время", currentMinutes, previousMinutes, "мин") }
        item { ProgressComparisonCard("Силовые тренировки", current.count { it.sport == "Силовая" }.toDouble(), earlier.count { it.sport == "Силовая" }.toDouble(), "шт.") }
        item {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("Активное время по видам спорта", fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(9.dp).background(AccentBlue, RoundedCornerShape(50))); Spacer(Modifier.width(5.dp)); Text(label(previousMonth).substringBefore(' '), color = Muted, style = MaterialTheme.typography.labelSmall) }
                        Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(9.dp).background(Green, RoundedCornerShape(50))); Spacer(Modifier.width(5.dp)); Text(label(currentMonth).substringBefore(' '), color = Muted, style = MaterialTheme.typography.labelSmall) }
                    }
                    val sportRows = listOf("Велосипед", "Бег", "Силовая", "Плавание")
                    val seconds = sportRows.map { sport ->
                        val now = current.filter { it.sport == sport }.sumOf { it.activeSeconds.coerceAtLeast(0) }
                        val before = earlier.filter { it.sport == sport }.sumOf { it.activeSeconds.coerceAtLeast(0) }
                        Triple(sport, before, now)
                    }
                    val maxSeconds = seconds.maxOfOrNull { maxOf(it.second, it.third) }?.coerceAtLeast(1L) ?: 1L
                    seconds.forEach { (sport, before, now) ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(sport, fontWeight = FontWeight.SemiBold)
                            listOf(before to AccentBlue, now to Green).forEach { (value, color) ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.weight(1f).height(9.dp).background(Bg, RoundedCornerShape(8.dp))) {
                                        Box(Modifier.fillMaxWidth((value.toFloat() / maxSeconds).coerceIn(0f,1f)).fillMaxHeight().background(color, RoundedCornerShape(8.dp)))
                                    }
                                    Text("  ${value / 3600} ч ${value % 3600 / 60} мин", modifier = Modifier.width(92.dp), color = Muted, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Дистанция по видам спорта", fontWeight = FontWeight.Bold)
                    listOf("Бег", "Велосипед", "Плавание").forEach { sport ->
                        val now = distanceValue(current.filter { it.sport == sport }.sumOf { it.distanceMeters ?: 0.0 }, sport, units)
                        val before = distanceValue(earlier.filter { it.sport == sport }.sumOf { it.distanceMeters ?: 0.0 }, sport, units)
                        ComparisonLine(sport, now, before, distanceUnit(sport, units))
                    }
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Интенсивность и нагрузка", fontWeight = FontWeight.Bold)
                    ComparisonLine("Средний пульс", currentHr, previousHr, "уд/мин")
                    ComparisonLine("Средний RPE", currentRpe, previousRpe, "/10")
                }
            }
        }
        item {
            val history = (5 downTo 0).map { currentMonth.minusMonths(it.toLong()) }
            val values = history.map { m -> workouts.filter { YearMonth.from(Instant.ofEpochMilli(it.startTime).atZone(zone)) == m }.sumOf { it.activeSeconds.coerceAtLeast(0) } / 3600f }
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Динамика активного времени", fontWeight = FontWeight.Bold)
                    SimpleLineChart(
                        values = values,
                        labels = history.map { it.format(DateTimeFormatter.ofPattern("LLL", Locale("ru"))).replaceFirstChar { c -> c.uppercase(Locale("ru")) } },
                        modifier = Modifier.fillMaxWidth().height(142.dp)
                    )
                }
            }
        }
    }
}


private fun calculateOverallTrainingLoad(
    workouts: List<WorkoutEntity>,
    zoneId: ZoneId = ZoneId.systemDefault(),
    today: java.time.LocalDate = java.time.LocalDate.now(zoneId)
): List<DailyCyclingLoad> {
    val sessions = workouts.mapNotNull { workout ->
        val duration = workout.activeSeconds.takeIf { it > 0L } ?: workout.durationSeconds
        if (duration > 0L) workout to duration else null
    }
    val byDate = sessions.groupBy {
        Instant.ofEpochMilli(it.first.startTime).atZone(zoneId).toLocalDate()
    }
    val firstScoredDate = sessions
        .filter { it.first.rpe != null }
        .minOfOrNull { Instant.ofEpochMilli(it.first.startTime).atZone(zoneId).toLocalDate() }
        ?: return emptyList()
    val lastDate = maxOf(today, byDate.keys.maxOrNull() ?: today)
    val result = ArrayList<DailyCyclingLoad>()
    var ctl = 0.0
    var atl = 0.0
    var date = firstScoredDate
    while (!date.isAfter(lastDate)) {
        val daySessions = byDate[date].orEmpty()
        val scored = daySessions.filter { it.first.rpe != null }
        val complete = daySessions.all { it.first.rpe != null }
        val dailyLoad = if (complete) {
            scored.sumOf { (workout, duration) -> duration / 60.0 * (workout.rpe ?: 0) }
        } else 0.0
        val tsbAtStart = ctl - atl
        if (complete) {
            ctl += (dailyLoad - ctl) / 42.0
            atl += (dailyLoad - atl) / 7.0
        }
        result += DailyCyclingLoad(
            date = date,
            tss = dailyLoad,
            ctl = ctl,
            atl = atl,
            tsb = tsbAtStart,
            isComplete = complete,
            workoutCount = daySessions.size,
            scoredWorkoutCount = scored.size
        )
        date = date.plusDays(1)
    }
    return result
}

@Composable
private fun TrainingLoadScreen(workouts: List<WorkoutEntity>, month: YearMonth, previous: () -> Unit, next: () -> Unit) {
    val zone = ZoneId.systemDefault()
    val sessions = workouts.filter { YearMonth.from(Instant.ofEpochMilli(it.startTime).atZone(zone)) == month && it.activeSeconds > 0 }
    val rated = sessions.filter { it.rpe != null }
    val activeSeconds = sessions.sumOf { it.activeSeconds }
    val ratedSeconds = rated.sumOf { it.activeSeconds }
    val srpe = rated.sumOf { it.activeSeconds / 60.0 * (it.rpe ?: 0) }
    val rpeCoverage = if (sessions.isEmpty()) 0.0 else rated.size * 100.0 / sessions.size
    val timeCoverage = if (activeSeconds == 0L) 0.0 else ratedSeconds * 100.0 / activeSeconds
    val history = (5 downTo 0).map { month.minusMonths(it.toLong()) }
    val historyValues = history.map { m ->
        workouts.filter { YearMonth.from(Instant.ofEpochMilli(it.startTime).atZone(zone)) == m && it.activeSeconds > 0 && it.rpe != null }
            .sumOf { it.activeSeconds / 60.0 * (it.rpe ?: 0) }
    }
    val rpeBins = listOf(1..2, 3..4, 5..6, 7..8, 9..10)
    val rpeCounts = rpeBins.map { bin -> rated.count { workout -> workout.rpe?.let { it in bin } == true }.toDouble() }
    val durationLabels = listOf("До 30 мин", "30–60 мин", "60–90 мин", "90–120 мин", "Более 120 мин")
    val durationCounts = listOf(
        sessions.count { it.activeSeconds < 1800 }.toDouble(),
        sessions.count { it.activeSeconds >= 1800 && it.activeSeconds < 3600 }.toDouble(),
        sessions.count { it.activeSeconds >= 3600 && it.activeSeconds < 5400 }.toDouble(),
        sessions.count { it.activeSeconds >= 5400 && it.activeSeconds < 7200 }.toDouble(),
        sessions.count { it.activeSeconds >= 7200 }.toDouble()
    )
    val overallLoad = remember(workouts, month) { calculateOverallTrainingLoad(workouts, zone) }
    val monthLoadDays = overallLoad.filter { YearMonth.from(it.date) == month }
    val latestOverallLoad = monthLoadDays.lastOrNull()
    val incompleteLoadDays = monthLoadDays.count { !it.isComplete }
    val title = month.format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale("ru"))).replaceFirstChar { it.uppercase(Locale("ru")) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = previous) { Icon(Icons.Default.ArrowBack, "Предыдущий месяц") }
                        Text(title, Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
                        IconButton(onClick = next, enabled = month < YearMonth.now()) { Icon(Icons.Default.ArrowForward, "Следующий месяц") }
                    }
                    if (month == YearMonth.now()) Text("Текущий месяц · данные на сегодня", color = Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.CenterHorizontally))
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Сводка за месяц", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        LoadMetric("Общая нагрузка", String.format(Locale.getDefault(), "%.0f", srpe), "баллов sRPE", Modifier.weight(1f))
                        LoadMetric("Тренировки", sessions.size.toString(), "с активным временем", Modifier.weight(1f))
                    }
                    HorizontalDivider(color = Muted.copy(alpha = 0.16f))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        LoadCoverageMetric("Заполнение RPE", rpeCoverage, "${rated.size} из ${sessions.size}", Modifier.weight(1f))
                        LoadCoverageMetric("Покрытие времени", timeCoverage, "${ratedSeconds / 3600} ч ${ratedSeconds % 3600 / 60} мин", Modifier.weight(1f))
                    }
                    Text("sRPE = минуты активности × RPE. Тренировки без оценки не включаются в сумму.", color = Muted, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Общая тренированность и усталость", fontWeight = FontWeight.Bold)
                    Text("Все виды спорта · нагрузка по sRPE · CTL 42 дня / ATL 7 дней", color = Muted, style = MaterialTheme.typography.bodySmall)
                    if (latestOverallLoad == null) {
                        Text("Недостаточно данных. Для расчёта нужна хотя бы одна тренировка с активным временем и оценкой RPE.", color = Muted, style = MaterialTheme.typography.bodySmall)
                    } else {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CyclingLoadSummaryMetric("Фитнес", String.format(Locale.getDefault(), "%.1f", latestOverallLoad.ctl), "CTL · 42 дня", AccentBlue, Modifier.weight(1f))
                            CyclingLoadSummaryMetric("Усталость", String.format(Locale.getDefault(), "%.1f", latestOverallLoad.atl), "ATL · 7 дней", AccentYellow, Modifier.weight(1f))
                            CyclingLoadSummaryMetric("Баланс", String.format(Locale.getDefault(), "%+.1f", latestOverallLoad.tsb), "TSB", Green, Modifier.weight(1f))
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Фитнес и усталость", fontWeight = FontWeight.SemiBold)
                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                CyclingLoadLegend(AccentBlue, "Фитнес")
                                CyclingLoadLegend(AccentYellow, "Усталость")
                            }
                            CyclingLoadChart(monthLoadDays, showTsb = false, modifier = Modifier.fillMaxWidth().height(150.dp))
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Баланс нагрузки", fontWeight = FontWeight.SemiBold)
                            CyclingLoadLegend(Green, "Баланс · TSB")
                            CyclingLoadChart(monthLoadDays, showTsb = true, modifier = Modifier.fillMaxWidth().height(130.dp))
                        }
                        Text("Общая нагрузка рассчитывается для всех видов спорта: минуты активности × RPE. Дни с тренировками без RPE не считаются отдыхом и не изменяют CTL/ATL.", color = Muted, style = MaterialTheme.typography.bodySmall)
                        if (incompleteLoadDays > 0) {
                            Text("Дней с неполными данными RPE: $incompleteLoadDays. Их нагрузка не учитывается до заполнения оценки.", color = AccentYellow, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Динамика нагрузки по месяцам", fontWeight = FontWeight.Bold)
                    Text("Суммарный sRPE · текущий месяц может быть неполным", color = Muted, style = MaterialTheme.typography.bodySmall)
                    LoadBarChart(history.map { it.format(DateTimeFormatter.ofPattern("LLL", Locale("ru"))) }, historyValues)
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Распределение тренировок по RPE", fontWeight = FontWeight.Bold)
                    Text("Количество тренировок с оценкой", color = Muted, style = MaterialTheme.typography.bodySmall)
                    LoadBarChart(rpeBins.map { "${it.first}–${it.last}" }, rpeCounts, " шт.")
                    if (rated.isEmpty()) Text("За этот месяц нет тренировок с оценкой RPE.", color = Muted, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Распределение тренировок по длительности", fontWeight = FontWeight.Bold)
                    Text("Все тренировки с активным временем, независимо от RPE", color = Muted, style = MaterialTheme.typography.bodySmall)
                    LoadBarChart(durationLabels, durationCounts, " шт.")
                    if (sessions.isEmpty()) Text("За этот месяц нет тренировок с активным временем.", color = Muted, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun LoadMetric(label: String, value: String, detail: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(label, color = Muted, style = MaterialTheme.typography.labelSmall)
        Text(value, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineSmall)
        Text(detail, color = Muted, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun LoadCoverageMetric(label: String, percent: Double, detail: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(label, color = Muted, style = MaterialTheme.typography.labelSmall)
        Text(String.format(Locale.getDefault(), "%.0f%%", percent), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineSmall)
        Box(Modifier.fillMaxWidth().height(7.dp).background(Bg, RoundedCornerShape(8.dp))) {
            Box(Modifier.fillMaxWidth((percent / 100.0).toFloat().coerceIn(0f, 1f)).fillMaxHeight().background(Green, RoundedCornerShape(8.dp)))
        }
        Text(detail, color = Muted, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun LoadBarChart(labels: List<String>, values: List<Double>, suffix: String = "") {
    val maxValue = (values.maxOrNull() ?: 0.0).coerceAtLeast(1.0)
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        labels.forEachIndexed { index, label ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(label, Modifier.widthIn(min = 70.dp, max = 112.dp), color = Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                Box(Modifier.weight(1f).height(11.dp).background(Bg, RoundedCornerShape(8.dp))) {
                    Box(Modifier.fillMaxWidth((values[index] / maxValue).toFloat().coerceIn(0f, 1f)).fillMaxHeight().background(AccentBlue, RoundedCornerShape(8.dp)))
                }
                Text(String.format(Locale.getDefault(), "%.0f", values[index]) + suffix, Modifier.widthIn(min = 30.dp), textAlign = TextAlign.End, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun ProgressComparisonCard(label: String, current: Double, previous: Double, unit: String) {
    val delta = current - previous
    val percent = if (previous > 0.0) delta / previous * 100.0 else null
    val color = when { delta > 0 -> Green; delta < 0 -> AccentRed; else -> Muted }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(label, color = Muted, style = MaterialTheme.typography.labelMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                Text(String.format(Locale.getDefault(), "%.1f", current) + " " + unit, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(
                    String.format(Locale.getDefault(), "%+.1f", delta) + " " + unit +
                        (percent?.let { " · " + String.format(Locale.getDefault(), "%+.0f%%", it) } ?: ""),
                    color = color,
                    style = MaterialTheme.typography.labelMedium
                )
            }
            Text("Предыдущий период: " + String.format(Locale.getDefault(), "%.1f", previous) + " " + unit, color = Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun ComparisonLine(label: String, current: Double?, previous: Double?, unit: String) {
    if (current == null && previous == null) return
    val delta = if (current != null && previous != null) current - previous else null
    val color = when { delta == null || delta == 0.0 -> Muted; delta > 0 -> AccentBlue; else -> AccentPurple }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, fontWeight = FontWeight.SemiBold)
            Text(
                "Сейчас: " + (current?.let { String.format(Locale.getDefault(), "%.1f", it) } ?: "—") +
                    " " + unit + " · ранее: " + (previous?.let { String.format(Locale.getDefault(), "%.1f", it) } ?: "—") + " " + unit,
                color = Muted,
                style = MaterialTheme.typography.bodySmall
            )
        }
        if (delta != null) Text(String.format(Locale.getDefault(), "%+.1f", delta), color = color, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun StatisticsScreen(
    workouts: List<WorkoutEntity>, dao: WorkoutDao, month: YearMonth, darkTheme: Boolean, previous: () -> Unit, next: () -> Unit,
 ) {
    val exercises by dao.observeExercises().collectAsState(initial = emptyList())
    val allSets by dao.observeExerciseSets().collectAsState(initial = emptyList())
    var selectedStrengthExercise by remember { mutableStateOf<String?>(null) }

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
    val sportsDuration = sports.map { sport ->
        val sessions = monthWorkouts.filter { it.sport == sport && it.activeSeconds > 0 }
        sport to (sessions.sumOf { it.activeSeconds } to sessions.size)
    }.filter { it.second.first > 0 }
    val avgHr = sports.mapNotNull { sport ->
        val sessions = monthWorkouts.filter { it.sport == sport && it.avgHeartRate != null && it.activeSeconds > 0 }
        if (sessions.isEmpty()) null else sport to (
            (sessions.sumOf { it.avgHeartRate!!.toLong() * it.activeSeconds } / sessions.sumOf { it.activeSeconds }).toInt() to sessions.size
        )
    }
    val rpeGroups = sports.mapNotNull { sport ->
        val sessions = monthWorkouts.filter { it.sport == sport && it.rpe != null }
        if (sessions.isEmpty()) null else sport to (sessions.mapNotNull { it.rpe }.average() to sessions.size)
    }
    val sportSessions = sports.map { sport -> sport to monthWorkouts.count { it.sport == sport } }.filter { it.second > 0 }
    val hrSessions = monthWorkouts.filter { it.avgHeartRate != null && it.activeSeconds > 0 }
    val overallHr = if (hrSessions.isEmpty()) null else
        (hrSessions.sumOf { it.avgHeartRate!!.toLong() * it.activeSeconds } / hrSessions.sumOf { it.activeSeconds }).toInt()
    val overallRpe = monthWorkouts.mapNotNull { it.rpe }.takeIf { it.isNotEmpty() }?.average()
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
                                        (if (darkTheme) listOf(
                                            Color(0xFF2B302F),
                                            Color(0xFF29465A),
                                            Color(0xFF356789),
                                            Color(0xFF4D91C2),
                                            Color(0xFF8FC7FF)
                                        ) else listOf(
                                            Color(0xFFE9E9E2),
                                            AccentBlue.copy(alpha = 0.22f),
                                            AccentBlue.copy(alpha = 0.40f),
                                            AccentBlue.copy(alpha = 0.64f),
                                            AccentBlue
                                        ))[level],
                                        RoundedCornerShape(4.dp)
                                    ), contentAlignment = Alignment.Center) {
                                        if (day > 0) Text(
                                            day.toString(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = when {
                                                darkTheme && level == 4 -> Color(0xFF10202B)
                                                darkTheme -> Ink
                                                level == 0 -> Color(0xFF303630)
                                                level >= 3 -> Bg
                                                else -> Color.White
                                            }
                                        )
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
                StatisticsDonutCard(
                    title = "Распределение тренировок по видам спорта",
                    values = sportSessions.map { it.first to it.second.toFloat() },
                    centerValue = sportSessions.sumOf { it.second }.toString(),
                    centerUnit = "тренировок",
                    legend = sportSessions.map { (sport, count) -> sport to "$count тренировок" }
                )
            }
            item {
                StatisticsDonutCard(
                    title = "Распределение времени по видам спорта",
                    values = sportsDuration.map { it.first to it.second.first.toFloat() },
                    centerValue = "${totalMinutes / 60}ч ${totalMinutes % 60}м",
                    legend = sportsDuration.map { (sport, data) ->
                        sport to "${data.first / 3600} ч ${data.first % 3600 / 60} мин | ${data.second} тренировок"
                    }
                )
            }
            item {
                StatisticsDonutCard(
                    title = "Средний пульс по видам спорта",
                    values = avgHr.map { it.first to it.second.first.toFloat() },
                    centerValue = overallHr?.toString() ?: "—",
                    centerUnit = "уд/мин",
                    legend = avgHr.map { (sport, data) -> sport to "${data.first} уд/мин | ${data.second} тренировок" },
                    emptyMessage = "Нет тренировок с пульсом за этот месяц"
                )
            }
            item {
                StatisticsDonutCard(
                    title = "Распределение нагрузки · RPE",
                    values = rpeGroups.map { it.first to it.second.first.toFloat() },
                    centerValue = overallRpe?.let { String.format(Locale.getDefault(), "%.1f", it) } ?: "—",
                    centerUnit = "средний RPE",
                    legend = rpeGroups.map { (sport, data) ->
                        sport to "${String.format(Locale.getDefault(), "%.1f", data.first)} | ${data.second} тренировок"
                    },
                    emptyMessage = "Добавляй RPE к тренировкам, чтобы увидеть распределение"
                )
            }
            item {
                StrengthMaxWeightStatisticsCard(
                    exercises = exercises,
                    workouts = workouts,
                    sets = allSets,
                    selectedExerciseId = selectedStrengthExercise,
                    onExerciseSelected = { selectedStrengthExercise = it }
                )
            }
         }
    }
}


@Composable
private fun StrengthMaxWeightStatisticsCard(
    exercises: List<ExerciseEntity>,
    workouts: List<WorkoutEntity>,
    sets: List<ExerciseSetEntity>,
    selectedExerciseId: String?,
    onExerciseSelected: (String) -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val selectedId = selectedExerciseId ?: exercises.firstOrNull()?.id
    val selectedExercise = exercises.firstOrNull { it.id == selectedId }
    val workoutById = workouts.associateBy { it.id }
    val points = remember(selectedId, sets, workouts) {
        sets.asSequence()
            .filter { it.exerciseId == selectedId && it.kind == "Основной" && it.weightKg != null && it.weightKg > 0.0 }
            .groupBy { it.workoutId }
            .mapNotNull { (workoutId, workoutSets) ->
                val workout = workoutById[workoutId] ?: return@mapNotNull null
                val maxWeight = workoutSets.maxOfOrNull { it.weightKg ?: 0.0 } ?: 0.0
                if (maxWeight <= 0.0) null else workout.startTime to maxWeight
            }
            .sortedBy { it.first }
    }
    val units = LocalDisplayUnits.current
    val displayPoints = points.map { it.first to weightValue(it.second, units) }
    val maxValue = displayPoints.maxOfOrNull { it.second } ?: 0.0

    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel, contentColor = Ink)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Силовые тренировки", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Text("Максимальный вес за тренировку", color = Muted, style = MaterialTheme.typography.bodySmall)
            Box(Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = { menuExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(selectedExercise?.name ?: "Выбрать упражнение", modifier = Modifier.weight(1f), textAlign = TextAlign.Start)
                    Text("⌄")
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    exercises.forEach { exercise ->
                        DropdownMenuItem(text = { Text(exercise.name) }, onClick = {
                            onExerciseSelected(exercise.id)
                            menuExpanded = false
                        })
                    }
                }
            }
            if (displayPoints.isEmpty()) {
                Box(Modifier.fillMaxWidth().height(150.dp), contentAlignment = Alignment.Center) {
                    Text("Пока нет рабочих подходов с указанным весом", color = Muted, textAlign = TextAlign.Center)
                }
            } else {
                Text("Максимальный вес · ${units.weight}", color = Muted, style = MaterialTheme.typography.labelSmall)
                Canvas(Modifier.fillMaxWidth().height(170.dp)) {
                    val left = 34.dp.toPx()
                    val right = 10.dp.toPx()
                    val top = 12.dp.toPx()
                    val bottom = 12.dp.toPx()
                    val chartWidth = (size.width - left - right).coerceAtLeast(1f)
                    val chartHeight = (size.height - top - bottom).coerceAtLeast(1f)
                    val ceiling = (maxValue * 1.15).coerceAtLeast(1.0)
                    for (i in 0..3) {
                        val y = top + chartHeight * i / 3f
                        drawLine(Muted.copy(alpha = 0.20f), Offset(left, y), Offset(size.width - right, y), 1.dp.toPx())
                    }
                    val coords = displayPoints.mapIndexed { index, item ->
                        val x = if (displayPoints.size == 1) left + chartWidth / 2f
                            else left + chartWidth * index / (displayPoints.size - 1).toFloat()
                        val y = top + chartHeight * (1f - (item.second / ceiling).toFloat())
                        Offset(x, y)
                    }
                    coords.zipWithNext().forEach { (from, to) -> drawLine(AccentBlue, from, to, strokeWidth = 3.dp.toPx()) }
                    coords.forEach { point -> drawCircle(AccentBlue, radius = 4.dp.toPx(), center = point) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(DateTimeFormatter.ofPattern("dd.MM.yy").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(displayPoints.first().first)), color = Muted, style = MaterialTheme.typography.labelSmall)
                    if (displayPoints.size > 1) Text(DateTimeFormatter.ofPattern("dd.MM.yy").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(displayPoints.last().first)), color = Muted, style = MaterialTheme.typography.labelSmall)
                }
                val latest = displayPoints.last()
                val best = displayPoints.maxByOrNull { it.second }!!
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("Последняя тренировка", color = Muted, style = MaterialTheme.typography.labelSmall)
                        Text(String.format(Locale.getDefault(), "%.1f %s", latest.second, units.weight), fontWeight = FontWeight.Bold)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("Рекорд", color = Muted, style = MaterialTheme.typography.labelSmall)
                        Text(String.format(Locale.getDefault(), "%.1f %s", best.second, units.weight), fontWeight = FontWeight.Bold, color = Green)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("Тренировок", color = Muted, style = MaterialTheme.typography.labelSmall)
                        Text(displayPoints.size.toString(), fontWeight = FontWeight.Bold)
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
                                    Text(when { w.source.equals("COROS", ignoreCase = true) -> "COROS"; w.source.contains("FIT", ignoreCase = true) -> "FIT"; w.isManual -> "Ручная"; else -> w.source }, color = Green, style = MaterialTheme.typography.labelSmall)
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
private fun WorkoutDetails(
    workout: WorkoutEntity,
    dao: WorkoutDao,
    calendarEvents: List<CalendarEventEntity>,
    onLinkPlan: (CalendarEventEntity) -> Unit,
    onUnlinkPlan: (CalendarEventEntity) -> Unit,
    showDeleteConfirm: Boolean,
    onDeleteConfirmChange: (Boolean) -> Unit,
    onMessage: (String) -> Unit,
    onBack: () -> Unit,
    onDeleted: () -> Unit
) {
    val units = LocalDisplayUnits.current
    val scope = rememberCoroutineScope()
    var currentWorkout by remember(workout.id) { mutableStateOf(workout) }
    var samples by remember(currentWorkout.id) { mutableStateOf<List<WorkoutSampleEntity>>(emptyList()) }
    var sets by remember(currentWorkout.id) { mutableStateOf<List<ExerciseSetEntity>>(emptyList()) }
    var allExercises by remember { mutableStateOf<List<ExerciseEntity>>(emptyList()) }
    val workoutHistory by dao.observeWorkouts().collectAsState(initial = emptyList())
    val setHistory by dao.observeExerciseSets().collectAsState(initial = emptyList())
    var showRpe by remember { mutableStateOf(false) }
    var showEdit by remember { mutableStateOf(false) }
    var showAddSet by remember { mutableStateOf(false) }
    var editingSet by remember { mutableStateOf<ExerciseSetEntity?>(null) }
    var rpe by remember(currentWorkout.id) { mutableIntStateOf(currentWorkout.rpe ?: 5) }
    var pendingPlanConfirmation by remember { mutableStateOf<CalendarEventEntity?>(null) }
    val linkedPlan = calendarEvents.firstOrNull { it.linkedWorkoutId == currentWorkout.id }
    val availablePlans = calendarEvents
        .filter { it.type == "TRAINING" && it.status in setOf("PLANNED", "UNLINKED") && it.linkedWorkoutId == null }
        .sortedByDescending { CalendarMatching.score(it, currentWorkout) ?: -1.0 }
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
                    if (linkedPlan != null) {
                        Card(colors = CardDefaults.cardColors(containerColor = Green.copy(alpha = 0.12f))) {
                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Связанный план", fontWeight = FontWeight.SemiBold)
                                Text("${linkedPlan.title.ifBlank { linkedPlan.sport }} · " + DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(linkedPlan.startTime)), color = Muted, style = MaterialTheme.typography.bodySmall)
                                TextButton(onClick = { onUnlinkPlan(linkedPlan) }) { Text("Отвязать план") }
                            }
                        }
                    } else {
                        Card(colors = CardDefaults.cardColors(containerColor = Bg)) {
                            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Связать с планом", fontWeight = FontWeight.SemiBold)
                                if (availablePlans.isEmpty()) {
                                    Text("Нет свободных запланированных тренировок.", color = Muted, style = MaterialTheme.typography.bodySmall)
                                } else {
                                    Text("Выбери подходящий план. Связь будет выполнена только после подтверждения.", color = Muted, style = MaterialTheme.typography.bodySmall)
                                    availablePlans.take(8).forEach { plan ->
                                        val planDate = DateTimeFormatter.ofPattern("dd.MM.yyyy · HH:mm").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(plan.startTime))
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f)) {
                                                Text(plan.title.ifBlank { plan.sport }, fontWeight = FontWeight.Medium)
                                                Text("$planDate · ${plan.durationMinutes} мин · ${plan.sport}", color = Muted, style = MaterialTheme.typography.labelSmall)
                                            }
                                            TextButton(onClick = { pendingPlanConfirmation = plan }) { Text("Связать") }
                                        }
                                    }
                                }
                            }
                        }
                    }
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
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).width(620.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.width(620.dp)) {
                            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                                Text("Упражнение", Modifier.weight(3f), color = Muted, style = MaterialTheme.typography.labelSmall)
                                Text("Тип", Modifier.weight(1.2f), color = Muted, style = MaterialTheme.typography.labelSmall)
                                Text("Вес", Modifier.weight(1f), color = Muted, style = MaterialTheme.typography.labelSmall)
                                Text("Повт.", Modifier.weight(0.7f), color = Muted, style = MaterialTheme.typography.labelSmall)
                                Text("", Modifier.width(76.dp))
                            }
                            HorizontalDivider(color = Muted.copy(alpha = 0.25f))
                            sets.forEach { set ->
                                val name = allExercises.firstOrNull { it.id == set.exerciseId }?.name ?: "Упражнение"
                                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(name, Modifier.weight(3f), style = MaterialTheme.typography.bodySmall)
                                    Text(set.kind, Modifier.weight(1.2f), style = MaterialTheme.typography.bodySmall)
                                    Text(
                                        set.weightKg?.let { String.format(Locale.getDefault(), "%.1f %s", weightValue(it, units), units.weight) } ?: "—",
                                        Modifier.weight(1f), style = MaterialTheme.typography.bodySmall
                                    )
                                    Text(set.reps?.toString() ?: "—", Modifier.weight(0.7f), style = MaterialTheme.typography.bodySmall)
                                    TextButton(onClick = { editingSet = set; showAddSet = true }, modifier = Modifier.width(76.dp), contentPadding = PaddingValues(0.dp)) {
                                        Text("Изменить", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                HorizontalDivider(color = Muted.copy(alpha = 0.15f))
                            }
                        }
                    }
                    sets.groupBy { it.exerciseId }.forEach { (exerciseId, exerciseSets) ->
                        val exerciseName = allExercises.firstOrNull { it.id == exerciseId }?.name ?: "Упражнение"
                        // Лучший подход выбираем по весу, а при равном весе — по числу повторений.
                        val bestSetComparator = compareBy<ExerciseSetEntity> { it.weightKg ?: 0.0 }
                            .thenBy { it.reps ?: 0 }
                        val currentBest = exerciseSets
                            .filter { it.kind == "Основной" && it.weightKg != null && it.weightKg > 0.0 }
                            .maxWithOrNull(bestSetComparator)
                        val previousWorkout = workoutHistory
                            .filter { it.sport == "Силовая" && it.startTime < currentWorkout.startTime }
                            .filter { candidate ->
                                setHistory.any {
                                    it.workoutId == candidate.id && it.exerciseId == exerciseId &&
                                        it.kind == "Основной" && it.weightKg != null && it.weightKg > 0.0
                                }
                            }
                            .maxByOrNull { it.startTime }
                        val previousBest = previousWorkout?.let { previous ->
                            setHistory.filter {
                                it.workoutId == previous.id && it.exerciseId == exerciseId &&
                                    it.kind == "Основной" && it.weightKg != null && it.weightKg > 0.0
                            }.maxWithOrNull(bestSetComparator)
                        }
                        Column(Modifier.fillMaxWidth().padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(exerciseName, fontWeight = FontWeight.SemiBold)
                            if (previousWorkout == null) {
                                Text("Предыдущего выполнения пока нет", color = Muted, style = MaterialTheme.typography.bodySmall)
                            } else {
                                val previousDate = DateTimeFormatter.ofPattern("dd.MM.yyyy", Locale.getDefault())
                                    .withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(previousWorkout.startTime))
                                val currentText = currentBest?.let {
                                    String.format(Locale.getDefault(), "%.1f %s × %s", weightValue(it.weightKg!!, units), units.weight, it.reps?.toString() ?: "—")
                                } ?: "нет рабочего веса"
                                val previousText = previousBest?.let {
                                    String.format(Locale.getDefault(), "%.1f %s × %s", weightValue(it.weightKg!!, units), units.weight, it.reps?.toString() ?: "—")
                                } ?: "нет данных"
                                Text("Сейчас: $currentText", style = MaterialTheme.typography.bodySmall)
                                Text("Ранее ($previousDate): $previousText", color = Muted, style = MaterialTheme.typography.bodySmall)
                                if (currentBest != null && previousBest != null) {
                                    val weightDifference = weightValue(currentBest.weightKg!! - previousBest.weightKg!!, units)
                                    val repsDifference = (currentBest.reps ?: 0) - (previousBest.reps ?: 0)
                                    Text(
                                        "Вес: " + String.format(Locale.getDefault(), "%+.1f %s", weightDifference, units.weight),
                                        color = when { weightDifference > 0.0001 -> Green; weightDifference < -0.0001 -> AccentRed; else -> Muted },
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                    Text(
                                        "Повторения: " + (if (repsDifference > 0) "+" else "") + repsDifference,
                                        color = when { repsDifference > 0 -> Green; repsDifference < 0 -> AccentRed; else -> Muted },
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }
                    TextButton(onClick = { editingSet = null; showAddSet = true }) { Icon(Icons.Default.Add, null); Text("Добавить подход") }
                }
            }
        }
    }
    pendingPlanConfirmation?.let { plan ->
        AlertDialog(
            onDismissRequest = { pendingPlanConfirmation = null },
            title = { Text("Подтвердить связь?") },
            text = { Text("Связать эту тренировку с планом «${plan.title.ifBlank { plan.sport }}»? План будет отмечен как выполненный.") },
            confirmButton = {
                TextButton(onClick = {
                    onLinkPlan(plan)
                    pendingPlanConfirmation = null
                }) { Text("Подтвердить") }
            },
            dismissButton = { TextButton(onClick = { pendingPlanConfirmation = null }) { Text("Отмена") } }
        )
    }
    if (showAddSet) AddWorkoutSetDialog(
        exercises = allExercises,
        units = units,
        existingSet = editingSet,
        onDismiss = { showAddSet = false; editingSet = null },
        onSave = { exerciseId, kind, weight, reps ->
            scope.launch {
                val storedKg = weight?.let { if (units.weight == "фунты") it / KG_TO_POUNDS else it }
                val updatedSet = editingSet?.copy(
                    exerciseId = exerciseId,
                    kind = kind,
                    weightKg = storedKg,
                    reps = reps
                ) ?: ExerciseSetEntity(
                    workoutId = currentWorkout.id,
                    exerciseId = exerciseId,
                    position = (sets.maxOfOrNull { it.position } ?: -1) + 1,
                    kind = kind,
                    weightKg = storedKg,
                    reps = reps
                )
                dao.upsertExerciseSets(listOf(updatedSet))
                sets = dao.getExerciseSets(currentWorkout.id)
                showAddSet = false
                editingSet = null
            }
        }
    )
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
    if (showDeleteConfirm) AlertDialog(
        onDismissRequest = { onDeleteConfirmChange(false) },
        title = { Text("Удалить тренировку?") },
        text = {
            Text(
                "${currentWorkout.sport} · " +
                    DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZoneId.systemDefault())
                        .format(Instant.ofEpochMilli(currentWorkout.startTime)) +
                    "\nБудут удалены все данные тренировки, включая графики и подходы. Это действие нельзя отменить."
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    scope.launch {
                        val corosKey = currentWorkout.sourceKey.takeIf {
                            currentWorkout.source.equals("COROS", ignoreCase = true)
                        }
                        dao.deleteWorkoutAndRelated(currentWorkout.id, corosKey)
                        onDeleteConfirmChange(false)
                        onDeleted()
                        onMessage("Тренировка удалена")
                    }
                },
                colors = ButtonDefaults.textButtonColors(contentColor = AccentRed)
            ) { Text("Удалить") }
        },
        dismissButton = {
            TextButton(onClick = { onDeleteConfirmChange(false) }) { Text("Отмена") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddWorkoutSetDialog(
    exercises: List<ExerciseEntity>,
    units: DisplayUnits,
    existingSet: ExerciseSetEntity?,
    onDismiss: () -> Unit,
    onSave: (String, String, Double?, Int?) -> Unit
) {
    var exerciseId by remember(existingSet?.id, exercises) {
        mutableStateOf(existingSet?.exerciseId ?: exercises.firstOrNull()?.id.orEmpty())
    }
    var kind by remember(existingSet?.id) { mutableStateOf(existingSet?.kind ?: "Основной") }
    var weight by remember(existingSet?.id) {
        mutableStateOf(existingSet?.weightKg?.let { weightValue(it, units).toString() }.orEmpty())
    }
    var reps by remember(existingSet?.id) { mutableStateOf(existingSet?.reps?.toString().orEmpty()) }
    var expanded by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    val selectedExercise = exercises.firstOrNull { it.id == exerciseId }
    val filteredExercises = exercises.filter { it.name.contains(search.trim(), ignoreCase = true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existingSet == null) "Добавить подход" else "Редактировать подход") },
        text = {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = selectedExercise?.name ?: "",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Упражнение") },
                        trailingIcon = {
                            TextButton(onClick = { expanded = !expanded }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                                Text(if (expanded) "▲" else "▼")
                            }
                        },
                        modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded },
                        singleLine = true
                    )
                    DropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false },
                        modifier = Modifier.widthIn(min = 280.dp, max = 320.dp).heightIn(max = 360.dp)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(8.dp)) {
                            OutlinedTextField(
                                value = search,
                                onValueChange = { search = it },
                                label = { Text("Поиск упражнения") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Column(
                                Modifier.fillMaxWidth().heightIn(max = 280.dp).verticalScroll(rememberScrollState())
                            ) {
                                filteredExercises.forEach { exercise ->
                                    DropdownMenuItem(
                                        text = { Text(exercise.name) },
                                        onClick = {
                                            exerciseId = exercise.id
                                            search = ""
                                            expanded = false
                                        }
                                    )
                                }
                                if (filteredExercises.isEmpty()) {
                                    Text("Ничего не найдено", Modifier.padding(12.dp), color = Muted)
                                }
                            }
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("Разминка", "Основной", "Заминка").forEach { value ->
                        FilterChip(
                            selected = kind == value,
                            onClick = { kind = value },
                            label = { Text(value, maxLines = 1) }
                        )
                    }
                }
                OutlinedTextField(
                    value = weight,
                    onValueChange = { weight = it.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' } },
                    label = { Text("Вес, ${units.weight}") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = reps,
                    onValueChange = { reps = it.filter(Char::isDigit) },
                    label = { Text("Повторения") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = exerciseId.isNotBlank(),
                onClick = {
                    onSave(exerciseId, kind, weight.replace(',', '.').toDoubleOrNull(), reps.toIntOrNull())
                }
            ) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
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
private fun ProfileScreen(
    metrics: List<ProfileMetricEntity>,
    corosConnected: Boolean,
    syncing: Boolean,
    lastSync: Long,
    onAdd: () -> Unit,
    onGenderChange: (Double) -> Unit
) {
    val units = LocalDisplayUnits.current
    var page by remember { mutableIntStateOf(0) }
    var showGenderPicker by remember { mutableStateOf(false) }
    val genderMetric = metrics.firstOrNull { it.metricKey == "Пол" }
    val gender = when (genderMetric?.value) { 1.0 -> "Мужской"; 2.0 -> "Женский"; else -> "Не указан" }
    var category by remember { mutableStateOf("Сводка") }
    var detailKey by remember { mutableStateOf<String?>(null) }
    var bodyCompositionOpen by remember { mutableStateOf(false) }
    val groups = listOf(
        "Сердце" to listOf("Пульс в покое", "Средний пульс за день", "Максимальный пульс за день", "HRV", "Пороговый пульс", "Максимальный пульс"),
        "Сон и восстановление" to listOf("Продолжительность сна", "Оценка сна", "Глубокий сон", "Лёгкий сон", "REM-сон", "Стресс"),
        "Бег" to listOf("VO₂max", "Уровень бега", "Пороговый темп", "Рекорд 1 km", "Рекорд 5 km", "Рекорд 10 km", "Рекорд Half Marathon", "Рекорд Marathon"),
        "Велосипед" to listOf("Мощность 1 мин", "Мощность 5 мин", "Мощность 10 мин", "Мощность 20 мин", "Мощность 30 мин", "Мощность 60 мин", "FTP")
    )
    val kpis = listOf("Пульс в покое", "Продолжительность сна", "HRV", "VO₂max")
    when {
        bodyCompositionOpen -> BodyCompositionScreen(
            metrics = metrics,
            units = units,
            gender = gender,
            onBack = { bodyCompositionOpen = false },
            onAdd = onAdd,
            onOpenHistory = { detailKey = it }
        )
        detailKey != null -> MetricHistoryScreen(
            key = detailKey!!,
            history = metrics.filter { it.metricKey == detailKey }.sortedBy { it.effectiveAt },
            units = units,
            onBack = { detailKey = null }
        )
        else -> {
            val selectedGroups = if (category == "Сводка") groups else groups.filter { it.first == category }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(24.dp)).padding(4.dp)) {
                        listOf("Профиль", "Показатели").forEachIndexed { index, label ->
                            Box(Modifier.weight(1f).background(if (page == index) AccentBlue.copy(alpha = 0.30f) else Color.Transparent, RoundedCornerShape(20.dp))
                                .clickable { page = index }.padding(vertical = 11.dp), contentAlignment = Alignment.Center) {
                                Text(label, fontWeight = if (page == index) FontWeight.Bold else FontWeight.Medium)
                            }
                        }
                    }
                }
                if (page == 0) {
                    item { BodyCompositionEntryCard(metrics, units, onOpen = { bodyCompositionOpen = true }) }
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth().clickable { showGenderPicker = true }) {
                            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("Пол", fontWeight = FontWeight.Medium)
                                    Text(gender, color = if (genderMetric == null) Muted else Ink)
                                    Text("Нужен для корректной интерпретации состава тела", color = Muted, style = MaterialTheme.typography.labelSmall)
                                }
                                Text("›", color = Muted, style = MaterialTheme.typography.titleLarge)
                            }
                        }
                    }
                    item { MetricGroupCard("Физические параметры", metrics, listOf("Рост", "Возраст", "Размер ноги"), units, {}) { detailKey = it } }
                    item { MetricGroupCard("Спортивные настройки", metrics, listOf("Максимальный пульс", "FTP"), units, {}) { detailKey = it } }
                } else {
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(9.dp).background(if (corosConnected) Green else AccentRed, RoundedCornerShape(50)))
                                    Spacer(Modifier.width(8.dp))
                                    Text(if (corosConnected) "COROS подключён" else "COROS не подключён", fontWeight = FontWeight.SemiBold)
                                    if (syncing) { Spacer(Modifier.weight(1f)); CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) }
                                }
                                Text(if (corosConnected) "История показателей сохраняется на устройстве. COROS предоставляет новые данные за последние 30 дней." else "Подключи COROS в разделе «Ещё» → «Настройки».", color = Muted, style = MaterialTheme.typography.bodySmall)
                                if (lastSync > 0) Text("Последняя синхронизация: " + DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(lastSync)), color = Muted, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    item {
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            kpis.forEach { key -> DashboardKpiCard(key, metrics.filter { it.metricKey == key }.sortedBy { it.effectiveAt }, units) }
                        }
                    }
                    item {
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            (listOf("Сводка") + groups.map { it.first }).forEach { label ->
                                FilterChip(selected = category == label, onClick = { category = label }, label = { Text(label) })
                            }
                        }
                    }
                    selectedGroups.forEach { (group, keys) ->
                        item {
                            val available = keys.mapNotNull { key -> key to metrics.filter { it.metricKey == key }.sortedBy { it.effectiveAt } }.filter { it.second.isNotEmpty() }
                            Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(group, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                    if (available.isEmpty()) Text("Пока нет сохранённых данных для этой категории.", color = Muted, style = MaterialTheme.typography.bodySmall)
                                    else {
                                        val featured = when (group) {
                                            "Сердце" -> listOf("Пульс в покое", "Средний пульс за день", "Максимальный пульс за день")
                                            "Сон и восстановление" -> listOf("Продолжительность сна", "Оценка сна", "Глубокий сон")
                                            "Бег" -> listOf("VO₂max", "Уровень бега", "Пороговый темп")
                                            else -> listOf("Мощность 5 мин", "Мощность 20 мин", "Мощность 60 мин")
                                        }
                                        val summary = featured.mapNotNull { key -> available.firstOrNull { it.first == key } }
                                        if (summary.isNotEmpty()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            summary.forEach { (key, history) ->
                                                Column(Modifier.weight(1f)) {
                                                    Text(key, color = Muted, style = MaterialTheme.typography.labelSmall, maxLines = 2, minLines = 2)
                                                    Text(metricDisplayValue(key, history.last(), units), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                                                }
                                            }
                                        }
                                        available.forEach { (key, history) -> MetricValueRow(key, history, units, onOpenDetails = { detailKey = it }) }
                                    }
                                }
                            }
                        }
                    }
                    item { Text("История COROS и ручные измерения хранятся вместе. Повторная синхронизация обновляет совпадающие точки, не удаляя прошлые.", color = Muted, style = MaterialTheme.typography.bodySmall) }
                    // Добавление показателей вынесено в верхнюю панель профиля.
                }
            }
        }
    }
    if (showGenderPicker) {
        AlertDialog(
            onDismissRequest = { showGenderPicker = false },
            title = { Text("Пол") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Мужской" to 1.0, "Женский" to 2.0).forEach { (label, value) ->
                        Row(Modifier.fillMaxWidth().clickable { onGenderChange(value); showGenderPicker = false }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = genderMetric?.value == value, onClick = { onGenderChange(value); showGenderPicker = false })
                            Spacer(Modifier.width(8.dp))
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showGenderPicker = false }) { Text("Закрыть") } }
        )
    }
}

@Composable
private fun BodyCompositionEntryCard(metrics: List<ProfileMetricEntity>, units: DisplayUnits, onOpen: () -> Unit) {
    val latest = { key: String -> metrics.filter { it.metricKey == key }.maxByOrNull { it.effectiveAt } }
    val weight = latest("Вес")
    val fat = latest("Процент жира")
    val muscle = latest("Мышечная масса")
    val height = latest("Рост")?.value
    val bmi = if (weight != null && height != null && height > 0.0) weight.value / (height / 100.0).let { it * it } else null
    Card(Modifier.fillMaxWidth().clickable(onClick = onOpen), colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Состав тела", modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                Text("Открыть ›", color = AccentBlue, fontWeight = FontWeight.SemiBold)
            }
            Text("Вес, ИМТ, процент жира и мышечная масса", color = Muted, style = MaterialTheme.typography.bodySmall)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BodyMiniMetric("Вес", weight?.let { metricDisplayValue("Вес", it, units) } ?: "—", Modifier.weight(1f))
                BodyMiniMetric("ИМТ", bmi?.let { String.format(Locale.getDefault(), "%.1f", it) } ?: "—", Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BodyMiniMetric("% жира", fat?.let { String.format(Locale.getDefault(), "%.1f %%", it.value) } ?: "—", Modifier.weight(1f))
                BodyMiniMetric("Мышцы", muscle?.let { String.format(Locale.getDefault(), "%.1f кг", it.value) } ?: "—", Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun BodyMiniMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.background(Bg.copy(alpha = 0.55f), RoundedCornerShape(16.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = Muted, style = MaterialTheme.typography.labelSmall)
        Text(value, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun BodyCompositionScreen(
    metrics: List<ProfileMetricEntity>,
    units: DisplayUnits,
    gender: String,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onOpenHistory: (String) -> Unit
) {
    var period by remember { mutableIntStateOf(90) }
    val keys = listOf("Вес", "Процент жира", "Мышечная масса")
    val all = keys.associateWith { key -> metrics.filter { it.metricKey == key }.sortedBy { it.effectiveAt } }
    val histories = all.mapValues { (_, rows) -> if (period == 0) rows else rows.filter { it.effectiveAt >= System.currentTimeMillis() - period.toLong() * 86400000L } }
    val weight = metrics.filter { it.metricKey == "Вес" }.maxByOrNull { it.effectiveAt }
    val fat = metrics.filter { it.metricKey == "Процент жира" }.maxByOrNull { it.effectiveAt }
    val muscle = metrics.filter { it.metricKey == "Мышечная масса" }.maxByOrNull { it.effectiveAt }
    val height = metrics.filter { it.metricKey == "Рост" }.maxByOrNull { it.effectiveAt }?.value
    val age = metrics.filter { it.metricKey == "Возраст" }.maxByOrNull { it.effectiveAt }?.value?.toInt()
    val bmi = if (weight != null && height != null && height > 0.0) weight.value / ((height / 100.0) * (height / 100.0)) else null
    val fatKg = if (weight != null && fat != null) weight.value * fat.value / 100.0 else null
    val musclePercent = if (weight != null && muscle != null && weight.value > 0.0) muscle.value / weight.value * 100.0 else null
    val fatReference = when {
        age == null || age < 20 || gender !in listOf("Мужской", "Женский") -> null
        age < 30 -> if (gender == "Мужской") 13.0..18.0 else 18.0..23.0
        age < 40 -> if (gender == "Мужской") 14.0..19.0 else 19.0..24.0
        age < 50 -> if (gender == "Мужской") 15.0..20.0 else 20.0..25.0
        age < 60 -> if (gender == "Мужской") 16.0..21.0 else 21.0..26.0
        age < 70 -> if (gender == "Мужской") 17.0..22.0 else 22.0..27.0
        else -> if (gender == "Мужской") 18.0..23.0 else 23.0..28.0
    }
    val bmiAssessment = when {
        bmi == null -> "Для оценки ИМТ нужны рост и вес."
        bmi < 18.5 -> "ИМТ ниже стандартного диапазона."
        bmi < 25.0 -> "ИМТ в стандартном диапазоне."
        bmi < 30.0 -> "ИМТ выше стандартного диапазона."
        else -> "ИМТ существенно выше стандартного диапазона."
    }
    val bodyType = when {
        bmi == null || fat == null || fatReference == null -> null
        fat.value > fatReference.endInclusive ->
            "Плотное телосложение с повышенной долей жировой массы"
        fat.value < fatReference.start ->
            if (bmi < 18.5) "Худощавое телосложение" else "Стройное, сухое телосложение"
        bmi < 18.5 -> "Худощавое телосложение"
        bmi < 25.0 -> "Сбалансированное телосложение"
        bmi < 30.0 -> "Крепкое, плотное телосложение"
        else -> "Крупное телосложение"
    }
    val bodyTypeExplanation = when {
        bodyType == null -> "Для ориентировочного определения типа телосложения нужны рост, вес, процент жира, возраст и пол."
        fat != null && fatReference != null && fat.value > fatReference.endInclusive ->
            "Оценка учитывает повышенный процент жира относительно возрастного и полового диапазона. Это описание состава тела, а не оценка здоровья."
        fat != null && fatReference != null && fat.value < fatReference.start ->
            "Оценка учитывает низкую долю жира. При этом ИМТ помогает отличить худощавое телосложение от стройного."
        bmi != null && bmi >= 25.0 && fat != null && fatReference != null && fat.value <= fatReference.endInclusive ->
            "Масса относительно роста повышена, но процент жира не выше выбранного ориентира. Возможно, на ИМТ влияет безжировая и мышечная масса; по данным бытовых весов точно разделить их нельзя."
        else ->
            "Оценка основана на ИМТ и проценте жира. Показатель мышечной массы и его доля от веса приводятся дополнительно, но не используются как самостоятельная норма: у этого показателя нет универсального порога для всех весов."
    }
    val weightRows = all["Вес"].orEmpty()
    val fatRows = all["Процент жира"].orEmpty()
    val muscleRows = all["Мышечная масса"].orEmpty()
    val weightDelta = if (weightRows.size > 1) weightRows.last().value - weightRows.first().value else null
    val fatDelta = if (fatRows.size > 1) fatRows.last().value - fatRows.first().value else null
    val muscleDelta = if (muscleRows.size > 1) muscleRows.last().value - muscleRows.first().value else null
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, null); Text("Назад") }
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Состав тела", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                        BodyValueRow("Вес", weight?.let { metricDisplayValue("Вес", it, units) } ?: "—")
                        BodyValueRow("ИМТ", bmi?.let { String.format(Locale.getDefault(), "%.1f", it) } ?: "—")
                        BodyValueRow("Процент жира", fat?.let { String.format(Locale.getDefault(), "%.1f %%", it.value) } ?: "—")
                        BodyValueRow("Мышечная масса", muscle?.let { String.format(Locale.getDefault(), "%.1f кг", it.value) } ?: "—")
                        BodyValueRow("Жировая масса", fatKg?.let { String.format(Locale.getDefault(), "%.1f кг", it) } ?: "—")
                    }
                }
            }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Text("Системный анализ", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                        Text(bmiAssessment, color = if (bmi != null && bmi in 18.5..24.9) Green else AccentBlue, fontWeight = FontWeight.Bold)
                        Text("Тип телосложения", color = Muted, style = MaterialTheme.typography.labelMedium)
                        Text(bodyType ?: "Недостаточно данных", color = AccentBlue, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                        Text(bodyTypeExplanation, color = Ink.copy(alpha = 0.82f), style = MaterialTheme.typography.bodyMedium)
                        Text("Описательная оценка по ИМТ и проценту жира, не медицинская классификация и не генетический соматотип.", color = Muted, style = MaterialTheme.typography.bodySmall)
                        if (bmi != null) Text("ИМТ " + String.format(Locale.getDefault(), "%.1f", bmi) + " — ориентир для взрослых. Он не различает мышечную и жировую ткань и может завышать оценку при развитой мускулатуре.", color = Ink.copy(alpha = 0.82f), style = MaterialTheme.typography.bodyMedium)
                        if (fat != null) {
                            Spacer(Modifier.height(4.dp))
                            Text("Жировая масса", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            Text((fatKg?.let { String.format(Locale.getDefault(), "%.1f кг", it) } ?: "—") + " · " + String.format(Locale.getDefault(), "%.1f %%", fat.value) + " от веса", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                            Text("Ориентир для профиля: $gender, " + (age?.let { "$it лет" } ?: "возраст не указан") + ".", color = Ink.copy(alpha = 0.82f), style = MaterialTheme.typography.bodyMedium)
                            if (fatReference != null) {
                                val status = when {
                                    fat.value < fatReference.start -> "Ниже ориентировочного диапазона"
                                    fat.value <= fatReference.endInclusive -> "В ориентировочном диапазоне"
                                    else -> "Выше ориентировочного диапазона"
                                }
                                Text(status + ": " + fatReference.start.toInt() + "–" + fatReference.endInclusive.toInt() + " %", color = if (fat.value in fatReference) Green else AccentBlue, fontWeight = FontWeight.SemiBold)
                            } else Text("Добавь возраст через Профиль → + → Возраст, чтобы подобрать возрастной диапазон.", color = Ink.copy(alpha = 0.82f), style = MaterialTheme.typography.bodyMedium)
                            Text("Диапазоны ориентировочные, не медицинский диагноз; биоимпеданс зависит от условий измерения.", color = Muted, style = MaterialTheme.typography.bodySmall)
                        } else Text("Добавь процент жира, чтобы оценить жировую массу.", color = Ink.copy(alpha = 0.82f), style = MaterialTheme.typography.bodyMedium)
                        if (muscle != null) {
                            Spacer(Modifier.height(4.dp))
                            Text("Мышечная масса", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            Text(String.format(Locale.getDefault(), "%.1f кг", muscle.value) + (musclePercent?.let { " · " + String.format(Locale.getDefault(), "%.1f %%", it) + " от веса" } ?: ""), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                            val muscleTrend = when {
                                muscleDelta == null -> "Для оценки динамики нужны минимум два измерения мышечной массы."
                                muscleDelta > 0.2 -> "По истории мышечная масса выросла на " + String.format(Locale.getDefault(), "%.1f кг", muscleDelta) + "."
                                muscleDelta < -0.2 -> "По истории мышечная масса снизилась на " + String.format(Locale.getDefault(), "%.1f кг", -muscleDelta) + "."
                                else -> "По истории мышечная масса практически не изменилась."
                            }
                            Text(muscleTrend, color = if (muscleDelta != null && muscleDelta > 0.2) Green else Ink.copy(alpha = 0.82f), style = MaterialTheme.typography.bodyMedium)
                            
                        } else Text("Добавь мышечную массу, чтобы видеть её долю в весе и изменение по истории.", color = Ink.copy(alpha = 0.82f), style = MaterialTheme.typography.bodyMedium)
                        val deltas = mutableListOf<String>()
                        weightDelta?.let { deltas.add("вес " + (if (it > 0) "+" else "") + String.format(Locale.getDefault(), "%.1f кг", it)) }
                        fatDelta?.let { deltas.add("жир " + (if (it > 0) "+" else "") + String.format(Locale.getDefault(), "%.1f п.п.", it)) }
                        muscleDelta?.let { deltas.add("мышцы " + (if (it > 0) "+" else "") + String.format(Locale.getDefault(), "%.1f кг", it)) }
                        if (deltas.isNotEmpty()) Text("Изменение за всю историю: " + deltas.joinToString(" · "), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Динамика", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(30 to "1 мес", 90 to "3 мес", 365 to "1 год", 0 to "Всё").forEach { (days, label) ->
                                FilterChip(selected = period == days, onClick = { period = days }, label = { Text(label) })
                            }
                        }
                        keys.forEach { key ->
                            val rows = histories[key].orEmpty()
                            Text(key, color = Muted, style = MaterialTheme.typography.labelMedium)
                            if (rows.isEmpty()) Text("Нет измерений за период", color = Muted)
                            else {
                                Text(metricDisplayValue(key, rows.last(), units), fontWeight = FontWeight.Bold)
                                MetricHistoryChart(rows)
                                TextButton(onClick = { onOpenHistory(key) }) { Text("Подробная история", color = AccentBlue) }
                            }
                        }
                    }
                }
            }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("История измерений", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                        val rows = metrics.filter { it.metricKey in keys }.sortedByDescending { it.effectiveAt }
                        if (rows.isEmpty()) Text("История пока пуста.", color = Muted)
                        rows.forEach { point ->
                            Row(Modifier.fillMaxWidth().clickable { onOpenHistory(point.metricKey) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(point.metricKey, fontWeight = FontWeight.Medium)
                                    Text(DateTimeFormatter.ofPattern("dd.MM.yyyy").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(point.effectiveAt)), color = Muted, style = MaterialTheme.typography.labelSmall)
                                }
                                Text(formatMetricNumber(point.value, point.unit), fontWeight = FontWeight.SemiBold)
                            }
                            HorizontalDivider(color = Muted.copy(alpha = 0.14f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BodyValueRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), color = Muted)
        Text(value, fontWeight = FontWeight.SemiBold)
    }
    HorizontalDivider(color = Muted.copy(alpha = 0.14f))
}

@Composable
private fun BodyTrendCard(
    histories: Map<String, List<ProfileMetricEntity>>,
    units: DisplayUnits,
    period: Int,
    onPeriod: (Int) -> Unit,
    onOpenHistory: (String) -> Unit
) {
    Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Динамика", modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold)
                listOf(30 to "1 мес", 90 to "3 мес", 365 to "1 год", 0 to "Всё").forEach { (days, label) ->
                    TextButton(onClick = { onPeriod(days) }, contentPadding = PaddingValues(horizontal = 5.dp)) {
                        Text(label, color = if (period == days) AccentPurple else Muted, fontWeight = if (period == days) FontWeight.Bold else FontWeight.Normal)
                    }
                }
            }
            listOf("Вес", "Процент жира", "Мышечная масса").forEach { key ->
                val history = histories[key].orEmpty()
                Row(Modifier.fillMaxWidth().clickable { onOpenHistory(key) }, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(key, color = Muted, style = MaterialTheme.typography.labelSmall)
                        Text(history.lastOrNull()?.let { metricDisplayValue(key, it, units) } ?: "Нет данных", fontWeight = FontWeight.Bold)
                    }
                    Text("История ›", color = AccentPurple, style = MaterialTheme.typography.labelSmall)
                }
                if (history.isNotEmpty()) MetricHistoryChart(history)
            }
        }
    }
}

@Composable
private fun BodyAnalysisLine(label: String, history: List<ProfileMetricEntity>) {
    val first = history.firstOrNull()
    val last = history.lastOrNull()
    val delta = if (first != null && last != null && history.size > 1) last.value - first.value else null
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        Text(last?.let { formatMetricNumber(it.value, it.unit) } ?: "Нет данных", fontWeight = FontWeight.SemiBold)
        if (delta != null) {
            Spacer(Modifier.width(8.dp))
            Text((if (delta > 0) "+" else "") + String.format(Locale.getDefault(), "%.1f", delta), color = if ((label == "Мышечная масса" && delta > 0) || (label != "Мышечная масса" && delta < 0)) Green else Muted, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun DashboardKpiCard(key: String, history: List<ProfileMetricEntity>, units: DisplayUnits) {
    val latest = history.lastOrNull()
    Card(Modifier.width(164.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(key, color = Muted, style = MaterialTheme.typography.labelMedium, maxLines = 1)
            Text(latest?.let { metricDisplayValue(key, it, units) } ?: "—", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge, maxLines = 1)
            if (history.size > 1) MetricSparkline(history)
            else Text(if (latest == null) "Нет данных" else "Последнее значение", color = Muted, style = MaterialTheme.typography.labelSmall)
        }
    }
}

private fun metricDisplayValue(key: String, point: ProfileMetricEntity, units: DisplayUnits): String = when (key) {
    "Продолжительность сна" -> "${point.value.toInt() / 60} ч ${point.value.toInt() % 60} мин"
    "Пороговый темп" -> "${point.value.toInt() / 60}:${(point.value.toInt() % 60).toString().padStart(2, '0')} мин/км"
    "Рекорд 1 km", "Рекорд 5 km", "Рекорд 10 km", "Рекорд Half Marathon", "Рекорд Marathon" -> "${point.value.toInt() / 60}:${(point.value.toInt() % 60).toString().padStart(2, '0')}"
    "Вес" -> String.format(Locale.getDefault(), "%.1f %s", if (units.weight == "фунты") point.value * KG_TO_POUNDS else point.value, units.weight)
    else -> String.format(Locale.getDefault(), if (point.value % 1.0 == 0.0) "%.0f %s" else "%.1f %s", point.value, point.unit)
}

@Composable
private fun MetricSparkline(history: List<ProfileMetricEntity>, modifier: Modifier = Modifier.fillMaxWidth()) {
    Canvas(modifier.height(38.dp)) {
        val points = history.takeLast(8).map { it.value }
        val min = points.minOrNull() ?: 0.0
        val max = points.maxOrNull() ?: 1.0
        val range = (max - min).takeIf { it > 0.0 } ?: 1.0
        val coords = points.mapIndexed { index, value ->
            Offset(if (points.size == 1) size.width / 2 else index * size.width / (points.size - 1), size.height - ((value - min) / range).toFloat() * (size.height - 8.dp.toPx()) - 4.dp.toPx())
        }
        coords.zipWithNext().forEach { (a, b) -> drawLine(Green, a, b, 2.5.dp.toPx(), cap = StrokeCap.Round) }
        coords.forEach { drawCircle(Green, 3.dp.toPx(), it) }
    }
}

@Composable
private fun MetricGroupCard(
    title: String,
    metrics: List<ProfileMetricEntity>,
    keys: List<String>,
    units: DisplayUnits,
    onAdd: () -> Unit,
    onOpenDetails: (String) -> Unit
) {
    Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            keys.forEach { key ->
                MetricValueRow(key, metrics.filter { it.metricKey == key }.sortedBy { it.effectiveAt }, units, onOpenDetails)
            }
            // Добавление показателей вынесено в верхнюю панель профиля.
        }
    }
}

private fun isRunBikeMetric(key: String): Boolean =
    key in setOf(
        "VO₂max", "Уровень бега", "Пороговый темп",
        "Рекорд 1 km", "Рекорд 5 km", "Рекорд 10 km", "Рекорд Half Marathon", "Рекорд Marathon",
        "Мощность 1 мин", "Мощность 5 мин", "Мощность 10 мин", "Мощность 20 мин",
        "Мощность 30 мин", "Мощность 60 мин", "FTP"
    )

private fun isLowerBetterMetric(key: String): Boolean =
    key == "Пороговый темп" || key.startsWith("Рекорд ")

private fun metricTrend(valueDelta: Double, key: String): Triple<String, Boolean, Boolean> {
    val improved = if (isLowerBetterMetric(key)) valueDelta < 0 else valueDelta > 0
    val arrow = if (improved) "↑" else if (valueDelta == 0.0) "→" else "↓"
    return Triple(arrow, improved, valueDelta == 0.0)
}

private fun isPerformanceRecord(key: String): Boolean = isRunBikeMetric(key)

@Composable
private fun MetricValueRow(key: String, history: List<ProfileMetricEntity>, units: DisplayUnits, onOpenDetails: (String) -> Unit) {
    val latest = history.lastOrNull()
    val valueText = latest?.let { metricDisplayValue(key, it, units) } ?: "Не указано"
    val isRecord = isPerformanceRecord(key)
    val canOpen = history.isNotEmpty() && !isRecord
    Column(
        Modifier.fillMaxWidth()
            .then(if (canOpen) Modifier.clickable { onOpenDetails(key) } else Modifier)
            .padding(vertical = 7.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(key, fontWeight = FontWeight.Medium)
                Text(valueText, color = if (latest == null) Muted else Ink, style = MaterialTheme.typography.bodyMedium)
                latest?.let {
                    val sourceLabel = if (it.source == "COROS") "COROS" else "Ручной ввод"
                    Text(
                        sourceLabel + " · " + DateTimeFormatter.ofPattern("dd.MM.yyyy")
                            .withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(it.effectiveAt)),
                        color = Muted,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
            if (isRecord && history.size > 1) {
                val delta = history.last().value - history[history.lastIndex - 1].value
                val (arrow, improved, unchanged) = metricTrend(delta, key)
                Text(
                    "$arrow ${String.format(Locale.getDefault(), "%.1f", kotlin.math.abs(delta))}",
                    color = if (unchanged) Muted else if (improved) Green else AccentRed,
                    fontWeight = FontWeight.Bold
                )
            } else if (canOpen && history.size > 1) {
                MetricSparkline(history, Modifier.width(104.dp))
            } else if (canOpen) {
                Text("›", color = Muted, style = MaterialTheme.typography.titleLarge)
            }
        }
    }
    HorizontalDivider(color = Muted.copy(alpha = 0.16f))
}

@Composable
private fun MetricHistoryScreen(
    key: String,
    history: List<ProfileMetricEntity>,
    units: DisplayUnits,
    onBack: () -> Unit
) {
    var period by remember { mutableIntStateOf(30) }
    val now = System.currentTimeMillis()
    val visible = history.filter { it.effectiveAt >= now - period.toLong() * 24L * 60L * 60L * 1000L }.sortedBy { it.effectiveAt }
    val values = visible.map { it.value }
    val unit = visible.lastOrNull()?.unit.orEmpty()
    val minValue = values.minOrNull()
    val maxValue = values.maxOrNull()
    val average = values.takeIf { it.isNotEmpty() }?.average()
    Column(Modifier.fillMaxSize().background(Bg)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ Назад") }
            Text(key, modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            Spacer(Modifier.width(64.dp))
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(7 to "7 дней", 30 to "30 дней").forEach { (days, label) ->
                        FilterChip(selected = period == days, onClick = { period = days }, label = { Text(label) })
                    }
                }
            }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Сводка за период", fontWeight = FontWeight.Bold)
                        if (visible.isEmpty()) Text("За выбранный период измерений нет.", color = Muted)
                        else {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                MetricStat("Минимум", formatMetricNumber(minValue!!, unit))
                                MetricStat("Среднее", formatMetricNumber(average!!, unit))
                                MetricStat("Максимум", formatMetricNumber(maxValue!!, unit))
                            }
                            MetricHistoryChart(visible)
                        }
                    }
                }
            }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("История измерений", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Дата", modifier = Modifier.weight(1f), color = Muted, style = MaterialTheme.typography.labelMedium)
                            Text("Значение", modifier = Modifier.weight(1f), color = Muted, textAlign = TextAlign.End, style = MaterialTheme.typography.labelMedium)
                            Text("Источник", modifier = Modifier.weight(0.8f), color = Muted, textAlign = TextAlign.End, style = MaterialTheme.typography.labelMedium)
                        }
                        HorizontalDivider(color = Muted.copy(alpha = 0.2f))
                        if (visible.isEmpty()) Text("Нет записей", color = Muted)
                        visible.asReversed().forEachIndexed { index, point ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(DateTimeFormatter.ofPattern("dd.MM.yy").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(point.effectiveAt)), modifier = Modifier.weight(1f), color = Muted)
                                Text(formatMetricNumber(point.value, point.unit), modifier = Modifier.weight(1f), textAlign = TextAlign.End, fontWeight = FontWeight.SemiBold)
                                Text(if (point.source == "COROS") "COROS" else "Вручную", modifier = Modifier.weight(0.8f), textAlign = TextAlign.End, color = Muted, style = MaterialTheme.typography.bodySmall)
                            }
                            if (index != visible.lastIndex) HorizontalDivider(color = Muted.copy(alpha = 0.12f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricStat(label: String, value: String) {
    Column(Modifier.widthIn(min = 72.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = Muted, style = MaterialTheme.typography.labelSmall)
        Text(value, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun formatMetricNumber(value: Double, unit: String): String =
    if (unit.isBlank()) String.format(Locale.getDefault(), if (value % 1.0 == 0.0) "%.0f" else "%.1f", value)
    else String.format(Locale.getDefault(), if (value % 1.0 == 0.0) "%.0f %s" else "%.1f %s", value, unit)

@Composable
private fun MetricHistoryChart(history: List<ProfileMetricEntity>) {
    if (history.isEmpty()) return
    val sorted = history.sortedBy { it.effectiveAt }
    val min = sorted.minOf { it.value }
    val max = sorted.maxOf { it.value }
    val range = (max - min).takeIf { it > 0.0 } ?: 1.0
    val dateFormatter = DateTimeFormatter.ofPattern("dd.MM").withZone(ZoneId.systemDefault())
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(Modifier.fillMaxWidth().height(190.dp)) {
            val left = 42.dp.toPx()
            val right = 8.dp.toPx()
            val top = 12.dp.toPx()
            val bottom = 26.dp.toPx()
            val plotWidth = size.width - left - right
            val plotHeight = size.height - top - bottom
            val coords = sorted.mapIndexed { index, point ->
                Offset(left + if (sorted.size == 1) plotWidth / 2f else index * plotWidth / (sorted.size - 1), top + plotHeight - ((point.value - min) / range).toFloat() * plotHeight)
            }
            val labelPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.GRAY; textSize = 10.dp.toPx() }
            for (step in 0..3) {
                val y = top + plotHeight * step / 3f
                drawLine(Muted.copy(alpha = 0.18f), Offset(left, y), Offset(size.width - right, y), 1.dp.toPx())
                val v = max - (max - min) * step / 3.0
                drawContext.canvas.nativeCanvas.drawText(String.format(Locale.getDefault(), "%.1f", v), 0f, y + 4.dp.toPx(), labelPaint)
            }
            for (i in 0 until coords.lastIndex) drawLine(Green, coords[i], coords[i + 1], 3.dp.toPx(), cap = StrokeCap.Round)
            coords.forEach { drawCircle(Green, 4.dp.toPx(), it); drawCircle(Panel, 1.8.dp.toPx(), it) }
            val labels = listOf(0, sorted.lastIndex / 2, sorted.lastIndex).distinct()
            labels.forEach { index ->
                drawContext.canvas.nativeCanvas.drawText(dateFormatter.format(Instant.ofEpochMilli(sorted[index].effectiveAt)), coords[index].x - 15.dp.toPx(), size.height - 4.dp.toPx(), labelPaint)
            }
        }
        Text("Все точки соответствуют фактическим измерениям.", color = Muted, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun SettingsScreen(
    units: DisplayUnits,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    onUnitsChange: (DisplayUnits) -> Unit,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
    corosConnected: Boolean,
    corosLoginLoading: Boolean,
    onConnectCoros: () -> Unit,
    onDisconnectCoros: () -> Unit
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
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Оформление", fontWeight = FontWeight.Bold)
                    Text("Тема приложения", color = Muted, style = MaterialTheme.typography.bodySmall)
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        ThemeMode.entries.forEachIndexed { index, mode ->
                            SegmentedButton(
                                selected = themeMode == mode,
                                onClick = { onThemeModeChange(mode) },
                                shape = SegmentedButtonDefaults.itemShape(index, ThemeMode.entries.size)
                            ) { Text(mode.title, maxLines = 1) }
                        }
                    }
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
                    Text("COROS", fontWeight = FontWeight.Bold)
                    Text(if (corosConnected) "Аккаунт подключён" else "Подключи аккаунт для синхронизации тренировок", color = Muted, style = MaterialTheme.typography.bodySmall)
                    if (corosConnected) {
                        OutlinedButton(onClick = onDisconnectCoros, modifier = Modifier.fillMaxWidth()) { Text("Отключить COROS") }
                    } else {
                        Button(
                            onClick = onConnectCoros,
                            enabled = !corosLoginLoading,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (corosLoginLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(Modifier.width(10.dp))
                                Text("Подключение...")
                            } else {
                                Text("Подключить COROS")
                            }
                        }
                    }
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
    var rpe by remember { mutableStateOf<Int?>(null) }
    var notes by remember { mutableStateOf("") }
    var dateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    val initialLocalDateTime = Instant.ofEpochMilli(dateMillis).atZone(ZoneId.systemDefault())
    val datePickerState = rememberDatePickerState(initialSelectedDateMillis = dateMillis)
    val timePickerState = rememberTimePickerState(
        initialHour = initialLocalDateTime.hour,
        initialMinute = initialLocalDateTime.minute,
        is24Hour = true
    )
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Новая тренировка") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { showDatePicker = true }, modifier = Modifier.weight(1f)) {
                    Text("Дата: " + DateTimeFormatter.ofPattern("dd.MM.yyyy").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(dateMillis)))
                }
                OutlinedButton(onClick = { showTimePicker = true }, modifier = Modifier.weight(1f)) {
                    Text("Время: " + DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(dateMillis)))
                }
            }
            sports.forEach { s -> Row(verticalAlignment = Alignment.CenterVertically) { RadioButton(selected = sport == s, onClick = { sport = s }); Text(s) } }
            OutlinedTextField(duration, { duration = it.filter(Char::isDigit) }, label = { Text("Активное время, мин") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
            OutlinedTextField(distance, { distance = it.filter { c -> c.isDigit() || c == '.' || c == ',' } }, label = { Text("Дистанция, ${distanceUnit(sport, units)} (если есть)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
            OutlinedTextField(hr, { hr = it.filter(Char::isDigit) }, label = { Text("Средний пульс (если есть)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = rpe != null, onCheckedChange = { enabled -> rpe = if (enabled) 5 else null })
                Text(if (rpe == null) "Указать RPE" else "RPE: $rpe/10")
            }
            rpe?.let { value ->
                Slider(value = value.toFloat(), onValueChange = { rpe = it.toInt() }, valueRange = 1f..10f, steps = 8)
            }
            OutlinedTextField(notes, { notes = it }, label = { Text("Заметка") })
        }
    }, confirmButton = { TextButton(onClick = {
        onSave(sport, dateMillis, duration.toIntOrNull() ?: 0, distance.replace(',', '.').toDoubleOrNull() ?: 0.0, hr.toIntOrNull() ?: 0, rpe, notes)
    }) { Text("Сохранить") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } })
    if (showDatePicker) DatePickerDialog(
        onDismissRequest = { showDatePicker = false },
        confirmButton = { TextButton(onClick = {
            datePickerState.selectedDateMillis?.let { selected ->
                val zone = ZoneId.systemDefault()
                val selectedDate = Instant.ofEpochMilli(selected).atZone(ZoneOffset.UTC).toLocalDate()
                val currentTime = Instant.ofEpochMilli(dateMillis).atZone(zone).toLocalTime()
                dateMillis = selectedDate.atTime(currentTime).atZone(zone).toInstant().toEpochMilli()
            }
            showDatePicker = false
        }) { Text("Выбрать") } },
        dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Отмена") } }
    ) { DatePicker(state = datePickerState) }
    if (showTimePicker) AlertDialog(
        onDismissRequest = { showTimePicker = false },
        title = { Text("Время тренировки") },
        text = { TimePicker(state = timePickerState) },
        confirmButton = { TextButton(onClick = {
            val zone = ZoneId.systemDefault()
            val localDate = Instant.ofEpochMilli(dateMillis).atZone(zone).toLocalDate()
            dateMillis = localDate.atTime(timePickerState.hour, timePickerState.minute).atZone(zone).toInstant().toEpochMilli()
            showTimePicker = false
        }) { Text("Выбрать") } },
        dismissButton = { TextButton(onClick = { showTimePicker = false }) { Text("Отмена") } }
    )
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddMetricDialog(onDismiss: () -> Unit, onSave: (String, Double, String) -> Unit) {
    var key by remember { mutableStateOf("Вес") }
    var value by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    val units = LocalDisplayUnits.current
    val catalog = listOf(
        "Параметры тела" to listOf("Вес" to units.weight, "Рост" to "см", "Возраст" to "лет", "Процент жира" to "%", "Мышечная масса" to "кг", "Размер ноги" to "EU"),
        "Сердце" to listOf("Пульс в покое" to "уд/мин", "Средний пульс за день" to "уд/мин", "Максимальный пульс за день" to "уд/мин", "HRV" to "мс", "Пороговый пульс" to "уд/мин", "Максимальный пульс" to "уд/мин"),
        "Сон и восстановление" to listOf("Продолжительность сна" to "мин", "Оценка сна" to "балл", "Глубокий сон" to "%", "Лёгкий сон" to "%", "REM-сон" to "%", "Стресс" to "балл"),
        "Бег" to listOf("VO₂max" to "мл/кг/мин", "Уровень бега" to "балл", "Пороговый темп" to "сек/км", "Рекорд 1 km" to "сек", "Рекорд 5 km" to "сек", "Рекорд 10 km" to "сек", "Рекорд Half Marathon" to "сек", "Рекорд Marathon" to "сек"),
        "Велосипед" to listOf("Мощность 1 мин" to "Вт", "Мощность 5 мин" to "Вт", "Мощность 10 мин" to "Вт", "Мощность 20 мин" to "Вт", "Мощность 30 мин" to "Вт", "Мощность 60 мин" to "Вт", "FTP" to "Вт")
    )
    val selected = catalog.flatMap { it.second }.firstOrNull { it.first == key }
    val unit = selected?.second.orEmpty()
    val filtered = catalog.mapNotNull { (group, options) ->
        val matches = options.filter { it.first.contains(search.trim(), ignoreCase = true) }
        if (matches.isEmpty()) null else group to matches
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Добавить показатель") },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = key,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Показатель") },
                        trailingIcon = { TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "▲" else "▼") } },
                        modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded },
                        singleLine = true
                    )
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, modifier = Modifier.widthIn(min = 280.dp, max = 340.dp).heightIn(max = 390.dp)) {
                        Column(Modifier.fillMaxWidth().padding(8.dp)) {
                            OutlinedTextField(search, { search = it }, label = { Text("Поиск показателя") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
                                filtered.forEach { (group, options) ->
                                    Text(group, color = AccentBlue, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 10.dp, top = 10.dp, bottom = 4.dp))
                                    options.forEach { (label, _) ->
                                        DropdownMenuItem(text = { Text(label) }, onClick = { key = label; search = ""; expanded = false })
                                    }
                                }
                                if (filtered.isEmpty()) Text("Ничего не найдено", Modifier.padding(12.dp), color = Muted)
                            }
                        }
                    }
                }
                Text("Единица измерения: $unit", color = Muted, style = MaterialTheme.typography.labelSmall)
                OutlinedTextField(value, { value = it.filter { c -> c.isDigit() || c == '.' || c == ',' } }, label = { Text("Значение ($unit)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(enabled = value.isNotBlank(), onClick = {
            value.replace(',', '.').toDoubleOrNull()?.let {
                val canonical = if (key == "Вес" && units.weight == "фунты") it / KG_TO_POUNDS else it
                onSave(key, canonical, if (key == "Вес") "кг" else unit)
            }
        }) { Text("Сохранить") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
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
private fun StatisticsDonutCard(
    title: String,
    values: List<Pair<String, Float>>,
    centerValue: String,
    centerUnit: String = "",
    legend: List<Pair<String, String>>,
    emptyMessage: String = "Пока нет данных"
) {
    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, modifier = Modifier.fillMaxWidth(), fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(20.dp))
            if (values.isEmpty()) {
                Text(emptyMessage, modifier = Modifier.fillMaxWidth(), color = Muted)
            } else {
                Box(Modifier.size(184.dp), contentAlignment = Alignment.Center) {
                    DonutChart(values.map { it.second }, Modifier.fillMaxSize(), values.map { sportColor(it.first) })
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(centerValue, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        if (centerUnit.isNotBlank()) Text(centerUnit, color = Muted, style = MaterialTheme.typography.labelSmall)
                    }
                }
                Spacer(Modifier.height(20.dp))
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    legend.forEach { (sport, value) -> SportLegendRow(sport, value, sportColor(sport)) }
                }
            }
        }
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
        val stroke = 22.dp.toPx()
        val diameter = size.minDimension - stroke
        val topLeft = androidx.compose.ui.geometry.Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
        val arcSize = androidx.compose.ui.geometry.Size(diameter, diameter)
        var angle = -90f
        values.forEachIndexed { i, value ->
            val sweep = value / total * 360f
            val color = if (colors.isNotEmpty()) colors[i % colors.size]
                else listOf(AccentBlue, Green, AccentYellow, AccentPurple)[i % 4]
            drawArc(color, angle, sweep, false, topLeft, arcSize, style = Stroke(width = stroke, cap = StrokeCap.Butt))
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
private fun SimpleLineChart(
    values: List<Float>,
    labels: List<String>,
    modifier: Modifier = Modifier,
    stepLine: Boolean = false,
    timestamps: List<Long>? = null,
    forecastFromIndex: Int? = null
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Canvas(Modifier.weight(1f).fillMaxWidth()) {
            if (values.size < 2) return@Canvas
            val left = 34.dp.toPx()
            val right = 10.dp.toPx()
            val top = 10.dp.toPx()
            val bottom = 8.dp.toPx()
            val maxValue = (values.maxOrNull() ?: 1f).let { if (it <= 0f) 1f else it * 1.12f }
            val plotWidth = (size.width - left - right).coerceAtLeast(1f)
            val plotHeight = (size.height - top - bottom).coerceAtLeast(1f)
            val native = drawContext.canvas.nativeCanvas
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.rgb(145, 151, 145)
                textSize = 10.dp.toPx()
                textAlign = android.graphics.Paint.Align.RIGHT
            }
            for (step in 0..3) {
                val y = top + plotHeight - plotHeight * step / 3f
                drawLine(Muted.copy(alpha = 0.22f), androidx.compose.ui.geometry.Offset(left, y), androidx.compose.ui.geometry.Offset(size.width-right, y), 1.dp.toPx())
                native.drawText(String.format(Locale.getDefault(), "%.0f", maxValue * step / 3f), left-6.dp.toPx(), y+3.dp.toPx(), paint)
            }
            val xValues = timestamps?.takeIf { it.size == values.size }?.map { it.toDouble() }
                ?: values.indices.map { it.toDouble() }
            val minX = xValues.first()
            val maxX = xValues.last().takeIf { it > minX } ?: (minX + 1.0)
            val points = values.mapIndexed { index, value ->
                androidx.compose.ui.geometry.Offset(
                    left + plotWidth * ((xValues[index] - minX) / (maxX - minX)).toFloat(),
                    top + plotHeight - (value / maxValue) * plotHeight
                )
            }
            for (i in 0 until points.lastIndex) {
                val isForecast = forecastFromIndex != null && i >= forecastFromIndex
                val lineColor = if (isForecast) AccentYellow else Green
                val dash = if (isForecast) androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 5.dp.toPx())) else null
                if (stepLine && !isForecast) {
                    val corner = androidx.compose.ui.geometry.Offset(points[i + 1].x, points[i].y)
                    drawLine(lineColor, points[i], corner, strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Butt)
                    drawLine(lineColor, corner, points[i + 1], strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Butt)
                } else {
                    drawLine(lineColor, points[i], points[i + 1], strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round, pathEffect = dash)
                }
            }
            points.forEachIndexed { index, point ->
                drawCircle(if (forecastFromIndex != null && index > forecastFromIndex) AccentYellow else Green, 3.5.dp.toPx(), point)
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 34.dp, end = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            labels.forEach { Text(it, color = Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
        }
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

private fun exportProgressImage(context: Context, workouts: List<WorkoutEntity>, currentMonth: YearMonth, units: DisplayUnits) {
    runCatching {
        val previousMonth = currentMonth.minusMonths(1)
        val zone = ZoneId.systemDefault()
        val current = workouts.filter { YearMonth.from(Instant.ofEpochMilli(it.startTime).atZone(zone)) == currentMonth }
        val previous = workouts.filter { YearMonth.from(Instant.ofEpochMilli(it.startTime).atZone(zone)) == previousMonth }
        val history = (5 downTo 0).map { currentMonth.minusMonths(it.toLong()) }
        val historyHours = history.map { m -> workouts.filter { YearMonth.from(Instant.ofEpochMilli(it.startTime).atZone(zone)) == m }.sumOf { it.activeSeconds.coerceAtLeast(0) } / 3600f }
        fun fmt(v: Double) = String.format(Locale.getDefault(), "%.1f", v)
        fun avgHr(rows: List<WorkoutEntity>): Double? {
            val valid = rows.filter { it.avgHeartRate != null && it.activeSeconds > 0 }
            return valid.takeIf { it.isNotEmpty() }?.let { list -> list.sumOf { it.avgHeartRate!!.toLong() * it.activeSeconds }.toDouble() / list.sumOf { it.activeSeconds } }
        }
        val currentHr = avgHr(current)
        val previousHr = avgHr(previous)
        val currentRpe = current.mapNotNull { it.rpe }.takeIf { it.isNotEmpty() }?.average()
        val previousRpe = previous.mapNotNull { it.rpe }.takeIf { it.isNotEmpty() }?.average()
        val width = 1080
        val height = 2280
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = NativeCanvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val ink = android.graphics.Color.rgb(37,42,39)
        val muted = android.graphics.Color.rgb(115,122,115)
        val panel = android.graphics.Color.rgb(250,251,248)
        val blue = android.graphics.Color.rgb(128,190,255)
        val green = android.graphics.Color.rgb(114,184,138)
        val red = android.graphics.Color.rgb(228,93,98)
        val purple = android.graphics.Color.rgb(128,93,151)
        canvas.drawColor(android.graphics.Color.rgb(240,242,237))
        fun text(value: String, x: Float, y: Float, size: Float, color: Int = ink, bold: Boolean = false) {
            paint.color=color; paint.textSize=size; paint.typeface=android.graphics.Typeface.create("sans-serif", if(bold) 1 else 0); paint.style=Paint.Style.FILL
            canvas.drawText(value,x,y,paint)
        }
        fun card(top: Float, bottom: Float) {
            paint.color=panel; paint.style=Paint.Style.FILL
            canvas.drawRoundRect(RectF(36f,top,1044f,bottom),28f,28f,paint)
        }
        fun monthLabel(m: YearMonth) = m.format(DateTimeFormatter.ofPattern("LLLL yyyy",Locale("ru"))).replaceFirstChar { it.uppercase(Locale("ru")) }
        text("RIGEQY  ·  ПРОГРЕСС",56f,76f,30f,red,true)
        text(monthLabel(currentMonth),56f,145f,48f,ink,true)
        text("Сравнение с " + monthLabel(previousMonth),56f,190f,27f,muted)
        val metrics = listOf(
            Triple("Тренировки",current.size.toDouble(),previous.size.toDouble()),
            Triple("Активное время",current.sumOf { it.activeSeconds.coerceAtLeast(0) } / 3600.0,previous.sumOf { it.activeSeconds.coerceAtLeast(0) } / 3600.0),
            Triple("Силовые",current.count { it.sport=="Силовая" }.toDouble(),previous.count { it.sport=="Силовая" }.toDouble())
        )
        var top=225f
        metrics.forEach { (name,now,before) ->
            card(top,top+145f)
            text(name,66f,top+48f,27f,muted,true)
            val unit=if(name=="Активное время") " ч" else " шт."
            text(fmt(now)+unit,66f,top+105f,42f,ink,true)
            val delta=now-before
            text(String.format(Locale.getDefault(),"%+.1f",delta)+unit+" к предыдущему месяцу",490f,top+96f,23f,if(delta>=0) green else red,true)
            top+=160f
        }
        card(top,top+620f)
        text("Активное время по видам спорта",66f,top+55f,30f,ink,true)
        text(previousMonth.month.getDisplayName(java.time.format.TextStyle.SHORT,Locale("ru")),66f,top+100f,20f,blue,true)
        text(currentMonth.month.getDisplayName(java.time.format.TextStyle.SHORT,Locale("ru")),280f,top+100f,20f,green,true)
        val sportList=listOf("Велосипед","Бег","Силовая","Плавание")
        val maxSec=sportList.maxOf { sport -> maxOf(current.filter{it.sport==sport}.sumOf{it.activeSeconds},previous.filter{it.sport==sport}.sumOf{it.activeSeconds}) }.coerceAtLeast(1)
        sportList.forEachIndexed { index,sport ->
            val y=top+145f+index*115f
            text(sport,66f,y,25f,ink,true)
            val before=previous.filter{it.sport==sport}.sumOf{it.activeSeconds}
            val now=current.filter{it.sport==sport}.sumOf{it.activeSeconds}
            listOf(before to blue,now to green).forEachIndexed { row,pair ->
                val yy=y+18f+row*34f
                paint.color=android.graphics.Color.rgb(232,233,226)
                canvas.drawRoundRect(RectF(280f,yy,930f,yy+18f),9f,9f,paint)
                paint.color=pair.second
                canvas.drawRoundRect(RectF(280f,yy,280f+650f*pair.first.toFloat()/maxSec,yy+18f),9f,9f,paint)
                text((pair.first/3600).toString()+" ч "+(pair.first%3600/60)+" мин",940f,yy+16f,18f,muted)
            }
        }
        top+=660f
        card(top,top+230f)
        text("Дистанция по видам спорта",66f,top+52f,30f,ink,true)
        listOf("Бег","Велосипед","Плавание").forEachIndexed { i,sport ->
            val now=distanceValue(current.filter{it.sport==sport}.sumOf{it.distanceMeters?:0.0},sport,units)
            val before=distanceValue(previous.filter{it.sport==sport}.sumOf{it.distanceMeters?:0.0},sport,units)
            val unit=distanceUnit(sport,units)
            text(sport+": "+fmt(now)+" / "+fmt(before)+" "+unit,66f,top+108f+i*48f,23f,muted)
            text(String.format(Locale.getDefault(),"%+.1f",now-before),850f,top+108f+i*48f,23f,if(now>=before) blue else purple,true)
        }
        top+=250f
        card(top,top+190f)
        text("Интенсивность и нагрузка",66f,top+52f,30f,ink,true)
        text("Средний пульс",66f,top+105f,24f,ink,true)
        text("Сейчас: "+(currentHr?.let{fmt(it)} ?: "—")+" уд/мин · ранее: "+(previousHr?.let{fmt(it)} ?: "—")+" уд/мин",66f,top+140f,21f,muted)
        text("Средний RPE: "+(currentRpe?.let{fmt(it)} ?: "—")+"/10 · ранее: "+(previousRpe?.let{fmt(it)} ?: "—")+"/10",66f,top+175f,21f,muted)
        top+=210f
        card(top,top+310f)
        text("Динамика активного времени",66f,top+50f,30f,ink,true)
        val maxHours=historyHours.maxOrNull()?.coerceAtLeast(0.1f) ?: 0.1f
        val plotLeft=120f; val plotTop=top+100f; val plotWidth=830f; val plotHeight=125f
        val points=historyHours.mapIndexed { i,v -> android.graphics.PointF(plotLeft+plotWidth*i/(historyHours.size-1),plotTop+plotHeight-(v/maxHours)*plotHeight) }
        paint.color=muted; paint.strokeWidth=2f; paint.style=Paint.Style.STROKE
        for(step in 0..3) {
            val y=plotTop+plotHeight-plotHeight*step/3f
            canvas.drawLine(plotLeft,y,plotLeft+plotWidth,y,paint)
            text(fmt(maxHours*step/3.0),92f,y+7f,17f,muted)
        }
        paint.color=green; paint.strokeWidth=7f
        for(i in 0 until points.lastIndex) canvas.drawLine(points[i].x,points[i].y,points[i+1].x,points[i+1].y,paint)
        paint.style=Paint.Style.FILL
        points.forEach { canvas.drawCircle(it.x,it.y,9f,paint) }
        history.forEachIndexed { i,m -> text(m.format(DateTimeFormatter.ofPattern("LLL",Locale("ru"))).replaceFirstChar { it.uppercase(Locale("ru")) },plotLeft+plotWidth*i/(history.size-1)-20f,top+280f,18f,muted) }
        val values=android.content.ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME,"Rigeqy-progress-"+currentMonth+".png")
            put(MediaStore.Images.Media.MIME_TYPE,"image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/Rigeqy")
        }
        val uri=context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values) ?: error("Не удалось сохранить изображение")
        context.contentResolver.openOutputStream(uri)?.use { if(!bitmap.compress(Bitmap.CompressFormat.PNG,100,it)) error("Ошибка записи PNG") }
        bitmap.recycle()
        val intent=Intent(Intent.ACTION_SEND).apply { type="image/png"; putExtra(Intent.EXTRA_STREAM,uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        context.startActivity(Intent.createChooser(intent,"Поделиться прогрессом"))
    }.onFailure { android.widget.Toast.makeText(context,"Не удалось экспортировать прогресс: "+it.message,android.widget.Toast.LENGTH_LONG).show() }
}

private fun exportStatisticsImage(context: Context, workouts: List<WorkoutEntity>, month: YearMonth) {
    try {
        val zone = ZoneId.systemDefault()
        val selected = workouts.filter { YearMonth.from(Instant.ofEpochMilli(it.startTime).atZone(zone)) == month }
        val width = 1080
        val margin = 56f
        val cardLeft = 36f
        val cardRight = width - 36f
        val chartHeight = 570f
        val gap = 26f
        val offset = (month.atDay(1).dayOfWeek.value + 6) % 7
        val calendarRows = (offset + month.lengthOfMonth() + 6) / 7
        val calendarHeight = 358f + (calendarRows - 1).coerceAtLeast(0) * 126f
        val height = (190 + calendarHeight + gap + (chartHeight + gap) * 4 + 80).toInt()
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = NativeCanvas(bitmap)
        canvas.drawColor(android.graphics.Color.rgb(240, 242, 237))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val ink = android.graphics.Color.rgb(37, 42, 39)
        val muted = android.graphics.Color.rgb(115, 122, 115)
        val panel = android.graphics.Color.rgb(250, 251, 248)
        val palette = intArrayOf(android.graphics.Color.rgb(128,190,255), android.graphics.Color.rgb(114,184,138), android.graphics.Color.rgb(232,201,109), android.graphics.Color.rgb(146,118,168), android.graphics.Color.rgb(228,154,157))
        fun drawText(value: String, x: Float, y: Float, size: Float, color: Int = ink, bold: Boolean = false) {
            paint.color = color
            paint.textSize = size
            paint.typeface = android.graphics.Typeface.create("sans-serif", if (bold) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
            paint.style = Paint.Style.FILL
            canvas.drawText(value, x, y, paint)
        }
        fun drawCard(top: Float, bottom: Float) {
            paint.color = panel
            paint.style = Paint.Style.FILL
            canvas.drawRoundRect(RectF(cardLeft, top, cardRight, bottom), 28f, 28f, paint)
        }
        val title = month.format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale("ru"))).replaceFirstChar { it.uppercase(Locale("ru")) }
        drawText("RIGEQY  ·  СТАТИСТИКА", margin, 72f, 30f, android.graphics.Color.rgb(228,93,98), true)
        drawText(title, margin, 145f, 54f, ink, true)
        val activeByDay = workouts.filter { it.activeSeconds > 0 }.groupBy { Instant.ofEpochMilli(it.startTime).atZone(zone).toLocalDate() }.mapValues { it.value.sumOf { w -> w.activeSeconds } }
        val minutes = selected.sumOf { it.activeSeconds } / 60
        val calendarTop = 190f
        drawCard(calendarTop, calendarTop + calendarHeight)
        drawText("Активность", 72f, 252f, 34f, ink, true)
        drawText(selected.size.toString() + " тренировок", 780f, 252f, 25f, muted, true)
        drawText((minutes / 60).toString() + " ч " + (minutes % 60).toString() + " мин за месяц", 72f, 316f, 37f, android.graphics.Color.rgb(114,184,138), true)
        val cell = 122f
        val cellGap = 8f
        val gridY = 374f
        listOf("Пн","Вт","Ср","Чт","Пт","Сб","Вс").forEachIndexed { index, label -> drawText(label, 72f + index * (cell + cellGap), gridY, 22f, muted) }
        val maxSeconds = (1..month.lengthOfMonth()).map { activeByDay[month.atDay(it)] ?: 0L }.maxOrNull()?.coerceAtLeast(1L) ?: 1L
        for (day in 1..month.lengthOfMonth()) {
            val index = offset + day - 1
            val x = 72f + (index % 7) * (cell + cellGap)
            val y = gridY + 28f + (index / 7) * 126f
            val seconds = activeByDay[month.atDay(day)] ?: 0L
            val level = if (seconds == 0L) 0 else (1 + (seconds.toDouble() / maxSeconds * 3).toInt()).coerceIn(1,4)
            val shades = intArrayOf(android.graphics.Color.rgb(232,233,226), android.graphics.Color.rgb(211,232,248), android.graphics.Color.rgb(169,211,242), android.graphics.Color.rgb(125,181,225), android.graphics.Color.rgb(70,145,205))
            paint.color = shades[level]
            canvas.drawRoundRect(RectF(x,y,x+cell,y+cell),12f,12f,paint)
            drawText(day.toString(), x + 49f, y + 74f, 27f, if (level >= 3) android.graphics.Color.WHITE else ink, true)
        }
        val countData = sports.mapNotNull { sport -> val count = selected.count { it.sport == sport }; if (count == 0) null else Triple(sport, count.toFloat(), "$count тренировок") }
        val timeData = sports.mapNotNull { sport ->
            val sessions = selected.filter { it.sport == sport && it.activeSeconds > 0 }
            val seconds = sessions.sumOf { it.activeSeconds.toLong() }
            if (sessions.isEmpty()) null else Triple(sport, seconds.toFloat(), "${seconds / 3600} ч ${seconds % 3600 / 60} мин | ${sessions.size} тренировок")
        }
        val hrSessions = selected.filter { it.avgHeartRate != null && it.activeSeconds > 0 }
        val hrData = sports.mapNotNull { sport ->
            val sessions = hrSessions.filter { it.sport == sport }
            if (sessions.isEmpty()) null else {
                val average = sessions.sumOf { it.avgHeartRate!!.toLong() * it.activeSeconds } / sessions.sumOf { it.activeSeconds }
                Triple(sport, average.toFloat(), "$average уд/мин | ${sessions.size} тренировок")
            }
        }
        val rpeData = sports.mapNotNull { sport ->
            val sessions = selected.filter { it.sport == sport && it.rpe != null }
            if (sessions.isEmpty()) null else {
                val average = sessions.mapNotNull { it.rpe }.average()
                Triple(sport, average.toFloat(), String.format(Locale.getDefault(), "%.1f | %d тренировок", average, sessions.size))
            }
        }
        val overallHr = if (hrSessions.isEmpty()) "—" else
            (hrSessions.sumOf { it.avgHeartRate!!.toLong() * it.activeSeconds } / hrSessions.sumOf { it.activeSeconds }).toString()
        val allRpe = selected.mapNotNull { it.rpe }
        val overallRpe = if (allRpe.isEmpty()) "—" else String.format(Locale.getDefault(), "%.1f", allRpe.average())
        val charts = listOf(
            Triple("Распределение тренировок по видам спорта", countData, "${selected.size} тренировок"),
            Triple("Распределение времени по видам спорта", timeData, "${minutes / 60}ч ${minutes % 60}м"),
            Triple("Средний пульс по видам спорта", hrData, overallHr),
            Triple("Распределение нагрузки · RPE", rpeData, overallRpe)
        )
        var top = calendarTop + calendarHeight + gap
        charts.forEach { (chartTitle, values, center) ->
            drawCard(top, top + chartHeight)
            drawText(chartTitle, 72f, top + 54f, 30f, ink, true)
            if (values.isEmpty()) {
                drawText("Нет данных за этот месяц", 72f, top + 130f, 26f, muted)
            } else {
                val total = values.sumOf { it.second.toDouble() }.toFloat().coerceAtLeast(0.001f)
                val bounds = RectF(420f, top + 92f, 660f, top + 332f)
                var angle = -90f
                values.forEach { item ->
                    val sweep = item.second / total * 360f
                    paint.color = palette[sports.indexOf(item.first).coerceAtLeast(0)]
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 32f
                    canvas.drawArc(bounds, angle, sweep, false, paint)
                    angle += sweep
                }
                paint.style = Paint.Style.FILL
                paint.color = ink
                paint.textAlign = Paint.Align.CENTER
                paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
                if (center.endsWith(" тренировок")) {
                    val count = center.removeSuffix(" тренировок")
                    paint.textSize = 34f
                    canvas.drawText(count, 540f, top + 210f, paint)
                    paint.color = muted
                    paint.textSize = 19f
                    paint.typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL)
                    canvas.drawText("тренировок", 540f, top + 239f, paint)
                } else {
                    paint.textSize = 34f
                    canvas.drawText(center, 540f, top + 220f, paint)
                }
                paint.textAlign = Paint.Align.LEFT
                val legendStart = top + 390f
                val legendLeft = 205f
                val labelX = legendLeft + 24f
                val valueRight = width - legendLeft
                values.forEachIndexed { index, item ->
                    val y = legendStart + index * 32f
                    paint.textSize = 22f
                    paint.typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.NORMAL)
                    paint.color = palette[sports.indexOf(item.first).coerceAtLeast(0)]
                    canvas.drawCircle(legendLeft + 8f, y - 7f, 8f, paint)
                    drawText(item.first, labelX, y, 22f, ink)
                    paint.color = muted
                    paint.textAlign = Paint.Align.RIGHT
                    canvas.drawText(item.third, valueRight, y, paint)
                    paint.textAlign = Paint.Align.LEFT
                }
            }
            top += chartHeight + gap
        }
        val content = android.content.ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "Rigeqy-statistics-$month.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Rigeqy")
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, content) ?: error("Не удалось сохранить изображение")
        context.contentResolver.openOutputStream(uri)?.use { stream ->
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) error("Ошибка записи PNG")
        }
        bitmap.recycle()
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Поделиться статистикой"))
    } catch (error: Exception) {
        android.widget.Toast.makeText(context, "Не удалось экспортировать статистику: " + (error.message ?: "ошибка"), android.widget.Toast.LENGTH_LONG).show()
    }
}


private data class BikePowerBest(val watts: Double, val startTime: Long, val workoutId: String)

private data class WorkoutFtpEstimate(val ftp: Double, val startTime: Long, val workoutId: String, val averagePower: Double, val averageHeartRate: Double)

/** COROS-inspired first pass: continuous 20 min with power+HR; HR >= 60% HR reserve.
 * FTP = 95% of best qualifying 20-minute power. HR is a quality gate, not a claimed copy
 * of COROS's unpublished adaptive correction formula.
 */
private fun workoutFtpEstimates(workouts: List<WorkoutEntity>, samples: List<WorkoutSampleEntity>, restingHr: Double?, maxHr: Double?): List<WorkoutFtpEstimate> {
    if (restingHr == null || maxHr == null || maxHr <= restingHr) return emptyList()
    val minHr = restingHr + (maxHr - restingHr) * 0.60
    val bikeIds = workouts.filter { it.sport == "Велосипед" }.map { it.id }.toSet()
    return samples.asSequence()
        .filter { it.workoutId in bikeIds && it.power != null && it.power > 0 && it.heartRate != null && it.heartRate > 0 }
        .groupBy { it.workoutId }
        .mapNotNull { (id, rows) ->
            val seconds = rows.groupBy { it.timestamp / 1000L }.mapNotNull { (second, points) ->
                val p = points.mapNotNull { it.power }.takeIf { it.isNotEmpty() }?.average()
                val h = points.mapNotNull { it.heartRate }.takeIf { it.isNotEmpty() }?.average()
                if (p == null || h == null) null else Triple(second, p, h)
            }.sortedBy { it.first }
            var segment = mutableListOf<Triple<Long, Double, Double>>()
            var bestPower = 0.0
            var bestHr = 0.0
            var bestStart = 0L
            fun evaluate() {
                if (segment.size < 1200) return
                var pSum = 0.0
                var hSum = 0.0
                for (i in segment.indices) {
                    pSum += segment[i].second
                    hSum += segment[i].third
                    if (i >= 1200) {
                        pSum -= segment[i - 1200].second
                        hSum -= segment[i - 1200].third
                    }
                    if (i >= 1199) {
                        val avgP = pSum / 1200.0
                        val avgH = hSum / 1200.0
                        if (avgH >= minHr && avgP > bestPower) {
                            bestPower = avgP
                            bestHr = avgH
                            bestStart = segment[i - 1199].first * 1000L
                        }
                    }
                }
            }
            seconds.forEach { point ->
                if (segment.isNotEmpty() && point.first - segment.last().first != 1L) {
                    evaluate()
                    segment = mutableListOf()
                }
                segment += point
            }
            evaluate()
            if (bestPower <= 0.0) null else WorkoutFtpEstimate(bestPower * 0.95, bestStart, id, bestPower, bestHr)
        }.sortedBy { it.startTime }
}

/**
 * Builds a COROS-inspired step history: workout estimates are aggregated into 14-day
 * buckets (median), then small changes below 2% are ignored. Confirmed FTP entries
 * are always retained. This is a transparent smoothing heuristic, not COROS's formula.
 */
private fun ftpStepHistory(
    confirmed: List<ProfileMetricEntity>,
    estimates: List<WorkoutFtpEstimate>
): List<Triple<Long, Double, String>> {
    val bucketMillis = 14L * 24L * 60L * 60L * 1000L
    val calculated = estimates
        .groupBy { Math.floorDiv(it.startTime, bucketMillis) }
        .values
        .mapNotNull { bucket ->
            val sortedValues = bucket.map { it.ftp }.sorted()
            if (sortedValues.isEmpty()) return@mapNotNull null
            val median = if (sortedValues.size % 2 == 1) {
                sortedValues[sortedValues.size / 2]
            } else {
                (sortedValues[sortedValues.size / 2 - 1] + sortedValues[sortedValues.size / 2]) / 2.0
            }
            Triple(bucket.maxOf { it.startTime }, median, "Расчёт")
        }
    val all = (confirmed.map { Triple(it.effectiveAt, it.value, "Подтв.") } + calculated)
        .sortedBy { it.first }
    val result = mutableListOf<Triple<Long, Double, String>>()
    all.forEach { point ->
        val previous = result.lastOrNull()
        val changedEnough = previous == null ||
            kotlin.math.abs(point.second - previous.second) / previous.second.coerceAtLeast(1.0) >= 0.02
        if (point.third == "Подтв." || changedEnough) result += point
    }
    return result
}

private fun bikePowerBests(workouts: List<WorkoutEntity>, samples: List<WorkoutSampleEntity>): Map<Int, BikePowerBest> {
    val ids = workouts.filter { it.sport == "Велосипед" }.map { it.id }.toSet()
    val best = mutableMapOf<Int, BikePowerBest>()
    val durations = listOf(60, 300, 600, 1200, 3600)
    samples.asSequence().filter { it.workoutId in ids && it.power != null && it.power >= 0 }
        .groupBy { it.workoutId }.forEach { (id, rows) ->
            val seconds = rows.groupBy { it.timestamp / 1000L }.mapValues { e -> e.value.mapNotNull { it.power }.average() }.toSortedMap()
            var segment = mutableListOf<Pair<Long, Double>>()
            fun evaluate() {
                durations.forEach { duration ->
                    if (segment.size < duration) return@forEach
                    var sum = 0.0
                    segment.forEachIndexed { index, point ->
                        sum += point.second
                        if (index >= duration) sum -= segment[index - duration].second
                        if (index >= duration - 1) {
                            val avg = sum / duration
                            val start = segment[index - duration + 1].first * 1000L
                            val previous = best[duration]
                            if (previous == null || avg > previous.watts) best[duration] = BikePowerBest(avg, start, id)
                        }
                    }
                }
            }
            seconds.forEach { (second, watts) ->
                if (segment.isNotEmpty() && second - segment.last().first != 1L) { evaluate(); segment = mutableListOf() }
                segment += second to watts
            }
            evaluate()
        }
    return best
}

private data class BikeZoneData(val seconds: LongArray, val total: Long)

private fun bikeZones(workouts: List<WorkoutEntity>, samples: List<WorkoutSampleEntity>, ftp: Double): BikeZoneData {
    val ids = workouts.filter { it.sport == "Велосипед" }.map { it.id }.toSet()
    val totals = LongArray(7)
    samples.asSequence().filter { it.workoutId in ids && it.power != null && it.power > 0 }
        .groupBy { it.workoutId }.values.forEach { rows ->
            val seconds = rows.groupBy { it.timestamp / 1000L }.mapValues { e -> e.value.mapNotNull { it.power }.average() }.toSortedMap().entries.toList()
            for (i in 0 until seconds.lastIndex) {
                val dt = seconds[i + 1].key - seconds[i].key
                if (dt !in 1L..2L) continue
                val pct = seconds[i].value / ftp * 100.0
                val zone = when { pct <= 55 -> 0; pct <= 75 -> 1; pct <= 90 -> 2; pct <= 105 -> 3; pct <= 120 -> 4; pct <= 150 -> 5; else -> 6 }
                totals[zone] += dt
            }
        }
    return BikeZoneData(totals, totals.sum())
}

@Composable
private fun BikeAnalyticsScreen(
    workouts: List<WorkoutEntity>,
    samples: List<WorkoutSampleEntity>,
    metrics: List<ProfileMetricEntity>,
    month: YearMonth,
    previous: () -> Unit,
    next: () -> Unit,
    onSaveFtp: (Double, Long) -> Unit,
    onNewEstimate: (Double, Long) -> Unit
) {
    val context = LocalContext.current
    val zone = ZoneId.systemDefault()
    val monthWorkouts = workouts.filter { it.sport == "Велосипед" && YearMonth.from(Instant.ofEpochMilli(it.startTime).atZone(zone)) == month }
    val monthIds = monthWorkouts.map { it.id }.toSet()
    val monthSamples = samples.filter { it.workoutId in monthIds }
    val bests = remember(monthWorkouts, monthSamples) { bikePowerBests(monthWorkouts, monthSamples) }
    val monthStart = month.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
    val nextMonthStart = month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
    val historyStart = month.minusMonths(2).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
    val forecastEnd = month.plusMonths(2).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L
    val ftpHistory = metrics.filter { it.metricKey == "FTP" }.sortedBy { it.effectiveAt }
    val monthFtpHistory = ftpHistory.filter { it.effectiveAt >= monthStart && it.effectiveAt < nextMonthStart }
    val ftpWindowHistory = ftpHistory.filter { it.effectiveAt >= historyStart && it.effectiveAt < nextMonthStart }
    val nextMonthFtpHistory = ftpHistory.filter { it.effectiveAt >= nextMonthStart && it.effectiveAt <= forecastEnd }
    val forecastPoints = ftpWindowHistory
    val forecast = if (nextMonthFtpHistory.isEmpty()) {
        if (forecastPoints.size >= 2) {
            val meanX = forecastPoints.map { it.effectiveAt.toDouble() }.average()
            val meanY = forecastPoints.map { it.value }.average()
            val denominator = forecastPoints.sumOf { (it.effectiveAt.toDouble() - meanX) * (it.effectiveAt.toDouble() - meanX) }
            val slope = if (denominator == 0.0) 0.0 else forecastPoints.sumOf { (it.effectiveAt.toDouble() - meanX) * (it.value - meanY) } / denominator
            (meanY + slope * (forecastEnd - meanX)).coerceAtLeast(0.0)
        } else {
            forecastPoints.lastOrNull()?.value
        }
    } else null
    val ftpChartHistory = ftpWindowHistory + nextMonthFtpHistory
    val savedFtp = ftpHistory.lastOrNull { it.effectiveAt < nextMonthStart }
    val restingHr = metrics.filter { it.metricKey == "Пульс в покое" }.maxByOrNull { it.effectiveAt }?.value
    val maxHr = metrics.filter { it.metricKey == "Максимальный пульс" }.maxByOrNull { it.effectiveAt }?.value
    val workoutEstimates = remember(workouts, samples, restingHr, maxHr) { workoutFtpEstimates(workouts, samples, restingHr, maxHr) }
    val latestEstimate = workoutEstimates.lastOrNull()
    LaunchedEffect(latestEstimate?.startTime) {
        val latest = latestEstimate ?: return@LaunchedEffect
        val prefs = context.getSharedPreferences("ftp_notifications", Context.MODE_PRIVATE)
        val seen = prefs.getLong("last_seen_estimate_at", 0L)
        if (seen == 0L) prefs.edit().putLong("last_seen_estimate_at", latest.startTime).apply()
        else if (latest.startTime > seen) {
            prefs.edit().putLong("last_seen_estimate_at", latest.startTime).apply()
            onNewEstimate(latest.ftp, latest.startTime)
        }
    }
    val estimate = bests[1200]?.watts?.times(0.95)
    val ftp = savedFtp?.value ?: estimate
    val monthTitle = month.format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale("ru"))).replaceFirstChar { it.uppercase(Locale("ru")) }
    val zoneData = ftp?.takeIf { it > 0 }?.let { bikeZones(monthWorkouts, monthSamples, it) }
    val names = listOf("Z1", "Z2", "Z3", "Z4", "Z5", "Z6", "Z7")
    val ranges = listOf("≤55%", "56–75%", "76–90%", "91–105%", "106–120%", "121–150%", ">150%")
    val colors = listOf(AccentBlue, Green, AccentYellow, AccentRed, AccentPurple, Color(0xFFCE8C55), Color(0xFFB85D75))
    var confirmFtp by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = previous) { Icon(Icons.Default.ArrowBack, "Предыдущий месяц") }
                        Text(monthTitle, Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
                        IconButton(onClick = next, enabled = month < YearMonth.now()) { Icon(Icons.Default.ArrowForward, "Следующий месяц") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Card(Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = Bg)) {
                            Column(Modifier.padding(12.dp)) {
                                Text("FTP на конец месяца", color = Muted, style = MaterialTheme.typography.labelSmall)
                                Text(ftp?.let { it.toInt().toString() + " Вт" } ?: "—", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineSmall)
                                Text(if (savedFtp == null) "Нет подтверждённого FTP" else "Последнее подтверждение на эту дату", color = Muted, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        Card(Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = Bg)) {
                            Column(Modifier.padding(12.dp)) {
                                Text("Тренировки", color = Muted, style = MaterialTheme.typography.labelSmall)
                                Text(monthWorkouts.size.toString(), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineSmall)
                                Text("За месяц", color = Muted, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("История FTP", fontWeight = FontWeight.Bold)
                    Text("2 предыдущих месяца · выбранный месяц · следующий месяц", color = Muted, style = MaterialTheme.typography.labelSmall)
                    if (ftpChartHistory.isEmpty()) {
                        Text("За выбранный период пока нет подтверждённых значений FTP.", color = Muted, style = MaterialTheme.typography.bodySmall)
                    } else {
                        val chartValues = ftpChartHistory.map { it.value.toFloat() } + listOfNotNull(forecast?.toFloat())
                        val chartTimes = ftpChartHistory.map { it.effectiveAt } + listOfNotNull(forecast?.let { forecastEnd })
                        val chartLabels = ftpChartHistory.map { DateTimeFormatter.ofPattern("dd.MM", Locale("ru")).withZone(zone).format(Instant.ofEpochMilli(it.effectiveAt)) } +
                            listOfNotNull(forecast?.let { DateTimeFormatter.ofPattern("dd.MM", Locale("ru")).withZone(zone).format(Instant.ofEpochMilli(forecastEnd)) })
                        SimpleLineChart(
                            values = chartValues,
                            labels = chartLabels,
                            modifier = Modifier.fillMaxWidth().height(150.dp),
                            stepLine = false,
                            timestamps = chartTimes,
                            forecastFromIndex = forecast?.let { chartValues.size - 2 }
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Box(Modifier.width(18.dp).height(3.dp).background(Green))
                                Text("Подтверждённый FTP", color = Muted, style = MaterialTheme.typography.labelSmall)
                            }
                            if (forecast != null) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Box(Modifier.width(18.dp).height(3.dp).background(AccentYellow))
                                    Text("Прогноз", color = Muted, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        (ftpWindowHistory + nextMonthFtpHistory).takeLast(6).asReversed().forEach { point ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(DateTimeFormatter.ofPattern("dd.MM.yy", Locale("ru")).withZone(zone).format(Instant.ofEpochMilli(point.effectiveAt)), Modifier.weight(1f), color = Muted, style = MaterialTheme.typography.bodySmall)
                                Text("Подтверждён", Modifier.weight(1f), color = Muted, style = MaterialTheme.typography.bodySmall)
                                Text("${point.value.toInt()} Вт", fontWeight = FontWeight.SemiBold)
                            }
                        }
                        if (forecast != null) {
                            Text("Прогноз на следующий месяц: ${forecast.toInt()} Вт · линейный тренд по подтверждениям за видимый период.", color = Muted, style = MaterialTheme.typography.bodySmall)
                        } else {
                            Text("За следующий месяц уже есть подтверждённые значения FTP — прогноз не строится.", color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
        item {
            CyclingTrainingLoadSection(workouts, samples, metrics, month)
        }
        item {
            if (estimate != null && (savedFtp == null || estimate > savedFtp.value * 1.02)) {
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Новая оценка FTP", fontWeight = FontWeight.Bold)
                        Text("${estimate.toInt()} Вт · 95% лучшей непрерывной 20-минутной мощности", color = Muted, style = MaterialTheme.typography.bodySmall)
                        Button(onClick = { confirmFtp = true }, modifier = Modifier.fillMaxWidth()) { Text("Подтвердить FTP") }
                    }
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Кривая мощности", fontWeight = FontWeight.Bold)
                    Text("Лучшие непрерывные отрезки за выбранный месяц", color = Muted, style = MaterialTheme.typography.bodySmall)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Длительность", Modifier.weight(1f), color = Muted, style = MaterialTheme.typography.labelSmall)
                        Text("Мощность", Modifier.weight(1f), color = Muted, style = MaterialTheme.typography.labelSmall)
                        Text("Дата", Modifier.weight(1f), textAlign = TextAlign.End, color = Muted, style = MaterialTheme.typography.labelSmall)
                    }
                    HorizontalDivider(color = Muted.copy(alpha = 0.25f))
                    listOf(60 to "1 мин", 300 to "5 мин", 600 to "10 мин", 1200 to "20 мин", 3600 to "60 мин").forEachIndexed { index, pair ->
                        val best = bests[pair.first]
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(pair.second, Modifier.weight(1f), color = Muted, style = MaterialTheme.typography.bodySmall)
                            Text(best?.let { it.watts.toInt().toString() + " Вт" } ?: "—", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                            Text(best?.let { DateTimeFormatter.ofPattern("dd.MM.yy", Locale("ru")).withZone(zone).format(Instant.ofEpochMilli(it.startTime)) } ?: "—", Modifier.weight(1f), textAlign = TextAlign.End, color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                        if (index < 4) HorizontalDivider(color = Muted.copy(alpha = 0.12f))
                    }
                }
            }
        }
        item {
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Время в зонах мощности", fontWeight = FontWeight.Bold)
                    if (ftp == null) Text("Сначала сохрани FTP, чтобы рассчитать зоны.", color = Muted, style = MaterialTheme.typography.bodySmall)
                    else if (zoneData == null || zoneData.total == 0L) Text("За выбранный месяц нет подходящих записей мощности.", color = Muted, style = MaterialTheme.typography.bodySmall)
                    else {
                        Text("Модель Coggan · FTP " + ftp.toInt() + " Вт · " + zoneData.total / 60 + " мин", color = Muted, style = MaterialTheme.typography.bodySmall)
                        Row(Modifier.fillMaxWidth().height(12.dp).background(Bg, RoundedCornerShape(8.dp))) {
                            zoneData.seconds.forEachIndexed { i, value -> if (value > 0) Box(Modifier.weight(value.toFloat()).fillMaxHeight().background(colors[i])) }
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Зона", Modifier.weight(0.8f), color = Muted, style = MaterialTheme.typography.labelSmall)
                            Text("Диапазон", Modifier.weight(1.2f), color = Muted, style = MaterialTheme.typography.labelSmall)
                            Text("Время", Modifier.weight(1f), textAlign = TextAlign.End, color = Muted, style = MaterialTheme.typography.labelSmall)
                        }
                        HorizontalDivider(color = Muted.copy(alpha = 0.25f))
                        zoneData.seconds.forEachIndexed { i, value ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                Row(Modifier.weight(0.8f), verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(9.dp).background(colors[i], RoundedCornerShape(50)))
                                    Spacer(Modifier.width(7.dp))
                                    Text(names[i], fontWeight = FontWeight.SemiBold)
                                }
                                Text(ranges[i], Modifier.weight(1.2f), color = Muted, style = MaterialTheme.typography.bodySmall)
                                Text((value / 60).toString() + " мин", Modifier.weight(1f), textAlign = TextAlign.End, style = MaterialTheme.typography.bodySmall)
                            }
                            if (i < 6) HorizontalDivider(color = Muted.copy(alpha = 0.12f))
                        }
                    }
                    Text("Учитываются только положительные значения мощности; пропуски между записями не интерполируются.", color = Muted, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
    if (confirmFtp && estimate != null) AlertDialog(
        onDismissRequest = { confirmFtp = false },
        title = { Text("Подтвердить FTP") },
        text = { Text("Сохранить ${estimate.toInt()} Вт в профиль? Значение не будет сохранено без подтверждения.") },
        confirmButton = { TextButton(onClick = { bests[1200]?.let { onSaveFtp(estimate, it.startTime) }; confirmFtp = false }) { Text("Сохранить") } },
        dismissButton = { TextButton(onClick = { confirmFtp = false }) { Text("Отмена") } }
    )

}


private const val MAX_RUN_PACE_HR_POINTS = 2_000

private fun samplePaceHeartRatePoints(samples: List<WorkoutSampleEntity>): List<Pair<Float, Float>> {
    val valid = samples.map { sample ->
        sample.heartRate!!.toFloat() to (1000.0 / sample.speedMetersPerSecond!!).toFloat()
    }
    if (valid.size <= MAX_RUN_PACE_HR_POINTS) return valid

    val groups = samples.groupBy { it.workoutId }
        .mapValues { (_, rows) -> rows.sortedBy { it.timestamp } }
    val total = groups.values.sumOf { it.size }.toDouble()
    val quotas = groups.mapValues { (_, rows) ->
        (rows.size * MAX_RUN_PACE_HR_POINTS / total).toInt()
    }.toMutableMap()
    var remaining = MAX_RUN_PACE_HR_POINTS - quotas.values.sum()
    groups.entries
        .sortedByDescending { (_, rows) ->
            rows.size * MAX_RUN_PACE_HR_POINTS / total -
                (rows.size * MAX_RUN_PACE_HR_POINTS / total).toInt()
        }
        .forEach { (id, rows) ->
            if (remaining > 0 && quotas[id]!! < rows.size) {
                quotas[id] = quotas[id]!! + 1
                remaining--
            }
        }

    return groups.flatMap { (id, rows) ->
        val quota = quotas[id] ?: 0
        when {
            quota <= 0 -> emptyList()
            quota >= rows.size -> rows.map { it.heartRate!!.toFloat() to (1000.0 / it.speedMetersPerSecond!!).toFloat() }
            quota == 1 -> listOf(rows[rows.size / 2].let { it.heartRate!!.toFloat() to (1000.0 / it.speedMetersPerSecond!!).toFloat() })
            else -> (0 until quota).map { index ->
                val sourceIndex = (index.toDouble() * (rows.size - 1) / (quota - 1)).toInt()
                rows[sourceIndex].let { it.heartRate!!.toFloat() to (1000.0 / it.speedMetersPerSecond!!).toFloat() }
            }
        }
    }
}

@Composable
private fun RunAnalyticsScreen(workouts: List<WorkoutEntity>, samples: List<WorkoutSampleEntity>, month: YearMonth, previous: () -> Unit, next: () -> Unit) {
    val zone = ZoneId.systemDefault()
    val runs = workouts.filter { it.sport == "Бег" }
    val monthRuns = runs.filter { YearMonth.from(Instant.ofEpochMilli(it.startTime).atZone(zone)) == month }
    val load = remember(runs) { calculateOverallTrainingLoad(runs, zone) }
    val monthLoad = load.filter { YearMonth.from(it.date) == month }
    val latest = monthLoad.lastOrNull()
    val distance = monthRuns.sumOf { it.distanceMeters ?: 0.0 }
    val seconds = monthRuns.sumOf { if (it.activeSeconds > 0) it.activeSeconds else it.durationSeconds }
    val paceRows = monthRuns.filter { (it.distanceMeters ?: 0.0) > 0 && (it.activeSeconds > 0 || it.durationSeconds > 0) }
    val pace = paceRows.map { (if (it.activeSeconds > 0) it.activeSeconds else it.durationSeconds).toDouble() / ((it.distanceMeters ?: 1.0) / 1000.0) }.average().takeIf { paceRows.isNotEmpty() }
    val hr = monthRuns.mapNotNull { it.avgHeartRate }.takeIf { it.isNotEmpty() }?.average()
    val runIds = monthRuns.map { it.id }.toSet()
    val validPaceHrSamples = samples.asSequence()
        .filter { it.workoutId in runIds }
        .filter { sample ->
            val heartRate = sample.heartRate
            val speed = sample.speedMetersPerSecond
            heartRate != null && speed != null && heartRate in 70..220 &&
                speed in 1.0..7.5 && (1000.0 / speed) <= 480.0
        }
        .toList()
    val paceHrPoints = remember(validPaceHrSamples) {
        samplePaceHeartRatePoints(validPaceHrSamples)
    }
    val title = month.format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale("ru"))).replaceFirstChar { it.uppercase(Locale("ru")) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) { IconButton(onClick = previous) { Icon(Icons.Default.ArrowBack, "Предыдущий месяц") }; Text(title, Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold); IconButton(onClick = next, enabled = month < YearMonth.now()) { Icon(Icons.Default.ArrowForward, "Следующий месяц") } }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(monthRuns.size.toString() to "Тренировок", String.format(Locale.getDefault(), "%.1f км", distance / 1000.0) to "Дистанция", (pace.takeIf { it != null }?.let { String.format(Locale.getDefault(), "%d:%02d /км", it.toInt()/60, it.toInt()%60) } ?: "—") to "Средний темп", (seconds / 3600).toString() + " ч " + ((seconds % 3600) / 60) + " м" to "Время").forEach { m ->
                        Card(Modifier.weight(1f), colors = CardDefaults.cardColors(containerColor = Bg)) { Column(Modifier.padding(8.dp)) { Text(m.first, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, maxLines = 1); Text(m.second, color = Muted, style = MaterialTheme.typography.labelSmall) } }
                    }
                }
            }
        } }
        item { Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Фитнес / Усталость (бег)", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            if (latest == null) Text("Недостаточно данных. Заполни RPE у беговых тренировок: без оценки усилия тренировка не считается отдыхом и не изменяет нагрузку.", color = Muted, style = MaterialTheme.typography.bodySmall)
            else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { CyclingLoadSummaryMetric("Фитнес", String.format(Locale.getDefault(), "%.1f", latest.ctl), "CTL · 42 дня", AccentPurple, Modifier.weight(1f)); CyclingLoadSummaryMetric("Усталость", String.format(Locale.getDefault(), "%.1f", latest.atl), "ATL · 7 дней", Color(0xFFE779AA), Modifier.weight(1f)); CyclingLoadSummaryMetric("Баланс", String.format(Locale.getDefault(), "%+.1f", latest.tsb), "TSB", Green, Modifier.weight(1f)) }
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { CyclingLoadLegend(AccentPurple, "Фитнес"); CyclingLoadLegend(Color(0xFFE779AA), "Усталость") }
                CyclingLoadChart(monthLoad, false, Modifier.fillMaxWidth().height(150.dp))
                Text("Расчёт отдельный, только для бега. Нагрузка: длительность в минутах × RPE; CTL — 42 дня, ATL — 7 дней.", color = Muted, style = MaterialTheme.typography.bodySmall)
                HorizontalDivider(color = Muted.copy(alpha = 0.18f)); Text("Баланс нагрузки · TSB", fontWeight = FontWeight.SemiBold); CyclingLoadLegend(Green, "Баланс"); CyclingLoadChart(monthLoad, true, Modifier.fillMaxWidth().height(120.dp))
            }
        } } }
        item { Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Темп / Пульс", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            if (paceHrPoints.size >= 3) {
                RunPaceHeartRateChart(paceHrPoints, Modifier.fillMaxWidth().height(220.dp))
                Text("Каждая точка — отдельный замер во время пробежки. По горизонтали показан пульс, по вертикали — темп в мин/км. Чем выше точка, тем быстрее темп.", color = Muted, style = MaterialTheme.typography.bodySmall)
                val meanHr = paceHrPoints.map { it.first }.average()
                val meanPace = paceHrPoints.map { it.second }.average()
                val covariance = paceHrPoints.sumOf { (it.first - meanHr) * (it.second - meanPace).toDouble() }
                val variance = paceHrPoints.sumOf { (it.first - meanHr).toDouble().let { d -> d * d } }
                val slope = if (variance > 0.0) covariance / variance else 0.0
                val interpretation = when {
                    slope < -0.8 -> "В этой выборке более высокий пульс обычно сопровождается более быстрым темпом. Это ожидаемо при росте интенсивности."
                    slope > 0.8 -> "В этой выборке более высокий пульс чаще сопровождается более медленным темпом. На это могут влиять подъёмы, жара, усталость или условия пробежек."
                    else -> "Явная линейная связь между пульсом и темпом выражена слабо. На результат влияют рельеф, погода, усталость и тип тренировки."
                }
                Text("Трактовка графика", fontWeight = FontWeight.SemiBold)
                Text(interpretation, color = Muted, style = MaterialTheme.typography.bodySmall)
                Text("Сравнивай точки в похожих условиях: если при том же темпе пульс со временем становится ниже, это может говорить об улучшении аэробной эффективности. График описывает корреляцию, а не доказывает причинную связь.", color = Muted, style = MaterialTheme.typography.bodySmall)
                Text(if (validPaceHrSamples.size > MAX_RUN_PACE_HR_POINTS) "Показано ${paceHrPoints.size} из ${validPaceHrSamples.size} точек" else "Точек: ${paceHrPoints.size}", color = Muted, style = MaterialTheme.typography.labelSmall)
            } else {
                Text("Пока недостаточно данных для графика. Нужны как минимум три замера, в которых одновременно записаны пульс и скорость из FIT/COROS.", color = Muted, style = MaterialTheme.typography.bodySmall)
            }
        } } }
        item {
            val weeklyDistance = monthRuns.groupBy { (Instant.ofEpochMilli(it.startTime).atZone(zone).dayOfMonth - 1) / 7 }
                .toSortedMap().mapValues { (_, rows) -> rows.sumOf { it.distanceMeters ?: 0.0 } / 1000.0 }
            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Объём по неделям", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text(String.format(Locale.getDefault(), "%.1f км", distance / 1000.0), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineSmall)
                    if (weeklyDistance.isEmpty()) {
                        Text("В этом месяце пока нет пробежек с дистанцией.", color = Muted, style = MaterialTheme.typography.bodySmall)
                    } else {
                        val maxWeekly = (weeklyDistance.values.maxOrNull() ?: 1.0).coerceAtLeast(1.0)
                        Row(Modifier.fillMaxWidth().height(132.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
                            weeklyDistance.entries.forEach { (week, km) ->
                                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                                    Text(String.format(Locale.getDefault(), "%.1f", km), color = Muted, style = MaterialTheme.typography.labelSmall)
                                    Spacer(Modifier.height(5.dp))
                                    Box(Modifier.fillMaxWidth(0.62f).height((78.0 * (km / maxWeekly)).dp).background(AccentPurple, RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp)))
                                    Spacer(Modifier.height(6.dp))
                                    Text("Нед. ${week + 1}", color = Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                }
                            }
                        }
                        Text("Столбцы показывают суммарную дистанцию каждой недели выбранного месяца.", color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
@Composable
private fun RunPaceHeartRateChart(points: List<Pair<Float, Float>>, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        if (points.isEmpty()) return@Canvas
        val left = 42.dp.toPx()
        val right = 12.dp.toPx()
        val top = 12.dp.toPx()
        val bottom = 30.dp.toPx()
        val plotWidth = (size.width - left - right).coerceAtLeast(1f)
        val plotHeight = (size.height - top - bottom).coerceAtLeast(1f)
        val minHr = (kotlin.math.floor(points.minOf { it.first }.toDouble() / 5.0).toInt() * 5f - 5f).coerceAtLeast(70f)
        val maxHr = (kotlin.math.ceil(points.maxOf { it.first }.toDouble() / 5.0).toInt() * 5f + 5f).coerceAtMost(220f)
        val minPace = (kotlin.math.floor(points.minOf { it.second }.toDouble() / 30.0).toInt() * 30f - 30f).coerceAtLeast(180f)
        val maxPace = 480f // Не показываем темп медленнее 8:00 мин/км
        if (maxHr <= minHr || maxPace <= minPace) return@Canvas
        fun x(hr: Float) = left + (hr - minHr) / (maxHr - minHr) * plotWidth
        fun y(pace: Float) = top + (pace - minPace) / (maxPace - minPace) * plotHeight
        val native = drawContext.canvas.nativeCanvas
        val textPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.rgb(145, 151, 145); textSize = 10.dp.toPx(); textAlign = android.graphics.Paint.Align.CENTER }
        val gridPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.argb(45, 145, 151, 145); strokeWidth = 1.dp.toPx() }
        for (i in 0..3) {
            val yy = top + plotHeight * i / 3f
            drawLine(Color.Gray.copy(alpha = 0.18f), Offset(left, yy), Offset(left + plotWidth, yy), 1.dp.toPx())
            val paceValue = minPace + (maxPace - minPace) * i / 3f
            val total = paceValue.toInt()
            val label = "${total / 60}:${(total % 60).toString().padStart(2, '0')}"
            textPaint.textAlign = android.graphics.Paint.Align.RIGHT
            native.drawText(label, left - 7.dp.toPx(), yy + 4.dp.toPx(), textPaint)
        }
        for (i in 0..3) {
            val xx = left + plotWidth * i / 3f
            native.drawLine(xx, top, xx, top + plotHeight, gridPaint)
            textPaint.textAlign = android.graphics.Paint.Align.CENTER
            native.drawText((minHr + (maxHr - minHr) * i / 3f).toInt().toString(), xx, size.height - 8.dp.toPx(), textPaint)
        }
        // Обрезаем точки и линию тренда строго по области построения.
        native.save()
        native.clipRect(left, top, left + plotWidth, top + plotHeight)
        val dotPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.rgb(151, 91, 220); style = android.graphics.Paint.Style.FILL; alpha = 205 }
        points.forEach { (heartRate, paceSeconds) -> native.drawCircle(x(heartRate), y(paceSeconds), 2.8.dp.toPx(), dotPaint) }
        val meanX = points.map { it.first.toDouble() }.average()
        val meanY = points.map { it.second.toDouble() }.average()
        val covariance = points.sumOf { (it.first.toDouble() - meanX) * (it.second.toDouble() - meanY) }
        val variance = points.sumOf { (it.first.toDouble() - meanX).let { d -> d * d } }
        if (variance > 0.0) {
            val slope = covariance / variance
            val intercept = meanY - slope * meanX
            val startHr = minHr.toDouble()
            val endHr = maxHr.toDouble()
            val linePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.rgb(151, 91, 220); strokeWidth = 2.dp.toPx(); style = android.graphics.Paint.Style.STROKE }
            val startPace = (intercept + slope * startHr).toFloat()
            val endPace = (intercept + slope * endHr).toFloat()
            native.drawLine(x(startHr.toFloat()), y(startPace), x(endHr.toFloat()), y(endPace), linePaint)
        }
        native.restore()
    }
}

@Composable
private fun CyclingTrainingLoadSection(
    workouts: List<WorkoutEntity>,
    samples: List<WorkoutSampleEntity>,
    metrics: List<ProfileMetricEntity>,
    month: YearMonth
) {
    val result by produceState(
        initialValue = CyclingTrainingLoadResult.empty(),
        key1 = System.identityHashCode(workouts),
        key2 = System.identityHashCode(samples),
        key3 = System.identityHashCode(metrics)
    ) {
        value = withContext(Dispatchers.Default) {
            CyclingTrainingLoadCalculator.calculate(workouts, samples, metrics)
        }
    }
    val monthDays = result.days.filter { YearMonth.from(it.date) == month }
    val latest = monthDays.lastOrNull()
    val monthWorkouts = result.workouts.filter {
        YearMonth.from(Instant.ofEpochMilli(it.startTime).atZone(ZoneId.systemDefault())) == month
    }
    val numberFormat = remember { java.text.DecimalFormat("0.0", java.text.DecimalFormatSymbols(Locale.getDefault())) }
    val historyFormatter = remember { DateTimeFormatter.ofPattern("dd.MM.yy", Locale("ru")) }

    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Тренировочная нагрузка", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text("Велосипед · выбранный месяц", color = Muted, style = MaterialTheme.typography.labelSmall)
                }
                Surface(color = AccentBlue.copy(alpha = 0.16f), shape = RoundedCornerShape(50)) {
                    Text("Мощность", Modifier.padding(horizontal = 10.dp, vertical = 5.dp), color = AccentBlue, style = MaterialTheme.typography.labelSmall)
                }
            }

            if (latest == null) {
                Text(
                    if (result.days.isEmpty()) "Пока недостаточно данных для расчёта. Нужна велотренировка с непрерывными записями мощности и подтверждённый FTP, действовавший на дату этой тренировки."
                    else "В выбранном месяце пока нет рассчитанных дней нагрузки. Расчёт ведётся по всей истории, но графики показывают только выбранный месяц.",
                    color = Muted,
                    style = MaterialTheme.typography.bodySmall
                )
                val ridesInMonth = monthWorkouts.takeLast(8).asReversed()
                if (ridesInMonth.isNotEmpty()) {
                    Text("Тренировки за месяц", fontWeight = FontWeight.SemiBold)
                    ridesInMonth.forEach { ride ->
                        val date = Instant.ofEpochMilli(ride.startTime).atZone(ZoneId.systemDefault()).format(historyFormatter)
                        Text("${date} · ${ride.status}", color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CyclingLoadSummaryMetric(
                        "Фитнес", numberFormat.format(latest.ctl), "CTL · 42 дня",
                        AccentBlue, Modifier.weight(1f)
                    )
                    CyclingLoadSummaryMetric(
                        "Усталость", numberFormat.format(latest.atl), "ATL · 7 дней",
                        AccentYellow, Modifier.weight(1f)
                    )
                    CyclingLoadSummaryMetric(
                        "Баланс", String.format(Locale.getDefault(), "%+.1f", latest.tsb), "TSB",
                        Green, Modifier.weight(1f)
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Фитнес и усталость", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        CyclingLoadLegend(AccentBlue, "Фитнес")
                        CyclingLoadLegend(AccentYellow, "Усталость")
                    }
                    CyclingLoadChart(monthDays, showTsb = false, modifier = Modifier.fillMaxWidth().height(150.dp))
                    Text(
                        "Фитнес (CTL) отражает долгосрочную тренировочную базу и меняется постепенно. Усталость (ATL) показывает влияние недавних нагрузок и реагирует на них быстрее. Регулярные тренировки обычно постепенно повышают обе линии.",
                        color = Muted,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                HorizontalDivider(color = Muted.copy(alpha = 0.18f))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Баланс нагрузки", fontWeight = FontWeight.SemiBold)
                    CyclingLoadLegend(Green, "Баланс · TSB")
                    CyclingLoadChart(monthDays, showTsb = true, modifier = Modifier.fillMaxWidth().height(130.dp))
                    Text(
                        "Баланс показывает разницу между долгосрочной подготовкой и недавней усталостью. Положительное значение означает, что усталость относительно невелика; отрицательное — что недавняя нагрузка выше привычной. Это ориентир для анализа, а не самостоятельная команда тренироваться или отдыхать.",
                        color = Muted,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                val incompleteDays = monthDays.count { !it.isComplete }
                if (incompleteDays > 0) {
                    Text(
                        "Есть дни с неполными данными (${incompleteDays}). Тренировки без мощности или актуального FTP отмечены отдельно и не считаются днями отдыха.",
                        color = AccentYellow,
                        style = MaterialTheme.typography.labelSmall
                    )
                }

                HorizontalDivider(color = Muted.copy(alpha = 0.18f))
                Text("Последние тренировки", fontWeight = FontWeight.SemiBold)
                val recentWorkouts = monthWorkouts.takeLast(8).asReversed()
                recentWorkouts.forEachIndexed { index, ride ->
                    val date = Instant.ofEpochMilli(ride.startTime).atZone(ZoneId.systemDefault()).format(historyFormatter)
                    val details = when (ride.status) {
                        CyclingLoadStatus.SCORED -> "NP ${ride.normalizedPower?.let { it.toInt().toString() } ?: "—"} Вт · IF ${ride.intensityFactor?.let { String.format(Locale.getDefault(), "%.2f", it) } ?: "—"}"
                        CyclingLoadStatus.MISSING_FTP -> "Нет подтверждённого FTP на дату тренировки"
                        CyclingLoadStatus.MISSING_POWER -> "Нет записей мощности"
                        CyclingLoadStatus.INSUFFICIENT_POWER_DATA -> "Недостаточно непрерывных данных мощности"
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(date, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodyMedium)
                            Text(details, color = Muted, style = MaterialTheme.typography.labelSmall)
                        }
                        if (ride.status == CyclingLoadStatus.SCORED) {
                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("${ride.tss?.let { it.toInt().toString() } ?: "—"} TSS", fontWeight = FontWeight.SemiBold)
                                Text("FTP ${ride.ftp?.toInt() ?: "—"} Вт", color = Muted, style = MaterialTheme.typography.labelSmall)
                            }
                        } else {
                            Text("—", color = Muted, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    if (index < recentWorkouts.lastIndex) HorizontalDivider(color = Muted.copy(alpha = 0.10f))
                }
                Text(
                    "NP — нормализованная мощность; IF — интенсивность относительно FTP; TSS — оценка нагрузки тренировки. Дни без тренировок постепенно снижают CTL и ATL. Если в дне есть тренировка с неполными данными, состояние нагрузки не пересчитывается как будто это был отдых.",
                    color = Muted,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}

@Composable
private fun CyclingLoadSummaryMetric(
    title: String,
    value: String,
    detail: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = tint.copy(alpha = 0.14f))) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 9.dp, vertical = 11.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = tint, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            Text(value, color = Ink, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineSmall, maxLines = 1)
            Text(detail, color = Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}

@Composable
private fun CyclingLoadLegend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(9.dp).background(color, RoundedCornerShape(50)))
        Text(label, color = Muted, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun CyclingLoadChart(
    points: List<DailyCyclingLoad>,
    showTsb: Boolean,
    modifier: Modifier = Modifier
) {
    if (points.isEmpty()) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Text("Нет данных", color = Muted, style = MaterialTheme.typography.bodySmall)
        }
        return
    }
    val first = points.first().date.format(DateTimeFormatter.ofPattern("dd.MM.yy", Locale("ru")))
    val middle = points[points.size / 2].date.format(DateTimeFormatter.ofPattern("dd.MM.yy", Locale("ru")))
    val last = points.last().date.format(DateTimeFormatter.ofPattern("dd.MM.yy", Locale("ru")))
    Canvas(modifier) {
        val left = 5.dp.toPx()
        val right = size.width - 5.dp.toPx()
        val top = 8.dp.toPx()
        val bottom = size.height - 8.dp.toPx()
        val valuesA = points.map { if (showTsb) it.tsb else it.ctl }
        val valuesB = if (showTsb) emptyList() else points.map { it.atl }
        val rawMin = if (showTsb) minOf(0.0, valuesA.minOrNull() ?: 0.0) else 0.0
        val rawMax = if (showTsb) maxOf(0.0, valuesA.maxOrNull() ?: 0.0) else maxOf((valuesA + valuesB).maxOrNull() ?: 1.0, 1.0)
        val range = (rawMax - rawMin).coerceAtLeast(1.0)
        fun x(index: Int): Float = if (points.size == 1) (left + right) / 2f else left + (right - left) * index / (points.size - 1).toFloat()
        fun y(value: Double): Float = bottom - ((value - rawMin) / range).toFloat() * (bottom - top)

        for (line in 0..4) {
            val yy = top + (bottom - top) * line / 4f
            drawLine(Muted.copy(alpha = 0.16f), Offset(left, yy), Offset(right, yy), 1.dp.toPx())
        }
        if (showTsb && rawMin < 0.0 && rawMax > 0.0) {
            val zeroY = y(0.0)
            drawLine(Muted.copy(alpha = 0.7f), Offset(left, zeroY), Offset(right, zeroY), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))
        }
        fun drawSeries(values: List<Double>, color: Color) {
            if (values.size == 1) {
                drawCircle(color, radius = 3.dp.toPx(), center = Offset(x(0), y(values[0])))
            } else {
                for (i in 1 until values.size) {
                    drawLine(
                        color,
                        Offset(x(i - 1), y(values[i - 1])),
                        Offset(x(i), y(values[i])),
                        strokeWidth = 2.5.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
        }
        drawSeries(valuesA, if (showTsb) Green else AccentBlue)
        if (!showTsb) drawSeries(valuesB, AccentYellow)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(first, color = Muted, style = MaterialTheme.typography.labelSmall)
        Text(middle, color = Muted, style = MaterialTheme.typography.labelSmall)
        Text(last, color = Muted, style = MaterialTheme.typography.labelSmall)
    }
}
