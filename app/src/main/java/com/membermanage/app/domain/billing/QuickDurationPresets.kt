package com.membermanage.app.domain.billing

import com.membermanage.app.util.Formatters

object QuickDurationPresets {
    const val DEFAULT_MINUTES_CSV = "30,60,90,120,180"
    val DEFAULT_MINUTES = listOf(30, 60, 90, 120, 180)
    const val MIN_MINUTES = 1
    const val MAX_MINUTES = 24 * 60

    val SUGGESTED_ADDITIONS = listOf(15, 45, 150, 240, 300, 360, 480)

    fun normalize(minutesList: List<Int>): List<Int> {
        return minutesList
            .filter { it in MIN_MINUTES..MAX_MINUTES }
            .distinct()
            .sorted()
    }

    fun parseCsv(csv: String): List<Int> {
        if (csv.isBlank()) return DEFAULT_MINUTES
        val parsed = normalize(
            csv.split(",")
                .mapNotNull { it.trim().toIntOrNull() }
        )
        return parsed.ifEmpty { DEFAULT_MINUTES }
    }

    fun toCsv(minutesList: List<Int>): String {
        val normalized = normalize(minutesList).ifEmpty { DEFAULT_MINUTES }
        return normalized.joinToString(",")
    }

    fun formatLabel(minutes: Int): String {
        if (minutes <= 0) return "0分钟"
        return when {
            minutes < 60 -> "${minutes}分钟"
            minutes % 60 == 0 -> "${minutes / 60}小时"
            minutes % 60 == 30 -> "${minutes / 60}.5小时"
            else -> Formatters.formatDuration(minutes)
        }
    }

    fun formatSummary(minutesList: List<Int>): String {
        val list = normalize(minutesList).ifEmpty { DEFAULT_MINUTES }
        return list.joinToString(" · ") { formatLabel(it) }
    }

    fun addPreset(current: List<Int>, minutes: Int): Result<List<Int>> {
        if (minutes !in MIN_MINUTES..MAX_MINUTES) {
            return Result.failure(IllegalArgumentException("时长需在 1 分钟 ~ 24 小时之间"))
        }
        val normalized = normalize(current)
        if (minutes in normalized) {
            return Result.failure(IllegalArgumentException("已存在「${formatLabel(minutes)}」选项"))
        }
        return Result.success((normalized + minutes).sorted())
    }

    fun removePreset(current: List<Int>, minutes: Int): Result<List<Int>> {
        val normalized = normalize(current)
        if (normalized.size <= 1) {
            return Result.failure(IllegalArgumentException("至少保留一个快捷时长选项"))
        }
        return Result.success(normalized.filterNot { it == minutes })
    }
}
