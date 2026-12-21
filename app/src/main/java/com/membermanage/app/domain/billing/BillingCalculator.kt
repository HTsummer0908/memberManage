package com.membermanage.app.domain.billing

import com.membermanage.app.data.local.entity.BillingConfigEntity
import com.membermanage.app.data.local.entity.PriceRuleEntity
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

@Serializable
data class BillingSegment(
    val label: String,
    val rangeText: String,
    val minutes: Int,
    val hourlyPriceCents: Long,
    val amountCents: Long
)

data class BillingResult(
    val actualMinutes: Int,
    val billedMinutes: Int,
    val totalCents: Long,
    val segments: List<BillingSegment>
)

private data class NormalizedRule(
    val label: String,
    val startMinute: Int,
    val endMinute: Int,
    val hourlyPriceCents: Long
)

object BillingCalculator {

    private val dateFormatter = DateTimeFormatter.ofPattern("MM-dd")

    fun calculate(
        startMillis: Long,
        endMillis: Long,
        config: BillingConfigEntity,
        rules: List<PriceRuleEntity>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): BillingResult {
        val start = LocalDateTime.ofInstant(Instant.ofEpochMilli(startMillis), zoneId)
        val end = LocalDateTime.ofInstant(Instant.ofEpochMilli(endMillis), zoneId)
        return calculate(start, end, config, rules)
    }

    fun calculate(
        rawStart: LocalDateTime,
        rawEnd: LocalDateTime,
        config: BillingConfigEntity,
        rules: List<PriceRuleEntity>
    ): BillingResult {
        val start = rawStart.truncatedTo(ChronoUnit.MINUTES)
        val end = rawEnd.truncatedTo(ChronoUnit.MINUTES)
        val rawMinutes = ChronoUnit.MINUTES.between(start, end)
        if (rawMinutes <= 0L) {
            return BillingResult(0, 0, 0L, emptyList())
        }
        val maxSupportedMinutes = 366L * 24L * 60L
        val actualMinutes = rawMinutes.coerceAtMost(maxSupportedMinutes).toInt()

        val unit = config.billingUnitMinutes.coerceAtLeast(1)
        val billedMinutes = if (unit == 1) {
            actualMinutes
        } else {
            ((actualMinutes + unit - 1) / unit) * unit
        }

        val effectiveEnd = start.plusMinutes(billedMinutes.toLong())
        val isMultiDay = start.toLocalDate() != effectiveEnd.toLocalDate()
        val normalizedRules = normalizeRules(rules)

        val segments = mutableListOf<BillingSegment>()
        var cursor = start

        while (cursor.isBefore(effectiveEnd)) {
            val dayStart = cursor.toLocalDate().atStartOfDay()
            val nextDayStart = dayStart.plusDays(1)
            val dayEndCursor = if (effectiveEnd.isBefore(nextDayStart)) effectiveEnd else nextDayStart

            val startMin = cursor.hour * 60 + cursor.minute
            val endMin = if (dayEndCursor == nextDayStart) {
                1440
            } else {
                dayEndCursor.hour * 60 + dayEndCursor.minute
            }

            val dayPrefix = if (isMultiDay) "${cursor.toLocalDate().format(dateFormatter)} " else ""

            var m = startMin
            while (m < endMin) {
                val matched = normalizedRules.firstOrNull { m >= it.startMinute && m < it.endMinute }
                val segEndMin: Int
                val label: String
                val priceCents: Long

                if (matched != null) {
                    segEndMin = minOf(endMin, matched.endMinute)
                    label = matched.label
                    priceCents = matched.hourlyPriceCents
                } else {
                    val nextRuleStart = normalizedRules
                        .firstOrNull { it.startMinute > m }
                        ?.startMinute ?: endMin
                    segEndMin = minOf(endMin, nextRuleStart)
                    label = "默认时段"
                    priceCents = config.defaultHourlyPriceCents
                }

                val segMinutes = segEndMin - m
                if (segMinutes > 0) {
                    val amountCents = (segMinutes.toLong() * priceCents + 30L) / 60L
                    segments.add(
                        BillingSegment(
                            label = label,
                            rangeText = "$dayPrefix${formatMinute(m)}-${formatMinute(segEndMin)}",
                            minutes = segMinutes,
                            hourlyPriceCents = priceCents,
                            amountCents = amountCents
                        )
                    )
                }
                m = segEndMin
            }
            cursor = dayEndCursor
        }

        val totalCents = segments.sumOf { it.amountCents }
        return BillingResult(
            actualMinutes = actualMinutes,
            billedMinutes = billedMinutes,
            totalCents = totalCents,
            segments = segments
        )
    }

    /**
     * Validates that rules do not overlap within a 24-hour day (supports cross-midnight rules
     * where endMinuteOfDay < startMinuteOfDay). Returns null if valid, or an error message.
     */
    fun validateRules(rules: List<PriceRuleEntity>): String? {
        for (rule in rules) {
            if (rule.hourlyPriceCents < 0L) {
                return "时段「${rule.label}」单价不能为负数"
            }
            if (rule.startMinuteOfDay !in 0..1439 || rule.endMinuteOfDay !in 0..1440) {
                return "时段「${rule.label}」时间范围无效"
            }
            if (rule.startMinuteOfDay == rule.endMinuteOfDay) {
                return "时段「${rule.label}」开始和结束时间不能相同"
            }
            if (rule.startMinuteOfDay == 0 && rule.endMinuteOfDay == 1440) {
                continue
            }
        }

        val normalized = normalizeRules(rules)
        for (i in 0 until normalized.size - 1) {
            val current = normalized[i]
            val next = normalized[i + 1]
            if (current.endMinute > next.startMinute) {
                return "时段「${current.label}」与「${next.label}」存在时间重叠"
            }
        }
        return null
    }

    private fun normalizeRules(rules: List<PriceRuleEntity>): List<NormalizedRule> {
        val list = mutableListOf<NormalizedRule>()
        for (r in rules) {
            if (r.startMinuteOfDay == r.endMinuteOfDay) continue
            if (r.endMinuteOfDay > r.startMinuteOfDay) {
                list.add(
                    NormalizedRule(
                        label = r.label,
                        startMinute = r.startMinuteOfDay,
                        endMinute = r.endMinuteOfDay,
                        hourlyPriceCents = r.hourlyPriceCents
                    )
                )
            } else {
                // Cross-midnight rule, e.g. 22:00 (1320) -> 02:00 (120)
                if (r.startMinuteOfDay < 1440) {
                    list.add(
                        NormalizedRule(
                            label = r.label,
                            startMinute = r.startMinuteOfDay,
                            endMinute = 1440,
                            hourlyPriceCents = r.hourlyPriceCents
                        )
                    )
                }
                if (r.endMinuteOfDay > 0) {
                    list.add(
                        NormalizedRule(
                            label = r.label,
                            startMinute = 0,
                            endMinute = r.endMinuteOfDay,
                            hourlyPriceCents = r.hourlyPriceCents
                        )
                    )
                }
            }
        }
        return list.sortedBy { it.startMinute }
    }

    fun formatMinute(minuteOfDay: Int): String {
        val clamped = minuteOfDay.coerceIn(0, 1440)
        val h = clamped / 60
        val m = clamped % 60
        return "%02d:%02d".format(h, m)
    }
}
