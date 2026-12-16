package com.nruneev.mygym.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class CorosSyncResult(val imported: Int, val alreadyPresent: Int, val unavailable: Int)

object CorosSyncManager {
    private val dateFormat = DateTimeFormatter.ofPattern("yyyyMMdd")

    suspend fun syncLastMonth(context: Context, dao: WorkoutDao): CorosSyncResult = withContext(Dispatchers.IO) {
        val today = LocalDate.now(ZoneId.systemDefault())
        val firstDay = today.minusDays(29)
        val activities = mutableListOf<JSONObject>()
        var cursor = firstDay
        while (!cursor.isAfter(today)) {
            // Daily windows avoid the per-call 20-record cap truncating a busy week.
            val result = CorosAuthManager.callTool(context, "querySportRecords", JSONObject()
                .put("startDate", cursor.format(dateFormat))
                .put("endDate", cursor.format(dateFormat))
                .put("limit", 20))
            activities += extractActivityObjects(result)
            cursor = cursor.plusDays(1)
        }

        val unique = activities.distinctBy { it.optString("labelId") }
            .filter { it.optString("labelId").isNotBlank() }
        var imported = 0
        var alreadyPresent = 0
        var unavailable = 0

        for (activity in unique) {
            val labelId = activity.optString("labelId")
            val sportType = activity.optInt("sportType", -1)
            if (sportType < 0) { unavailable++; continue }
            if (dao.getWorkoutBySourceKey("COROS", labelId) != null) {
                alreadyPresent++
                continue
            }
            val linksResult = CorosAuthManager.callTool(context, "queryActivityFitFileDownloadUrls",
                JSONObject().put("labelId", labelId).put("sportType", sportType).put("limit", 1))
            val url = extractUrls(linksResult).firstOrNull()
            if (url == null) { unavailable++; continue }
            val bytes = download(url)
            val parsed = FitImporter.parse(bytes, labelId)
            val duplicate = dao.findPotentialDuplicate(
                startTime = parsed.workout.startTime,
                sport = parsed.workout.sport,
                durationSeconds = parsed.workout.durationSeconds
            )
            if (duplicate != null) {
                alreadyPresent++
                continue
            }
            dao.upsertWorkout(parsed.workout.copy(source = "COROS", sourceKey = labelId, isManual = false))
            if (parsed.samples.isNotEmpty()) dao.upsertSamples(parsed.samples)
            imported++
        }
        CorosSyncResult(imported, alreadyPresent, unavailable)
    }

    private fun extractActivityObjects(result: JSONObject): List<JSONObject> {
        val found = mutableListOf<JSONObject>()
        fun walk(value: Any?) {
            when (value) {
                is JSONObject -> {
                    if (value.has("labelId") && (value.has("sportType") || value.has("sportTypeCode"))) found += value
                    val keys = value.keys()
                    while (keys.hasNext()) walk(value.opt(keys.next()))
                }
                is JSONArray -> for (i in 0 until value.length()) walk(value.opt(i))
                is String -> {
                    val trimmed = value.trim()
                    if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
                        runCatching { walk(if (trimmed.startsWith("{")) JSONObject(trimmed) else JSONArray(trimmed)) }
                    } else {
                        Regex("\\{[^{}]*\\}").findAll(trimmed).forEach { match ->
                            runCatching { walk(JSONObject(match.value)) }
                        }
                    }
                }
            }
        }
        walk(result)
        return found
    }

    private fun extractUrls(result: JSONObject): List<String> {
        val textParts = mutableListOf<String>()
        fun walk(value: Any?) {
            when (value) {
                is JSONObject -> {
                    val keys = value.keys()
                    while (keys.hasNext()) walk(value.opt(keys.next()))
                }
                is JSONArray -> for (i in 0 until value.length()) walk(value.opt(i))
                is String -> textParts += value
            }
        }
        walk(result)
        return textParts.flatMap { Regex("https?://[^\\s\\\"<>]+").findAll(it).map { m -> m.value.trimEnd(',', '.', ')', ']') }.toList() }
            .distinct()
    }

    private fun download(url: String): ByteArray {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 20000
            readTimeout = 60000
            instanceFollowRedirects = true
        }
        return try {
            val code = connection.responseCode
            if (code !in 200..299) error("Не удалось скачать FIT из COROS (HTTP $code).")
            connection.inputStream.use { it.readBytes() }
        } finally {
            connection.disconnect()
        }
    }
}
