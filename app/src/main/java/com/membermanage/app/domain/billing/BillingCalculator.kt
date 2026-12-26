package com.membermanage.app.domain.billing

import com.membermanage.app.data.local.entity.BillingAddonEntity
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
    val amountCents: Long,
    val isAddon: Boolean = false
)

data class AddonPreview(
    val addonId: Long,
    val name: String,
    val extraHourlyPriceCents: Long,
    val matchedMinutes: Int,
    val amountCents: Long
)

data class BillingResult(
    val actualMinutes: Int,
    val billedMinutes: Int,
    val totalCents: Long,
    val segments: List<BillingSegment>,
    val baseTotalCents: Long = totalCents,
    val addonTotalCents: Long = 0L,
    val addonPreviews: List<AddonPreview> = emptyList()
)

data class PlaySegmentInput(
    val start: LocalDateTime,
    val end: LocalDateTime,
    val config: BillingConfigEntity,
    val rules: List<PriceRuleEntity>
)

@Serializable
data class PlaySegmentRecord(
    val configId: Long,
    val configName: String,
    val startMillis: Long,
    val endMillis: Long,
    val actualMinutes: Int,
    val billedMinutes: Int,
    val baseAmountCents: Long
)

private data class NormalizedInterval(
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
        selectedAddons: List<BillingAddonEntity> = emptyList(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): BillingResult {
        val start = LocalDateTime.ofInstant(Instant.ofEpochMilli(startMillis), zoneId)
        val end = LocalDateTime.ofInstant(Instant.ofEpochMilli(endMillis), zoneId)
        return calculate(start, end, config, rules, selectedAddons)
    }

    fun calculate(
        rawStart: LocalDateTime,
        rawEnd: LocalDateTime,
        config: BillingConfigEntity,
        rules: List<PriceRuleEntity>
    ): BillingResult {
        return calculate(rawStart, rawEnd, config, rules, emptyList())
    }

    fun calculate(
        rawStart: LocalDateTime,
        rawEnd: LocalDateTime,
        config: BillingConfigEntity,
        rules: List<PriceRuleEntity>,
        selectedAddons: List<BillingAddonEntity>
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

        val baseSegments = mutableListOf<BillingSegment>()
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
                    baseSegments.add(
                        BillingSegment(
                            label = label,
                            rangeText = "$dayPrefix${formatMinute(m)}-${formatMinute(segEndMin)}",
                            minutes = segMinutes,
                            hourlyPriceCents = priceCents,
                            amountCents = amountCents,
                            isAddon = false
                        )
                    )
                }
                m = segEndMin
            }
            cursor = dayEndCursor
        }

        val baseTotalCents = baseSegments.sumOf { it.amountCents }

        // Calculate add-ons (can overlap each other and base rules)
        val (addonPreviews, addonSegments) = calculateAddonList(
            start = start,
            effectiveEnd = effectiveEnd,
            billedMinutes = billedMinutes,
            isMultiDay = isMultiDay,
            selectedAddons = selectedAddons
        )

        val addonTotalCents = addonPreviews.sumOf { it.amountCents }
        val allSegments = baseSegments + addonSegments
        val totalCents = baseTotalCents + addonTotalCents

        return BillingResult(
            actualMinutes = actualMinutes,
            billedMinutes = billedMinutes,
            totalCents = totalCents,
            segments = allSegments,
            baseTotalCents = baseTotalCents,
            addonTotalCents = addonTotalCents,
            addonPreviews = addonPreviews
        )
    }

    /**
     * Calculates a multi-segment cross-mode play session (e.g., casual -> competitive -> casual)
     * with order-level add-ons computed over the overall play window.
     */
    fun calculateMultiSegment(
        segments: List<PlaySegmentInput>,
        selectedAddons: List<BillingAddonEntity> = emptyList()
    ): BillingResult {
        val validInputs = segments.filter { it.end.isAfter(it.start) }
        if (validInputs.isEmpty()) {
            return BillingResult(0, 0, 0L, emptyList())
        }
        if (validInputs.size == 1) {
            val single = validInputs.first()
            return calculate(single.start, single.end, single.config, single.rules, selectedAddons)
        }

        val hasMultipleConfigs = validInputs.map { it.config.id to it.config.name }.distinct().size > 1
        val baseSegments = mutableListOf<BillingSegment>()
        val effectiveWindows = mutableListOf<Triple<LocalDateTime, LocalDateTime, Int>>()
        var totalActualMinutes = 0
        var totalBilledMinutes = 0
        var baseTotalCents = 0L

        for (input in validInputs) {
            val res = calculate(input.start, input.end, input.config, input.rules, emptyList())
            val segStart = input.start.truncatedTo(ChronoUnit.MINUTES)
            val segEffectiveEnd = segStart.plusMinutes(res.billedMinutes.toLong())
            effectiveWindows.add(Triple(segStart, segEffectiveEnd, res.billedMinutes))
            totalActualMinutes += res.actualMinutes
            totalBilledMinutes += res.billedMinutes
            baseTotalCents += res.baseTotalCents
            res.segments.forEach { seg ->
                val prefixedLabel = if (hasMultipleConfigs) "[${input.config.name}] ${seg.label}" else seg.label
                baseSegments.add(seg.copy(label = prefixedLabel))
            }
        }

        val overallStart = effectiveWindows.first().first
        val overallEffectiveEnd = effectiveWindows.last().second
        val isMultiDay = overallStart.toLocalDate() != overallEffectiveEnd.toLocalDate()

        val (addonPreviews, addonSegments) = calculateAddonListForWindows(
            windows = effectiveWindows,
            totalBilledMinutes = totalBilledMinutes,
            isMultiDay = isMultiDay,
            selectedAddons = selectedAddons
        )
        val addonTotalCents = addonPreviews.sumOf { it.amountCents }

        return BillingResult(
            actualMinutes = totalActualMinutes,
            billedMinutes = totalBilledMinutes,
            totalCents = baseTotalCents + addonTotalCents,
            segments = baseSegments + addonSegments,
            baseTotalCents = baseTotalCents,
            addonTotalCents = addonTotalCents,
            addonPreviews = addonPreviews
        )
    }

    private fun calculateAddonListForWindows(
        windows: List<Triple<LocalDateTime, LocalDateTime, Int>>,
        totalBilledMinutes: Int,
        isMultiDay: Boolean,
        selectedAddons: List<BillingAddonEntity>
    ): Pair<List<AddonPreview>, List<BillingSegment>> {
        if (windows.size <= 1) {
            val (start, effectiveEnd, billed) = windows.first()
            return calculateAddonList(start, effectiveEnd, billed, isMultiDay, selectedAddons)
        }
        val addonPreviews = mutableListOf<AddonPreview>()
        val addonSegments = mutableListOf<BillingSegment>()

        for (addon in selectedAddons) {
            if (!addon.hasTimeRange) {
                val amountCents = (totalBilledMinutes.toLong() * addon.extraHourlyPriceCents + 30L) / 60L
                addonPreviews.add(
                    AddonPreview(
                        addonId = addon.id,
                        name = addon.name,
                        extraHourlyPriceCents = addon.extraHourlyPriceCents,
                        matchedMinutes = totalBilledMinutes,
                        amountCents = amountCents
                    )
                )
                if (totalBilledMinutes > 0) {
                    addonSegments.add(
                        BillingSegment(
                            label = "[附加] ${addon.name}",
                            rangeText = "全程",
                            minutes = totalBilledMinutes,
                            hourlyPriceCents = addon.extraHourlyPriceCents,
                            amountCents = amountCents,
                            isAddon = true
                        )
                    )
                }
            } else {
                var matchedMinutes = 0
                val rangeParts = mutableListOf<String>()
                for ((wStart, wEnd, wBilled) in windows) {
                    val (winPreview, winSeg) = calculateAddonMatch(wStart, wEnd, wBilled, isMultiDay, addon)
                    matchedMinutes += winPreview.matchedMinutes
                    winSeg?.rangeText?.takeIf { it.isNotBlank() }?.let { rangeParts.add(it) }
                }
                val amountCents = (matchedMinutes.toLong() * addon.extraHourlyPriceCents + 30L) / 60L
                addonPreviews.add(
                    AddonPreview(
                        addonId = addon.id,
                        name = addon.name,
                        extraHourlyPriceCents = addon.extraHourlyPriceCents,
                        matchedMinutes = matchedMinutes,
                        amountCents = amountCents
                    )
                )
                if (matchedMinutes > 0) {
                    addonSegments.add(
                        BillingSegment(
                            label = "[附加] ${addon.name}",
                            rangeText = rangeParts.joinToString(", "),
                            minutes = matchedMinutes,
                            hourlyPriceCents = addon.extraHourlyPriceCents,
                            amountCents = amountCents,
                            isAddon = true
                        )
                    )
                }
            }
        }
        return addonPreviews to addonSegments
    }

    private fun calculateAddonList(
        start: LocalDateTime,
        effectiveEnd: LocalDateTime,
        billedMinutes: Int,
        isMultiDay: Boolean,
        selectedAddons: List<BillingAddonEntity>
    ): Pair<List<AddonPreview>, List<BillingSegment>> {
        val addonPreviews = mutableListOf<AddonPreview>()
        val addonSegments = mutableListOf<BillingSegment>()

        for (addon in selectedAddons) {
            val preview = calculateAddonMatch(start, effectiveEnd, billedMinutes, isMultiDay, addon)
            addonPreviews.add(preview.first)
            preview.second?.let { addonSegments.add(it) }
        }
        return addonPreviews to addonSegments
    }

    fun previewAddonForRange(
        rawStart: LocalDateTime,
        rawEnd: LocalDateTime,
        config: BillingConfigEntity,
        addon: BillingAddonEntity
    ): AddonPreview {
        val start = rawStart.truncatedTo(ChronoUnit.MINUTES)
        val end = rawEnd.truncatedTo(ChronoUnit.MINUTES)
        val rawMinutes = ChronoUnit.MINUTES.between(start, end)
        if (rawMinutes <= 0L) {
            return AddonPreview(addon.id, addon.name, addon.extraHourlyPriceCents, 0, 0L)
        }
        val actualMinutes = rawMinutes.coerceAtMost(366L * 24L * 60L).toInt()
        val unit = config.billingUnitMinutes.coerceAtLeast(1)
        val billedMinutes = if (unit == 1) {
            actualMinutes
        } else {
            ((actualMinutes + unit - 1) / unit) * unit
        }
        val effectiveEnd = start.plusMinutes(billedMinutes.toLong())
        val isMultiDay = start.toLocalDate() != effectiveEnd.toLocalDate()
        return calculateAddonMatch(start, effectiveEnd, billedMinutes, isMultiDay, addon).first
    }

    private fun calculateAddonMatch(
        start: LocalDateTime,
        effectiveEnd: LocalDateTime,
        billedMinutes: Int,
        isMultiDay: Boolean,
        addon: BillingAddonEntity
    ): Pair<AddonPreview, BillingSegment?> {
        if (!addon.hasTimeRange) {
            val amountCents = (billedMinutes.toLong() * addon.extraHourlyPriceCents + 30L) / 60L
            val preview = AddonPreview(
                addonId = addon.id,
                name = addon.name,
                extraHourlyPriceCents = addon.extraHourlyPriceCents,
                matchedMinutes = billedMinutes,
                amountCents = amountCents
            )
            val seg = if (billedMinutes > 0) {
                BillingSegment(
                    label = "[附加] ${addon.name}",
                    rangeText = "全程",
                    minutes = billedMinutes,
                    hourlyPriceCents = addon.extraHourlyPriceCents,
                    amountCents = amountCents,
                    isAddon = true
                )
            } else null
            return preview to seg
        }

        val intervals = normalizeMinuteInterval(addon.name, addon.startMinuteOfDay, addon.endMinuteOfDay, addon.extraHourlyPriceCents)
        var matchedMinutes = 0
        val matchedRanges = mutableListOf<String>()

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

            for (iv in intervals) {
                val overlapStart = maxOf(startMin, iv.startMinute)
                val overlapEnd = minOf(endMin, iv.endMinute)
                if (overlapEnd > overlapStart) {
                    matchedMinutes += (overlapEnd - overlapStart)
                    matchedRanges.add("$dayPrefix${formatMinute(overlapStart)}-${formatMinute(overlapEnd)}")
                }
            }
            cursor = dayEndCursor
        }

        val amountCents = (matchedMinutes.toLong() * addon.extraHourlyPriceCents + 30L) / 60L
        val preview = AddonPreview(
            addonId = addon.id,
            name = addon.name,
            extraHourlyPriceCents = addon.extraHourlyPriceCents,
            matchedMinutes = matchedMinutes,
            amountCents = amountCents
        )
        val seg = if (matchedMinutes > 0) {
            BillingSegment(
                label = "[附加] ${addon.name}",
                rangeText = matchedRanges.joinToString(", "),
                minutes = matchedMinutes,
                hourlyPriceCents = addon.extraHourlyPriceCents,
                amountCents = amountCents,
                isAddon = true
            )
        } else null
        return preview to seg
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

    fun validateAddons(addons: List<BillingAddonEntity>): String? {
        for (addon in addons) {
            if (addon.name.isBlank()) {
                return "附加项名称不能为空"
            }
            if (addon.extraHourlyPriceCents < 0L) {
                return "附加项「${addon.name}」加收单价不能为负数"
            }
            if (addon.hasTimeRange) {
                if (addon.startMinuteOfDay !in 0..1439 || addon.endMinuteOfDay !in 0..1440) {
                    return "附加项「${addon.name}」触发时间范围无效"
                }
                if (addon.startMinuteOfDay == addon.endMinuteOfDay) {
                    return "附加项「${addon.name}」触发开始和结束时间不能相同"
                }
            }
        }
        return null
    }

    private fun normalizeRules(rules: List<PriceRuleEntity>): List<NormalizedInterval> {
        val list = mutableListOf<NormalizedInterval>()
        for (r in rules) {
            list.addAll(normalizeMinuteInterval(r.label, r.startMinuteOfDay, r.endMinuteOfDay, r.hourlyPriceCents))
        }
        return list.sortedBy { it.startMinute }
    }

    private fun normalizeMinuteInterval(
        label: String,
        startMinuteOfDay: Int,
        endMinuteOfDay: Int,
        priceCents: Long
    ): List<NormalizedInterval> {
        if (startMinuteOfDay == endMinuteOfDay) return emptyList()
        return if (endMinuteOfDay > startMinuteOfDay) {
            listOf(NormalizedInterval(label, startMinuteOfDay, endMinuteOfDay, priceCents))
        } else {
            buildList {
                if (startMinuteOfDay < 1440) {
                    add(NormalizedInterval(label, startMinuteOfDay, 1440, priceCents))
                }
                if (endMinuteOfDay > 0) {
                    add(NormalizedInterval(label, 0, endMinuteOfDay, priceCents))
                }
            }
        }
    }

    fun formatMinute(minuteOfDay: Int): String {
        val clamped = minuteOfDay.coerceIn(0, 1440)
        val h = clamped / 60
        val m = clamped % 60
        return "%02d:%02d".format(h, m)
    }
}
