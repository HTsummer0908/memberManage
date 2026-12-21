package com.membermanage.app.util

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

object Formatters {
    private val dateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.CHINA)
    private val shortDateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm", Locale.CHINA)
    private val dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.CHINA)

    fun formatCents(cents: Long, withSymbol: Boolean = true): String {
        val sign = if (cents < 0) "-" else ""
        val absVal = abs(cents)
        val yuan = absVal / 100
        val fen = absVal % 100
        val number = "%d.%02d".format(Locale.US, yuan, fen)
        return if (withSymbol) "${sign}¥$number" else "$sign$number"
    }

    fun formatCentsInput(cents: Long): String {
        val absVal = abs(cents)
        val yuan = absVal / 100
        val fen = absVal % 100
        return if (fen == 0L) yuan.toString() else "%d.%02d".format(Locale.US, yuan, fen)
    }

    fun parseYuanToCents(input: String, allowNegative: Boolean = false): Long? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        val bd = trimmed.toBigDecimalOrNull() ?: return null
        if (!allowNegative && bd < java.math.BigDecimal.ZERO) return null
        if (bd.scale() > 2) return null
        return try {
            bd.movePointRight(2).longValueExact()
        } catch (_: Exception) {
            null
        }
    }

    fun formatDuration(minutes: Int): String {
        if (minutes <= 0) return "0分钟"
        val h = minutes / 60
        val m = minutes % 60
        return when {
            h > 0 && m > 0 -> "${h}小时${m}分钟"
            h > 0 -> "${h}小时"
            else -> "${m}分钟"
        }
    }

    fun formatDateTime(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), zoneId)
            .format(dateTimeFormatter)
    }

    fun formatShortDateTime(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), zoneId)
            .format(shortDateTimeFormatter)
    }

    fun formatDate(date: LocalDate): String = date.format(dateFormatter)

    fun formatBillingUnit(unitMinutes: Int): String {
        return when (unitMinutes) {
            1 -> "按分钟精确计费"
            15 -> "每15分钟向上取整"
            30 -> "每30分钟向上取整"
            60 -> "每60分钟向上取整"
            else -> "每${unitMinutes}分钟向上取整"
        }
    }
}
