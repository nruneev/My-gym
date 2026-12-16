package com.nruneev.mygym.data

import android.content.Context
import android.net.Uri
import java.io.ByteArrayInputStream
import com.garmin.fit.Decode
import com.garmin.fit.Mesg
import com.garmin.fit.MesgBroadcaster
import com.garmin.fit.MesgListener
import java.util.Date
import java.util.UUID

data class ParsedFit(val workout: WorkoutEntity, val samples: List<WorkoutSampleEntity>, val warnings: List<String>)

object FitImporter {
    fun parse(context: Context, uri: Uri): ParsedFit {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("Не удалось открыть FIT-файл")
        return parse(bytes, uri.lastPathSegment)
    }

    /** Parses FIT data received from any source without persisting the original bytes. */
    fun parse(bytes: ByteArray, sourceKey: String? = null): ParsedFit {
        require(bytes.isNotEmpty()) { "FIT-файл пуст" }
        val records = mutableListOf<WorkoutSampleEntity>()
        var startTime: Long? = null
        var durationSeconds = 0L
        var distanceMeters: Double? = null
        var avgHr: Int? = null
        var maxHr: Int? = null
        var avgPower: Int? = null
        var maxPower: Int? = null
        var sport = "Другое"
        var subtype = ""
        var sessionStart: Long? = null

        fun value(m: Mesg, field: String): Double? {
            val f = m.getField(field) ?: return null
            if (f.numValues < 1) return null
            return (f.getValue(0) as? Number)?.toDouble()
        }
        fun timestamp(m: Mesg, field: String): Long? {
            val f = m.getField(field) ?: return null
            if (f.numValues < 1) return null
            val v = f.getValue(0)
            return when (v) {
                is Date -> v.time
                is Number -> (v.toLong() + 631065600L) * 1000L
                else -> null
            }
        }

        val decoder = Decode()
        val broadcaster = MesgBroadcaster(decoder)
        broadcaster.addListener(object : MesgListener {
            override fun onMesg(mesg: Mesg) {
                when (mesg.name) {
                    "record" -> {
                        val ts = timestamp(mesg, "timestamp") ?: return
                        val lat = value(mesg, "position_lat")?.times(180.0 / 2147483648.0)
                        val lon = value(mesg, "position_long")?.times(180.0 / 2147483648.0)
                        records += WorkoutSampleEntity(
                            workoutId = "",
                            timestamp = ts,
                            heartRate = value(mesg, "heart_rate")?.toInt(),
                            power = value(mesg, "power")?.toInt(),
                            speedMetersPerSecond = value(mesg, "speed"),
                            cadence = value(mesg, "cadence")?.toInt(),
                            latitude = lat,
                            longitude = lon,
                            altitudeMeters = value(mesg, "altitude")
                        )
                    }
                    "session" -> {
                        sessionStart = timestamp(mesg, "start_time") ?: sessionStart
                        durationSeconds = value(mesg, "total_timer_time")?.toLong() ?: durationSeconds
                        distanceMeters = value(mesg, "total_distance") ?: distanceMeters
                        avgHr = value(mesg, "avg_heart_rate")?.toInt() ?: avgHr
                        maxHr = value(mesg, "max_heart_rate")?.toInt() ?: maxHr
                        avgPower = value(mesg, "avg_power")?.toInt() ?: avgPower
                        maxPower = value(mesg, "max_power")?.toInt() ?: maxPower
                        val sportField = mesg.getField("sport")?.getValue(0)
                        val sportCode = (sportField as? Number)?.toInt()
                        val rawSport = sportField?.toString()?.lowercase().orEmpty()
                        val subSportField = mesg.getField("sub_sport")?.getValue(0)
                        subtype = subSportField?.toString().orEmpty()
                        val subSportCode = (subSportField as? Number)?.toInt()
                        val normalizedSport = rawSport.replace('-', '_').replace(' ', '_')
                        val normalizedSubSport = subtype.lowercase().replace('-', '_').replace(' ', '_')
                        val sportText = "$normalizedSport $normalizedSubSport"
                        sport = when {
                            sportCode == 2 || subSportCode in setOf(5, 6, 7, 8, 28, 29, 46, 47, 48, 49, 58) ||
                                listOf("cycling", "biking", "bike", "road", "gravel", "mountain", "mtb", "indoor_cycling", "spinning", "virtual_cycling")
                                    .any { it in sportText } -> "Велосипед"
                            sportCode == 1 || subSportCode in setOf(1, 2, 3, 4, 45) ||
                                listOf("running", "run", "trail_running", "treadmill")
                                    .any { it in sportText } -> "Бег"
                            sportCode == 5 || subSportCode in setOf(17, 18) ||
                                listOf("swimming", "swim", "open_water")
                                    .any { it in sportText } -> "Плавание"
                            sportCode == 4 || subSportCode in setOf(19, 20, 21, 26) ||
                                listOf("training", "fitness", "strength", "workout")
                                    .any { it in sportText } -> "Силовая"
                            else -> "Другое"
                        }
                    }
                }
            }
        })
        ByteArrayInputStream(bytes).use { input ->
            require(Decode().checkFileIntegrity(input)) { "FIT-файл не прошёл проверку целостности" }
        }
        ByteArrayInputStream(bytes).use { input ->
            decoder.read(input, broadcaster, broadcaster)
        }

        val id = UUID.randomUUID().toString()
        val start = sessionStart ?: records.firstOrNull()?.timestamp ?: System.currentTimeMillis()
        val samples = records.map { it.copy(workoutId = id) }
        val calculatedDuration = if (durationSeconds > 0) durationSeconds else
            if (records.size > 1) (records.last().timestamp - records.first().timestamp) / 1000L else 0L
        val calculatedDistance = distanceMeters ?: records.lastOrNull()?.let { last ->
            records.firstOrNull()?.let { first -> if (last.timestamp > first.timestamp) null else null }
        }
        val calculatedHr = avgHr ?: samples.mapNotNull { it.heartRate }.takeIf { it.isNotEmpty() }?.average()?.toInt()
        val workout = WorkoutEntity(
            id = id,
            startTime = start,
            sport = sport,
            subtype = subtype,
            durationSeconds = calculatedDuration,
            activeSeconds = calculatedDuration,
            distanceMeters = calculatedDistance,
            avgHeartRate = calculatedHr,
            maxHeartRate = maxHr ?: samples.mapNotNull { it.heartRate }.maxOrNull(),
            avgPower = avgPower ?: samples.mapNotNull { it.power }.takeIf { it.isNotEmpty() }?.average()?.toInt(),
            maxPower = maxPower ?: samples.mapNotNull { it.power }.maxOrNull(),
            avgCadence = samples.mapNotNull { it.cadence }.takeIf { it.isNotEmpty() }?.average()?.toInt(),
            source = "FIT",
            sourceKey = sourceKey,
            isManual = false
        )
        return ParsedFit(workout, samples, if (records.isEmpty()) listOf("В FIT нет временных записей.") else emptyList())
    }
}
