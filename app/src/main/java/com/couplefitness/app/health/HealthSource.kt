package com.couplefitness.app.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.couplefitness.app.domain.HealthDay
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId

/** Where health data comes from (Health Connect on a device, a fake in tests). */
interface HealthSource {
    /** Health Connect is installed and usable on this device. */
    fun available(): Boolean
    suspend fun hasPermissions(): Boolean
    suspend fun read(date: LocalDate): HealthDay
}

class HealthConnectSource(private val context: Context) : HealthSource {
    companion object {
        val PERMISSIONS = setOf(
            HealthPermission.getReadPermission(SleepSessionRecord::class),
            HealthPermission.getReadPermission(ExerciseSessionRecord::class),
            HealthPermission.getReadPermission(StepsRecord::class),
            HealthPermission.getReadPermission(HydrationRecord::class),
        )
        const val PROVIDER = "com.google.android.apps.healthdata"
    }

    private val client by lazy { HealthConnectClient.getOrCreate(context) }

    override fun available() = HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE

    /** At least one permission: users may share only some of the data. */
    override suspend fun hasPermissions() = client.permissionController.getGrantedPermissions().any { it in PERMISSIONS }

    override suspend fun read(date: LocalDate): HealthDay {
        val zone = ZoneId.systemDefault()
        val start = date.atStartOfDay(zone).toInstant()
        val end = date.plusDays(1).atStartOfDay(zone).toInstant()
        val granted = client.permissionController.getGrantedPermissions()
        fun has(p: kotlin.reflect.KClass<out androidx.health.connect.client.records.Record>) = HealthPermission.getReadPermission(p) in granted

        // "Last night": sleep sessions that ended between midnight and 16:00 today.
        val sleep = if (has(SleepSessionRecord::class)) {
            val noonish = date.atTime(16, 0).atZone(zone).toInstant()
            client.readRecords(ReadRecordsRequest(SleepSessionRecord::class, TimeRangeFilter.between(start.minus(Duration.ofHours(18)), noonish)))
                .records.filter { it.endTime > start && it.endTime <= noonish }
                .sumOf { Duration.between(it.startTime, it.endTime).toMinutes() }.toInt()
        } else null
        val exercise = if (has(ExerciseSessionRecord::class)) {
            client.readRecords(ReadRecordsRequest(ExerciseSessionRecord::class, TimeRangeFilter.between(start, end)))
                .records.sumOf { Duration.between(it.startTime, it.endTime).toMinutes() }.toInt()
        } else null
        val agg = setOfNotNull(
            StepsRecord.COUNT_TOTAL.takeIf { has(StepsRecord::class) },
            HydrationRecord.VOLUME_TOTAL.takeIf { has(HydrationRecord::class) },
        )
        val totals = if (agg.isNotEmpty()) client.aggregate(AggregateRequest(agg, TimeRangeFilter.between(start, end))) else null
        return HealthDay(
            sleepMinutes = sleep,
            exerciseMinutes = exercise,
            steps = totals?.get(StepsRecord.COUNT_TOTAL)?.toInt(),
            waterMl = totals?.get(HydrationRecord.VOLUME_TOTAL)?.inMilliliters?.toInt(),
        )
    }
}
