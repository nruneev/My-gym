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

data class CorosSyncResult(val imported: Int, val alreadyPresent: Int, val unavailable: Int)

object CorosSyncManager {
    private val dateFormat = DateTimeFormatter.ofPattern("yyyyMMdd")

    /**
     * COROS renders querySportRecords as human-readable text (for example
     * "Sport(9807) — 2026-10-03"), not as activity JSON objects. Query FIT
     * download URLs directly by date instead, which avoids trying to infer
     * labelId/sportType from that presentation text.
     */
    suspend fun syncLastMonth(context: Context, dao: WorkoutDao): CorosSyncResult = withContext(Dispatchers.IO) {
        val today = LocalDate.now(ZoneId.systemDefault())
        val firstDay = today.minusDays(29)
        val urls = linkedSetOf<String>()
        var cursor = firstDay

        while (!cursor.isAfter(today)) {
            val date = cursor.format(dateFormat)
            val result = CorosAuthManager.callTool(
                context,
                "queryActivityFitFileDownloadUrls",
                JSONObject()
                    .put("startDate", date)
                    .put("endDate", date)
                    .put("limit", 10)
            )
            urls += extractUrls(result)
            cursor = cursor.plusDays(1)
        }

        var imported = 0
        var alreadyPresent = 0
        var unavailable = 0

        for (url in urls) {
            try {
                val bytes = download(url)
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

                dao.upsertWorkout(
                    parsed.workout.copy(source = "COROS", sourceKey = sourceKey, isManual = false)
                )
                if (parsed.samples.isNotEmpty()) dao.upsertSamples(parsed.samples)
                imported++
            } catch (_: Exception) {
                // A single unavailable/expired FIT link must not abort the whole sync.
                unavailable++
            }
        }

        CorosSyncResult(imported, alreadyPresent, unavailable)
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
                .map { it.value.trimEnd(',', '.', ')', ']') }
                .toList()
        }.distinct()
    }

    private fun stableSourceKey(url: String): String {
        // Signed query parameters can change, so hash only the URL path.
        val path = runCatching { URL(url).path }.getOrDefault(url.substringBefore('?'))
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(path.toByteArray(Charsets.UTF_8))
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
