package com.example.domain.calculator

import com.example.domain.model.ClinicalDayOfWeek
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

/**
 * Utility for consistent Western Indonesian Time (WIB / Asia/Jakarta, UTC+7)
 * timestamps, daily fluid reset keys, and idempotency keys across devices.
 */
object WibTimeUtils {
    private const val WIB_ZONE_ID = "Asia/Jakarta"
    private val indonesiaLocale = Locale("id", "ID")
    private val wibTimeZone: TimeZone = TimeZone.getTimeZone(WIB_ZONE_ID)

    fun currentDateKeyWib(nowMillis: Long = System.currentTimeMillis()): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = wibTimeZone
        }
        return formatter.format(Date(nowMillis))
    }

    fun formatTimestampWib(nowMillis: Long = System.currentTimeMillis()): String {
        val formatter = SimpleDateFormat("dd MMM yyyy, HH:mm 'WIB'", indonesiaLocale).apply {
            timeZone = wibTimeZone
        }
        return formatter.format(Date(nowMillis))
    }

    fun formatClockOnlyWib(nowMillis: Long = System.currentTimeMillis()): String {
        val formatter = SimpleDateFormat("HH:mm 'WIB'", indonesiaLocale).apply {
            timeZone = wibTimeZone
        }
        return formatter.format(Date(nowMillis))
    }

    fun formatFirestoreTimestampWib(timestamp: Timestamp?, fallbackLabel: String = ""): String {
        if (timestamp == null) {
            return fallbackLabel.ifBlank { formatTimestampWib() }
        }
        return formatTimestampWib(timestamp.toDate().time)
    }

    fun currentDayOfWeekWib(nowMillis: Long = System.currentTimeMillis()): ClinicalDayOfWeek {
        val cal = Calendar.getInstance(wibTimeZone).apply {
            timeInMillis = nowMillis
        }
        return ClinicalDayOfWeek.fromCalendarDay(cal.get(Calendar.DAY_OF_WEEK))
    }

    fun generateIdempotencyKey(prefix: String): String {
        val rawUuid = UUID.randomUUID().toString().replace("-", "").take(16)
        return "${prefix}_${System.currentTimeMillis()}_$rawUuid"
    }
}
