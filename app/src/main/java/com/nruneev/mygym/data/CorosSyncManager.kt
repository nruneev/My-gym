package com.nruneev.mygym.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class CorosSyncResult(
    val imported: Int,
    val alreadyPresent: Int,
    val unavailable: Int,
    val diagnostics: String
)

object CorosSyncManager {
    private val dateFormat = DateTimeFormatter.ofPattern("yyyyMMdd")

    suspend fun syncLastMonth(context: Context, dao: WorkoutDao): CorosSyncResult = withContext(Dispatchers.IO) {
        val log = mutableListOf<String>()
        var toolNames = "не удалось получить"
        runCatching {
            val tools = CorosAuthManager.listTools(context)
            val array = tools.optJSONArray("tools")
            toolNames = if (array == null) {
                "tools[] отсутствует; keys=${tools.keys().asSequence().toList()}"
            } else {
                (0 until array.length()).mapNotNull { i ->
                    array.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() }
                }.joinToString()
            }
        }.onFailure { log += "tools/list ERROR: ${it.javaClass.simpleName}: ${it.message}" }
        log += "Доступные инструменты: $toolNames"

        val today = LocalDate.now(ZoneId.systemDefault())
        val firstDay = today.minusDays(29)
        val urls = linkedSetOf<String>()
        var windowStart = firstDay
        var successfulDateCalls = 0
        var failedDateCalls = 0

        // COROS accepts date ranges and returns up to 10 links per call.
        // Keep the number of MCP calls low: one request per 10-day window,
        // rather than 30 separate daily requests in a single MCP session.
        while (!windowStart.isAfter(today)) {
            val windowEnd = minOf(windowStart.plusDays(9), today)
            val startDate = windowStart.format(dateFormat)
            val endDate = windowEnd.format(dateFormat)
            try {
                val result = CorosAuthManager.callTool(
                    context,
                    "queryActivityFitFileDownloadUrls",
                    JSONObject()
                        .put("startDate", startDate)
                        .put("endDate", endDate)
                        .put("limit", 10)
                )
                successfulDateCalls++
                val found = extractUrls(result)
                urls += found
                log += "$startDate–$endDate: ссылок найдено ${found.size}"
                if (found.isEmpty()) {
                    log += "Ответ COROS: ${result.toString().take(500)}"
                }
            } catch (e: Exception) {
                failedDateCalls++
                log += "$startDate–$endDate: ERROR ${e.javaClass.simpleName}: ${e.message}"
            }
            windowStart = windowEnd.plusDays(1)
        }

        log.add(0, "Период: $firstDay — $today")
        log.add(1, "Запросов дат: ${successfulDateCalls + failedDateCalls}; успешно: $successfulDateCalls; ошибок: $failedDateCalls")
        log.add(2, "Уникальных FIT-ссылок: ${urls.size}")

        var imported = 0
        var alreadyPresent = 0
        var unavailable = 0
        var downloaded = 0

        for (url in urls) {
            try {
                val bytes = download(url)
                downloaded++
                val parsed = FitImporter.parse(bytes, stableSourceKey(url))
                val sourceKey = "coros_${parsed.workout.startTime}_${parsed.workout.sport}"
                if (dao.getWorkoutBySourceKey("COROS", sourceKey) != null) {
                    alreadyPresent++
                    continue
                }
                val duplicate = dao.findPotentialDuplicate(
                    startTime = parsed.workout.startTime,
                    sport = parsed.workout.sport,
                    durationSeconds = parsed.workout.durationSeconds
                )
                if (duplicate != null) {
                    alreadyPresent++
                    continue
                }
                dao.upsertWorkout(parsed.workout.copy(source = "COROS", sourceKey = sourceKey, isManual = false))
                if (parsed.samples.isNotEmpty()) dao.upsertSamples(parsed.samples)
                imported++
            } catch (e: Exception) {
                unavailable++
                if (log.size < 30) log += "FIT ERROR: ${e.javaClass.simpleName}: ${e.message}"
            }
        }
        log += "Скачано FIT: $downloaded; импортировано: $imported; дубликатов: $alreadyPresent; ошибок FIT: $unavailable"
        CorosSyncResult(imported, alreadyPresent, unavailable, log.joinToString("\n"))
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
        return textParts.flatMap { text ->
            Regex("""https?://[^\s"<>]+""").findAll(text)
                .map { it.value.trimEnd(',', '.', ')', ']') }.toList()
        }.distinct()
    }

    private fun stableSourceKey(url: String): String {
        val path = runCatching { URL(url).path }.getOrDefault(url.substringBefore('?'))
        val digest = MessageDigest.getInstance("SHA-256").digest(path.toByteArray(Charsets.UTF_8))
        return digest.take(12).joinToString("") { "%02x".format(it) }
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
