package com.nruneev.mygym.data

import android.content.Context
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class CorosSyncResult(val saved: Int, val errors: List<String>, val syncedAt: Long)

object CorosMetricsSync {
    private val date8 = Regex("""20\\d{6}""")
    private val isoDate = Regex("""20\\d{2}-\\d{2}-\\d{2}""")

    suspend fun sync(context: Context, dao: WorkoutDao): CorosSyncResult {
        val errors = mutableListOf<String>()
        val values = mutableListOf<ProfileMetricEntity>()
        val today = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)

        suspend fun read(label: String, tool: String, args: JSONObject = JSONObject()): String? {
            return try {
                val response = CorosAuthManager.callTool(context, tool, args)
                val blocks = response.optJSONArray("content")
                if (blocks == null) response.toString() else (0 until blocks.length()).mapNotNull { i ->
                    blocks.optJSONObject(i)?.optString("text")?.takeIf { it.isNotBlank() }
                }.joinToString("\\n")
            } catch (e: Exception) {
                errors += "$label: ${e.message ?: e.javaClass.simpleName}"
                null
            }
        }

        fun add(key: String, value: Double?, unit: String, date: String, sourceKey: String = date) {
            if (value == null || !value.isFinite()) return
            val day = runCatching { LocalDate.parse(date).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() }.getOrNull()
                ?: runCatching { LocalDate.parse(date, DateTimeFormatter.BASIC_ISO_DATE).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() }.getOrNull()
                ?: return
            values += ProfileMetricEntity(metricKey = key, value = value, unit = unit, effectiveAt = day, source = "COROS", sourceKey = "$key|$sourceKey")
        }

        val daily = read("Ежедневные показатели", "queryDailyHealthData", JSONObject().put("days", 30))
        daily?.let { text ->
            val dates = date8.findAll(text).map { it.value }.toList()
            dates.forEachIndexed { index, date ->
                val from = text.indexOf(date)
                val next = if (index + 1 < dates.size) text.indexOf(dates[index + 1], from + date.length).takeIf { it >= 0 } ?: text.length else text.length
                val block = text.substring(from, next)
                val iso = LocalDate.parse(date, DateTimeFormatter.BASIC_ISO_DATE).toString()
                Regex("""Test RHR:\\s*(\\d+)\\s*bpm""", RegexOption.IGNORE_CASE).find(block)?.groupValues?.get(1)?.toDoubleOrNull()?.let { add("Пульс в покое", it, "уд/мин", iso) }
                Regex("""Heart Rate:\\s*Avg\\s*(\\d+)\\s*bpm\\s*\\|\\s*Min\\s*(\\d+)\\s*bpm\\s*\\|\\s*Max\\s*(\\d+)\\s*bpm""", RegexOption.IGNORE_CASE).find(block)?.let {
                    add("Средний пульс за день", it.groupValues[1].toDoubleOrNull(), "уд/мин", iso)
                    add("Максимальный пульс за день", it.groupValues[3].toDoubleOrNull(), "уд/мин", iso)
                }
                Regex("""Average Stress:\\s*(\\d+)""", RegexOption.IGNORE_CASE).find(block)?.groupValues?.get(1)?.toDoubleOrNull()?.let { add("Стресс", it, "балл", iso) }
            }
        }

        val hrv = read("HRV", "querySleepHrv", JSONObject().put("days", 7))
        hrv?.let { text ->
            Regex("""(20\\d{2}-\\d{2}-\\d{2}):\\s*HRV Avg:\\s*(\\d+)\\s*ms""").findAll(text).forEach {
                add("HRV", it.groupValues[2].toDoubleOrNull(), "мс", it.groupValues[1])
            }
        }

        val sleep = read("Сон", "querySleepOverview", JSONObject().put("days", 30))
        sleep?.let { text ->
            val dates = isoDate.findAll(text).map { it.value }.toList().distinct()
            dates.forEachIndexed { index, date ->
                val from = text.indexOf(date)
                val next = if (index + 1 < dates.size) text.indexOf(dates[index + 1], from + date.length).takeIf { it >= 0 } ?: text.length else text.length
                val block = text.substring(from, next)
                Regex("""Sleep Score:\\s*(\\d+)""").find(block)?.groupValues?.get(1)?.toDoubleOrNull()?.let { add("Оценка сна", it, "балл", date) }
                Regex("""Daily Sleep:\\s*(?:(\\d+)h\\s*)?(\\d+)min""").find(block)?.let {
                    val minutes = (it.groupValues[1].toIntOrNull() ?: 0) * 60 + (it.groupValues[2].toIntOrNull() ?: 0)
                    add("Продолжительность сна", minutes.toDouble(), "мин", date)
                }
                Regex("""Deep Sleep Ratio:\\s*(\\d+)%""").find(block)?.groupValues?.get(1)?.toDoubleOrNull()?.let { add("Глубокий сон", it, "%", date) }
                Regex("""Light Sleep Ratio:\\s*(\\d+)%""").find(block)?.groupValues?.get(1)?.toDoubleOrNull()?.let { add("Лёгкий сон", it, "%", date) }
                Regex("""REM Ratio:\\s*(\\d+)%""").find(block)?.groupValues?.get(1)?.toDoubleOrNull()?.let { add("REM-сон", it, "%", date) }
            }
        }

        val evo = read("EvoLab", "queryEvoLab", JSONObject().put("section", "overview"))
        evo?.let { text ->
            val date = LocalDate.now().toString()
            Regex("""VO2max:\\s*([0-9]+(?:\\.[0-9]+)?)""", RegexOption.IGNORE_CASE).find(text)?.groupValues?.get(1)?.toDoubleOrNull()?.let { add("VO₂max", it, "мл/кг/мин", date, "current") }
            Regex("""Running Level:\\s*([0-9]+(?:\\.[0-9]+)?)""", RegexOption.IGNORE_CASE).find(text)?.groupValues?.get(1)?.toDoubleOrNull()?.let { add("Уровень бега", it, "балл", date, "current") }
            Regex("""Threshold Pace:\\s*(\\d+):(\\d+)\\s*/km""", RegexOption.IGNORE_CASE).find(text)?.let {
                add("Пороговый темп", (it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt()).toDouble(), "сек/км", date, "current")
            }
            Regex("""Threshold Heart Rate:\\s*(\\d+)\\s*bpm""", RegexOption.IGNORE_CASE).find(text)?.groupValues?.get(1)?.toDoubleOrNull()?.let { add("Пороговый пульс", it, "уд/мин", date, "current") }
        }

        val cycling = read("Рекорды велосипеда", "queryPersonalRecords", JSONObject().put("sport", "cycle"))
        cycling?.let { text ->
            Regex("""(60|300|600|1200|1800|3600)\\s*s power:\\s*(\\d+)\\s*W""", RegexOption.IGNORE_CASE).findAll(text).forEach {
                val seconds = it.groupValues[1].toInt()
                val label = when (seconds) { 60 -> "1 мин"; 300 -> "5 мин"; 600 -> "10 мин"; 1200 -> "20 мин"; 1800 -> "30 мин"; else -> "60 мин" }
                add("Мощность $label", it.groupValues[2].toDoubleOrNull(), "Вт", LocalDate.now().toString(), "best")
            }
        }

        val running = read("Рекорды бега", "queryPersonalRecords", JSONObject().put("sport", "run"))
        running?.let { text ->
            Regex("""(1 km|5 km|10 km|Half Marathon|Marathon):\\s*(\\d+):(\\d{2})""", RegexOption.IGNORE_CASE).findAll(text).forEach {
                val seconds = it.groupValues[2].toInt() * 60 + it.groupValues[3].toInt()
                add("Рекорд ${it.groupValues[1]}", seconds.toDouble(), "сек", LocalDate.now().toString(), "best")
            }
        }

        values.distinctBy { it.metricKey to it.sourceKey }.forEach { dao.upsertMetric(it) }
        return CorosSyncResult(values.distinctBy { it.metricKey to it.sourceKey }.size, errors, System.currentTimeMillis())
    }
}
