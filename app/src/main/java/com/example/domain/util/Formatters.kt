package com.example.domain.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

object Formatters {
    private val indianLocale = Locale("en", "IN")

    fun formatInr(amount: Double): String {
        val safe = if (amount.isNaN() || amount.isInfinite()) 0.0 else amount
        val isNegative = safe < 0.0
        val absRoundedPaise = (abs(safe) * 100.0).roundToLong()
        val wholePart = absRoundedPaise / 100L
        val paisePart = (absRoundedPaise % 100L).toInt()

        val groupedWhole = formatIndianIntegerGrouping(wholePart)
        val amountBody = if (paisePart > 0) {
            "$groupedWhole.${paisePart.toString().padStart(2, '0')}"
        } else {
            groupedWhole
        }
        return if (isNegative) "-₹$amountBody" else "₹$amountBody"
    }

    private fun formatIndianIntegerGrouping(value: Long): String {
        val digits = value.toString()
        if (digits.length <= 3) return digits
        val lastThree = digits.takeLast(3)
        val remaining = digits.dropLast(3)
        val pairs = StringBuilder()
        var i = remaining.length
        while (i > 0) {
            val start = (i - 2).coerceAtLeast(0)
            if (pairs.isNotEmpty()) pairs.insert(0, ",")
            pairs.insert(0, remaining.substring(start, i))
            i = start
        }
        return "$pairs,$lastThree"
    }

    fun formatDate(epochMillis: Long): String {
        val sdf = SimpleDateFormat("dd MMM yyyy", indianLocale)
        return sdf.format(Date(epochMillis))
    }

    fun formatFullDate(epochMillis: Long): String {
        val sdf = SimpleDateFormat("dd MMMM yyyy", indianLocale)
        return sdf.format(Date(epochMillis))
    }

    fun formatShortDate(epochMillis: Long): String {
        val sdf = SimpleDateFormat("dd MMM", indianLocale)
        return sdf.format(Date(epochMillis))
    }

    fun formatBillingMonth(yearMonth: String): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM", Locale.US)
            val date = parser.parse(yearMonth)
            if (date != null) {
                SimpleDateFormat("MMMM yyyy", indianLocale).format(date)
            } else {
                yearMonth
            }
        } catch (_: Exception) {
            yearMonth
        }
    }

    fun formatShortMonth(yearMonth: String): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM", Locale.US)
            val date = parser.parse(yearMonth)
            if (date != null) {
                SimpleDateFormat("MMM yy", indianLocale).format(date)
            } else {
                yearMonth
            }
        } catch (_: Exception) {
            yearMonth
        }
    }

    fun toYearMonth(epochMillis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM", Locale.US)
        return sdf.format(Date(epochMillis))
    }

    fun startOfDayMillis(epochMillis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = epochMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun endOfDayMillis(epochMillis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = epochMillis
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        return cal.timeInMillis
    }

    fun daysUntilDue(dueDateMillis: Long, nowMillis: Long = System.currentTimeMillis()): Long {
        val dueDay = startOfDayMillis(dueDateMillis)
        val today = startOfDayMillis(nowMillis)
        val millisPerDay = 24L * 60L * 60L * 1000L
        return (dueDay - today) / millisPerDay
    }

    fun dueCountdownLabel(dueDateMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val days = daysUntilDue(dueDateMillis, nowMillis)
        return when {
            days < 0 -> "${abs(days)}d overdue"
            days == 0L -> "Due today"
            days == 1L -> "Due tomorrow"
            else -> "Due in $days days"
        }
    }

    fun ordinalDay(day: Int): String {
        val clamped = day.coerceIn(1, 31)
        val suffix = if (clamped in 11..13) {
            "th"
        } else {
            when (clamped % 10) {
                1 -> "st"
                2 -> "nd"
                3 -> "rd"
                else -> "th"
            }
        }
        return "$clamped$suffix"
    }

    fun formatCardBillGenSchedule(
        billGenDayOfMonth: Int?,
        billGenDayRangeStart: Int?,
        billGenDayRangeEnd: Int?
    ): String {
        return when {
            billGenDayOfMonth != null -> "Bill Gen ${ordinalDay(billGenDayOfMonth)} every month"
            billGenDayRangeStart != null && billGenDayRangeEnd != null ->
                "Bill Gen ${ordinalDay(billGenDayRangeStart)}–${ordinalDay(billGenDayRangeEnd)} every month"
            else -> "Bill generation date not set"
        }
    }

    fun formatCardBillGenScheduleShort(
        billGenDayOfMonth: Int?,
        billGenDayRangeStart: Int?,
        billGenDayRangeEnd: Int?
    ): String? {
        return when {
            billGenDayOfMonth != null -> "${ordinalDay(billGenDayOfMonth)} monthly"
            billGenDayRangeStart != null && billGenDayRangeEnd != null ->
                "${ordinalDay(billGenDayRangeStart)}–${ordinalDay(billGenDayRangeEnd)} monthly"
            else -> null
        }
    }

    fun formatCardDueSchedule(
        dueDayOfMonth: Int?,
        dueDayRangeStart: Int?,
        dueDayRangeEnd: Int?
    ): String {
        return when {
            dueDayOfMonth != null -> "Due ${ordinalDay(dueDayOfMonth)} every month"
            dueDayRangeStart != null && dueDayRangeEnd != null ->
                "Due ${ordinalDay(dueDayRangeStart)}–${ordinalDay(dueDayRangeEnd)} every month"
            else -> "Due date not set"
        }
    }

    fun formatCardDueScheduleShort(
        dueDayOfMonth: Int?,
        dueDayRangeStart: Int?,
        dueDayRangeEnd: Int?
    ): String? {
        return when {
            dueDayOfMonth != null -> "${ordinalDay(dueDayOfMonth)} monthly"
            dueDayRangeStart != null && dueDayRangeEnd != null ->
                "${ordinalDay(dueDayRangeStart)}–${ordinalDay(dueDayRangeEnd)} monthly"
            else -> null
        }
    }
}
