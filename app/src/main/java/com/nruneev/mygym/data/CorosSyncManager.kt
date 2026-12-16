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

    suspend fun syncLastMonth(context: Context, dao: WorkoutDao, daysBack: Long = 29): CorosSyncResult = withContext(Dispatchers.IO) {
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
        val firstDay = today.minusDays(daysBack.coerceAtLeast(1))
        val urls = linkedSetOf<String>()
        var successfulDateCalls = 0
        var failedDateCalls = 0
        var activityCount = 0
        var successfulFitCalls = 0
        var failedFitCalls = 0

        // COROS returns activity records as human-readable text, not JSON.
        // Extract the paired LabelId + SportType values from each record.
        try {
            val records = CorosAuthManager.callTool(
                context,
                "querySportRecords",
                JSONObject()
                    .put("startDate", firstDay.format(dateFormat))
                    .put("endDate", today.format(dateFormat))
                    .put("limit", 50)
            )
            successfulDateCalls++
            val recordText = buildString {
                val parts = records.optJSONArray("content")
                if (parts != null) {
                    for (i in 0 until parts.length()) {
                        val part = parts.optJSONObject(i)
                        if (part?.optString("type") == "text") append(part.optString("text")).append("\\n")
                    }
                } else append(records.toString())
            }
            val activities = Regex("""LabelId:\s*(\d+)\s*\|\s*SportType:\s*(\d+)""")
                .findAll(recordText)
                .map { it.groupValues[1] to it.groupValues[2] }
                .distinct()
                .toList()
            activityCount = activities.size
            log += "querySportRecords: найдено активностей: ${activities.size}"
            if (activities.isEmpty()) {
                log += "Фрагмент ответа: ${recordText.take(1800)}"
            }

            // Fetch each activity by its own identifier and sport code.
            // COROS limits FIT downloads/links to 50 files per user per 24h.
            for ((labelId, sportType) in activities.take(45)) {
                try {
                    val fitResult = CorosAuthManager.callTool(
                        context,
                        "queryActivityFitFileDownloadUrls",
                        JSONObject().put("labelId", labelId).put("sportType", sportType)
                    )
                    successfulFitCalls++
                    val found = extractUrls(fitResult)
                    urls += found
                    if (found.isEmpty() && successfulFitCalls <= 5) {
                        log += "FIT URL для LabelId=$labelId SportType=$sportType не найден; ответ: ${fitResult.toString().take(900)}"
                    }
                } catch (e: Exception) {
                    failedFitCalls++
                    if (failedFitCalls <= 10) {
                        log += "FIT URL ERROR LabelId=$labelId SportType=$sportType: ${e.javaClass.simpleName}: ${e.message}"
                    }
                }
            }
        } catch (e: Exception) {
            failedDateCalls++
            log += "querySportRecords ERROR: ${e.javaClass.simpleName}: ${e.message}"
        }

        log.add(0, "Период: $firstDay — $today")
        log.add(1, "Запросов списка активностей: ${successfulDateCalls + failedDateCalls}; успешно: $successfulDateCalls; ошибок: $failedDateCalls; найдено активностей: $activityCount")
        log.add(2, "FIT-запросов: ${successfulFitCalls + failedFitCalls}; успешно: $successfulFitCalls; ошибок: $failedFitCalls; уникальных ссылок: ${urls.size}")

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
                if (dao.isCorosWorkoutDeleted(sourceKey)) {
                    alreadyPresent++
                    continue
                }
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
