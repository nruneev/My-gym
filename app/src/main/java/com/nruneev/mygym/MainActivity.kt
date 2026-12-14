package com.nruneev.mygym

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Bg = Color(0xFF101411)
private val Panel = Color(0xFF1B231D)
private val Green = Color(0xFF9BE36D)
private val Muted = Color(0xFF9BA99C)
private val exerciseNames = listOf(
    "Гравитрон на брусьях",
    "Жим ногами в тренажёре",
    "Сгибания на бицепс с гантелями",
    "Верхняя тяга",
    "Разведение рук на дельты в тренажёре"
)
private data class GymSet(val kg: String = "", val reps: String = "")
private data class ExerciseEntry(val name: String, val sets: MutableList<GymSet> = mutableListOf(GymSet()))
private data class Session(val date: String, val entries: MutableList<ExerciseEntry> = mutableListOf())

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { GymApp(this) }
    }
}

private fun loadSessions(context: Context): MutableList<Session> = try {
    val raw = context.getSharedPreferences("mygym", Context.MODE_PRIVATE).getString("sessions", "[]") ?: "[]"
    val arr = JSONArray(raw)
    MutableList(arr.length()) { i ->
        val obj = arr.getJSONObject(i)
        val exArr = obj.getJSONArray("entries")
        val entries = MutableList(exArr.length()) { j ->
            val ex = exArr.getJSONObject(j)
            val setArr = ex.getJSONArray("sets")
            val sets = MutableList(setArr.length()) { k ->
                val s = setArr.getJSONObject(k)
                GymSet(s.optString("kg"), s.optString("reps"))
            }
            ExerciseEntry(ex.getString("name"), sets)
        }
        Session(obj.getString("date"), entries)
    }
} catch (_: Exception) { mutableListOf() }

private fun saveSessions(context: Context, sessions: List<Session>) {
    val arr = JSONArray()
    sessions.forEach { session ->
        val exArr = JSONArray()
        session.entries.forEach { ex ->
            val setArr = JSONArray()
            ex.sets.forEach { set -> setArr.put(JSONObject().put("kg", set.kg).put("reps", set.reps)) }
            exArr.put(JSONObject().put("name", ex.name).put("sets", setArr))
        }
        arr.put(JSONObject().put("date", session.date).put("entries", exArr))
    }
    context.getSharedPreferences("mygym", Context.MODE_PRIVATE).edit().putString("sessions", arr.toString()).apply()
}
private fun today() = SimpleDateFormat("d MMMM yyyy", Locale("ru")).format(Date())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GymApp(context: Context) {
    val sessions = remember { mutableStateListOf<Session>().also { it.addAll(loadSessions(context)) } }
    var selectedSession by remember { mutableIntStateOf(0) }
    var tab by remember { mutableIntStateOf(0) }
    var showPicker by remember { mutableStateOf(false) }
    var chosenExercise by remember { mutableStateOf(exerciseNames.first()) }
    var expandedHistory by remember { mutableIntStateOf(-1) }
    var revision by remember { mutableIntStateOf(0) }
    fun changed() { saveSessions(context, sessions); revision++ }
    fun ensureSession(): Int {
        if (sessions.isEmpty()) sessions.add(Session(today()))
        return sessions.lastIndex
    }
    val session = sessions.getOrNull(selectedSession.coerceIn(0, (sessions.size - 1).coerceAtLeast(0)))
    revision
    MaterialTheme(colorScheme = darkColorScheme(
        background = Bg, surface = Panel, primary = Green, onPrimary = Color(0xFF172012),
        onBackground = Color.White, onSurface = Color.White, secondary = Muted
    )) {
        Scaffold(containerColor = Bg, bottomBar = {
            NavigationBar(containerColor = Panel) {
                NavigationBarItem(selected = tab == 0, onClick = { tab = 0 }, icon = { Icon(Icons.Default.Home, null) }, label = { Text("Тренировка") })
                NavigationBarItem(selected = tab == 1, onClick = { tab = 1 }, icon = { Icon(Icons.Default.History, null) }, label = { Text("История") })
                NavigationBarItem(selected = tab == 2, onClick = { tab = 2 }, icon = { Icon(Icons.Default.FitnessCenter, null) }, label = { Text("Упражнения") })
            }
        }) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp)) {
                Spacer(Modifier.height(18.dp))
                Text("MY GYM", color = Green, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Text(listOf("Тренировка", "История занятий", "Упражнения")[tab], style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(16.dp))
                when (tab) {
                    0 -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(session?.date ?: today(), color = Muted, modifier = Modifier.weight(1f))
                            OutlinedButton(onClick = { sessions.add(Session(today())); selectedSession = sessions.lastIndex; changed() }) {
                                Icon(Icons.Default.Add, null); Spacer(Modifier.width(4.dp)); Text("Новое занятие")
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        if (session == null || session.entries.isEmpty()) {
                            EmptyState("Пока нет упражнений", "Добавь первое упражнение в сегодняшнюю тренировку.")
                        } else {
                            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                itemsIndexed(session.entries.toList()) { index, entry ->
                                    ExerciseCard(entry,
                                        onAddSet = { entry.sets.add(GymSet()); changed() },
                                        onRemove = { session.entries.removeAt(index); changed() },
                                        onSetChange = { setIndex, set -> entry.sets[setIndex] = set; changed() },
                                        onRemoveSet = { setIndex -> if (entry.sets.size > 1) entry.sets.removeAt(setIndex); changed() })
                                }
                            }
                        }
                        Button(onClick = { showPicker = true }, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp), shape = RoundedCornerShape(14.dp)) {
                            Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("Добавить упражнение")
                        }
                    }
                    1 -> {
                        if (sessions.isEmpty()) EmptyState("История пуста", "Твои занятия появятся здесь.")
                        else LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            itemsIndexed(sessions.indices.reversed().toList()) { _, realIndex ->
                                val item = sessions[realIndex]
                                Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(16.dp)) {
                                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f).clickable { expandedHistory = if (expandedHistory == realIndex) -1 else realIndex }) {
                                                Text(item.date, fontWeight = FontWeight.Bold)
                                                Text("${item.entries.size} упражнений · ${item.entries.sumOf { it.sets.size }} подходов", color = Muted)
                                            }
                                            IconButton(onClick = { sessions.removeAt(realIndex); selectedSession = (sessions.size - 1).coerceAtLeast(0); changed() }) {
                                                Icon(Icons.Default.Delete, "Удалить занятие", tint = Color(0xFFFF7B72))
                                            }
                                        }
                                        if (expandedHistory == realIndex) item.entries.forEach { ex ->
                                            Text(ex.name, color = Green, modifier = Modifier.padding(top = 8.dp))
                                            ex.sets.forEachIndexed { i, set -> Text("Подход ${i + 1}: ${set.kg} кг × ${set.reps}", color = Muted) }
                                        }
                                        TextButton(onClick = { selectedSession = realIndex; tab = 0 }) { Text("Открыть тренировку") }
                                    }
                                }
                            }
                        }
                    }
                    else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        itemsIndexed(exerciseNames) { _, name ->
                            val allSets = sessions.flatMap { s -> s.entries.filter { it.name == name }.flatMap { it.sets } }
                            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(16.dp)) {
                                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                                    Text(emoji(name), style = MaterialTheme.typography.headlineLarge)
                                    Text(name, fontWeight = FontWeight.Bold)
                                    Text(hint(name), color = Muted, style = MaterialTheme.typography.bodySmall)
                                    Spacer(Modifier.height(8.dp))
                                    TechniqueBlock(name)
                                    if (allSets.isNotEmpty()) {
                                        Spacer(Modifier.height(8.dp)); Text("Динамика веса", color = Green)
                                        MiniChart(allSets.mapNotNull { it.kg.replace(',', '.').toFloatOrNull() })
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (showPicker) {
            AlertDialog(onDismissRequest = { showPicker = false },
                title = { Text("Выбрать упражнение") },
                text = { Column { exerciseNames.forEach { name ->
                    Row(Modifier.fillMaxWidth().clickable { chosenExercise = name }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = chosenExercise == name, onClick = { chosenExercise = name }); Text(name)
                    }
                } } },
                confirmButton = { TextButton(onClick = {
                    val idx = ensureSession()
                    if (sessions[idx].entries.none { it.name == chosenExercise }) sessions[idx].entries.add(ExerciseEntry(chosenExercise))
                    selectedSession = idx; changed(); showPicker = false
                }) { Text("Добавить") } },
                dismissButton = { TextButton(onClick = { showPicker = false }) { Text("Отмена") } }
            )
        }
    }
}

@Composable
private fun ExerciseCard(entry: ExerciseEntry, onAddSet: () -> Unit, onRemove: () -> Unit, onSetChange: (Int, GymSet) -> Unit, onRemoveSet: (Int) -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(emoji(entry.name), style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.width(10.dp)); Text(entry.name, modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold)
                IconButton(onClick = onRemove) { Icon(Icons.Default.Delete, "Удалить упражнение", tint = Color(0xFFFF7B72)) }
            }
            Text(hint(entry.name), color = Muted, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(6.dp))
            TechniqueBlock(entry.name)
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth()) {
                Text("№", color = Muted, modifier = Modifier.weight(0.35f))
                Text(if (entry.name.startsWith("Гравитрон")) "ПОМОЩЬ, КГ" else "ВЕС, КГ", color = Muted, modifier = Modifier.weight(1f))
                Text("ПОВТОРЫ", color = Muted, modifier = Modifier.weight(1f))
            }
            entry.sets.forEachIndexed { i, set ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 5.dp)) {
                    Text("${i + 1}", modifier = Modifier.weight(0.35f), color = Green, fontWeight = FontWeight.Bold)
                    NumberField(set.kg, "кг", Modifier.weight(1f)) { onSetChange(i, set.copy(kg = it)) }
                    Spacer(Modifier.width(8.dp))
                    NumberField(set.reps, "раз", Modifier.weight(1f)) { onSetChange(i, set.copy(reps = it)) }
                    if (entry.sets.size > 1) IconButton(onClick = { onRemoveSet(i) }, modifier = Modifier.size(36.dp)) { Icon(Icons.Default.Delete, null, tint = Muted) }
                }
            }
            TextButton(onClick = onAddSet) { Icon(Icons.Default.Add, null); Text("Добавить подход") }
        }
    }
}
@Composable
private fun TechniqueBlock(name: String) {
    var expanded by remember(name) { mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF222D24)),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(Modifier.fillMaxWidth()) {
            TextButton(
                onClick = { expanded = !expanded },
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
            ) {
                Text("Техника выполнения", color = Green, modifier = Modifier.weight(1f))
                Text(if (expanded) "−" else "+", color = Green, fontWeight = FontWeight.Bold)
            }
            if (expanded) {
                Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
                    Text(technique(name), color = Color.White, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                    Text("Обрати внимание", color = Green, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium)
                    Text(techniqueFocus(name), color = Muted, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

private fun technique(name: String) = when {
    name.startsWith("Гравитрон") -> "Встань на платформу, возьмись за брусья и опускайся контролируемо. Из нижней точки выжимай себя вверх без рывка, сохраняя устойчивое положение корпуса."
    name.startsWith("Жим") -> "Сядь так, чтобы таз и спина плотно прилегали к спинке. Поставь стопы на платформу примерно на ширине плеч, плавно опускай платформу до комфортной глубины и выжимай её без резкого разгибания коленей."
    name.startsWith("Сгибания") -> "Встань устойчиво, держи локти рядом с корпусом. Сгибай руки без раскачивания, поднимай гантели плавно и медленно опускай в исходное положение."
    name.startsWith("Верхняя тяга") -> "Сядь, зафиксируй бёдра под валиками и возьмись за рукоять. Потяни её к верхней части груди, направляя локти вниз, затем плавно выпрями руки."
    else -> "Сядь ровно и прижми спину к опоре. Слегка согнутыми руками плавно разводи рукояти в стороны, затем медленно верни их в исходное положение."
}

private fun techniqueFocus(name: String) = when {
    name.startsWith("Гравитрон") -> "Не раскачивайся и не проваливай плечи. Двигайся в комфортной амплитуде; уменьшая противовес, постепенно повышай нагрузку."
    name.startsWith("Жим") -> "Колени направлены туда же, куда носки. Не отрывай таз от сиденья и не блокируй колени в верхней точке."
    name.startsWith("Сгибания") -> "Не помогай себе корпусом и не уводи локти вперёд. Запястья держи нейтрально, не бросай гантели вниз."
    name.startsWith("Верхняя тяга") -> "Не отклоняй корпус назад и не тяни рукоять за голову. Не дёргай вес и не поднимай плечи к ушам."
    else -> "Не поднимай плечи и не превращай движение в мах. Не выпрямляй локти полностью; выбирай вес, который позволяет сохранять контроль."
}

@Composable
private fun NumberField(value: String, label: String, modifier: Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(value = value, onValueChange = { onChange(it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(6)) },
        modifier = modifier, singleLine = true, placeholder = { Text(label, color = Muted) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), shape = RoundedCornerShape(10.dp),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Green, unfocusedBorderColor = Color(0xFF39453B), cursorColor = Green))
}
@Composable
private fun MiniChart(values: List<Float>) {
    if (values.size < 2) { Text("Добавь ещё подходы, чтобы увидеть динамику.", color = Muted, style = MaterialTheme.typography.bodySmall); return }
    Canvas(Modifier.fillMaxWidth().height(76.dp).padding(vertical = 8.dp)) {
        val min = values.minOrNull() ?: 0f
        val max = values.maxOrNull() ?: 1f
        val range = (max - min).takeIf { it > 0f } ?: 1f
        val points = values.mapIndexed { i, v -> Offset(size.width * i / (values.size - 1), size.height - ((v - min) / range * (size.height - 12.dp.toPx())) - 6.dp.toPx()) }
        for (i in 0 until points.lastIndex) drawLine(Green, points[i], points[i + 1], strokeWidth = 3.dp.toPx())
        points.forEach { drawCircle(Green, 4.dp.toPx(), it) }
    }
}
@Composable
private fun EmptyState(title: String, subtitle: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("🏋️", style = MaterialTheme.typography.displayMedium); Spacer(Modifier.height(12.dp))
        Text(title, fontWeight = FontWeight.Bold); Text(subtitle, color = Muted, style = MaterialTheme.typography.bodySmall)
    }
}
private fun emoji(name: String) = when {
    name.startsWith("Гравитрон") -> "💪"
    name.startsWith("Жим") -> "🦵"
    name.startsWith("Сгибания") -> "🏋️"
    name.startsWith("Верхняя тяга") -> "🔩"
    else -> "🙆"
}
private fun hint(name: String) = when {
    name.startsWith("Гравитрон") -> "Записывай вес противовеса: чем меньше помощь, тем сложнее."
    name.startsWith("Жим") -> "Записывай рабочий вес на тренажёре."
    name.startsWith("Сгибания") -> "Указывай вес одной гантели."
    name.startsWith("Верхняя тяга") -> "Вес на верхнем блоке."
    else -> "Разведение рук на заднюю и среднюю дельту."
}
