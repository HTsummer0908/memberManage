package com.membermanage.app.ui.ai

import com.membermanage.app.data.local.entity.BillingAddonEntity
import com.membermanage.app.data.local.entity.BillingConfigWithRules
import com.membermanage.app.data.local.entity.MemberEntity
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

data class ExtractedTimeSpan(
    val startTime: LocalDateTime,
    val endTime: LocalDateTime,
    val rawSlice: String,
    val rangeStart: Int,
    val rangeEnd: Int,
    val durationMinutesOnly: Int? = null,
    val hasExplicitStartClock: Boolean = true
)

data class AiNormalizedAnalysis(
    val normalizedText: String,
    val detectedDate: LocalDate,
    val hasExplicitDate: Boolean,
    val timeSpans: List<ExtractedTimeSpan>,
    val standaloneDurationsMinutes: List<Int>,
    val amountValuesYuan: List<Double>,
    val hasExplicitPaymentMode: Boolean,
    val hasExplicitWalkInHint: Boolean,
    val matchedMembers: List<MemberEntity>,
    val matchedConfigs: List<BillingConfigWithRules>,
    val matchedAddons: List<BillingAddonEntity>,
    val negatedAddonNames: Set<String>
)

/**
 * Deterministic Chinese spoken-language normalizer & regex analyzer for natural-language bookkeeping.
 * Handles Chinese numerals ("两点十分", "两百"), colloquial time modifiers ("半", "一刻", "凌晨"),
 * split start/end intervals ("2点11分开竞技，到3点04"), and fuzzy store config/add-on matching.
 */
object AiTextNormalizer {

    private val clockTokenRegex = Regex(
        """(?:(凌晨|半夜|夜间|夜里|早上|早晨|上午|中午|下午|傍晚|晚上|今晚|昨晚|昨夜|今早|昨早)\s*)?(\d{1,2})\s*[:：点时]\s*(?:(\d{1,2})\s*分?)?(?!\d)(?![元块])"""
    )
    private val durationHoursRegex = Regex("""(\d+(?:\.\d+)?)\s*(?:个?小时|小时|h|H)""")
    private val durationMinutesRegex = Regex("""(\d+)\s*分钟""")
    private val explicitAmountRegex = Regex(
        """(?:(\d+(?:\.\d{1,2})?)\s*(?:元|块钱|块|rmb|RMB)|(?:充|充值|花|花了|消费|付|付了|收|收了|买[^，。；\d]{0,6}?花?)\s*(\d+(?:\.\d{1,2})?)(?![\d年月日号天点时分:]))"""
    )
    private val paymentKeywordRegex = Regex(
        """(现结|微信|支付宝|现金|转账|扫码|二维码|付现|实付|直付|免密|直接付|扣余额|余额扣|余额|刷卡|扣卡|会员卡|卡内|挂账|记账)"""
    )
    private val walkInHintRegex = Regex("""(散客|新客|临时客|临时|新来的)""")

    private val configKeywordPool = listOf("竞技", "休闲", "包场", "畅玩", "普通", "VIP", "vip", "包厢", "通宵", "包夜", "日场", "晚场", "凌晨")
    private val stopSuffixes = listOf("模式", "方案", "计费", "套餐", "收费", "场")

    private data class ClockToken(
        val startIdx: Int,
        val endIdxExclusive: Int,
        val periodHint: String,
        val rawHour: Int,
        val minute: Int
    )

    fun analyze(
        rawText: String,
        members: List<MemberEntity>,
        billingConfigs: List<BillingConfigWithRules>,
        now: LocalDateTime = LocalDateTime.now()
    ): AiNormalizedAnalysis {
        val normalized = normalizeText(rawText)
        val (detectedDate, hasExplicitDate) = extractExplicitDate(normalized, now)
        val matchedMembers = members.filter { m ->
            m.name.isNotBlank() && rawText.contains(m.name, ignoreCase = true)
        }
        val matchedConfigs = billingConfigs.filter { cwr ->
            matchesConfigName(normalized, cwr.config.name) || matchesConfigName(rawText, cwr.config.name)
        }
        val allAddons = billingConfigs.flatMap { it.addons }.distinctBy { it.name }
        val matchedAddons = allAddons.filter { addon ->
            matchesAddonName(rawText, addon.name) || matchesAddonName(normalized, addon.name)
        }
        val negatedAddons = allAddons.filter { addon ->
            isAddonNegated(rawText, addon.name)
        }.map { it.name }.toSet()

        val timeSpans = extractTimeSpans(normalized, now, baseDateOverride = detectedDate)
        val standaloneDurations = extractAllDurations(normalized)
        val amounts = extractAmounts(normalized)

        return AiNormalizedAnalysis(
            normalizedText = normalized,
            detectedDate = detectedDate,
            hasExplicitDate = hasExplicitDate,
            timeSpans = timeSpans,
            standaloneDurationsMinutes = standaloneDurations,
            amountValuesYuan = amounts,
            hasExplicitPaymentMode = paymentKeywordRegex.containsMatchIn(normalized),
            hasExplicitWalkInHint = walkInHintRegex.containsMatchIn(normalized),
            matchedMembers = matchedMembers,
            matchedConfigs = matchedConfigs,
            matchedAddons = matchedAddons,
            negatedAddonNames = negatedAddons
        )
    }

    /**
     * Converts Chinese numerals in explicit time/duration/money contexts into Arabic digits
     * without corrupting customer names like "张三", "李四", "小七".
     */
    fun normalizeText(raw: String): String {
        var text = raw.trim()

        // 1. Compound Chinese half-hours / fractional hours BEFORE generic duration rules
        text = text.replace(Regex("""一个半小时"""), "1.5小时")
        text = text.replace(Regex("""两个半小时"""), "2.5小时")
        text = text.replace(Regex("""([一二两三四五六七八九])\s*个半小时""")) { m ->
            val v = chineseSimpleDigit(m.groupValues[1]) ?: 1
            "${v}.5小时"
        }
        text = text.replace(Regex("""半个?小时"""), "30分钟")

        // 2. Half / quarter suffixes on numeric clocks (e.g. "2点半", "7点一刻", "9点三刻")
        text = text.replace(Regex("""(\d{1,2})\s*[:：点时]\s*半""")) { m -> "${m.groupValues[1]}点30分" }
        text = text.replace(Regex("""(\d{1,2})\s*[:：点时]\s*一刻""")) { m -> "${m.groupValues[1]}点15分" }
        text = text.replace(Regex("""(\d{1,2})\s*[:：点时]\s*三刻""")) { m -> "${m.groupValues[1]}点45分" }

        // 3. Spoken Chinese numeral clock times (only when anchored by 点/时)
        val cnClockRegex = Regex(
            """([零〇一二两三四五六七八九十]{1,3})\s*([点时])(\s*(?:半|一刻|三刻|[零〇一二三四五六七八九十]{1,3})\s*分?)?"""
        )
        text = cnClockRegex.replace(text) { m ->
            val hourVal = parseChineseInt(m.groupValues[1])
            if (hourVal == null || hourVal !in 0..24) return@replace m.value
            val minRaw = m.groupValues[3].trim().removeSuffix("分").trim()
            val minVal = when {
                minRaw.isEmpty() -> null
                minRaw == "半" -> 30
                minRaw == "一刻" -> 15
                minRaw == "三刻" -> 45
                else -> parseChineseMinute(minRaw)
            }
            if (minVal != null && minVal in 0..59) {
                "%d点%02d分".format(hourVal, minVal)
            } else if (minRaw.isEmpty()) {
                "${hourVal}点"
            } else {
                m.value
            }
        }

        // 4. Spoken Chinese numeral durations
        text = text.replace(Regex("""([一二两三四五六七八九十]{1,3})\s*(?:个?小时)""")) { m ->
            val h = parseChineseInt(m.groupValues[1])
            if (h != null && h in 1..48) "${h}小时" else m.value
        }
        text = text.replace(Regex("""([一二三四五六七八九十百]{1,4})\s*分钟""")) { m ->
            val mins = parseChineseInt(m.groupValues[1])
            if (mins != null && mins in 1..1440) "${mins}分钟" else m.value
        }

        // 5. Spoken Chinese money expressions before 元/块/块钱 (plus optional 角/毛 or 块五)
        val cnYuanSuffixRegex = Regex("""([零一二两三四五六七八九十百千万]{1,7})\s*(?:元|块钱|块)(?:\s*([零一二两三四五六七八九])\s*[角毛]?)?""")
        text = cnYuanSuffixRegex.replace(text) { m ->
            val main = parseChineseInt(m.groupValues[1]) ?: return@replace m.value
            val decRaw = m.groupValues[2]
            val dec = if (decRaw.isNotBlank()) chineseSimpleDigit(decRaw) else null
            if (dec != null) "$main.${dec}元" else "${main}元"
        }

        val cnMoneyVerbRegex = Regex("""(充|充值|花|花了|消费|付|付了|收|收了|送)\s*([一二两三四五六七八九十百千万]{1,6})(?!个|[一二两三四五六七八九十百千万点时分小时人名次局场把位条])""")
        text = cnMoneyVerbRegex.replace(text) { m ->
            val v = parseChineseInt(m.groupValues[2]) ?: return@replace m.value
            "${m.groupValues[1]}${v}元"
        }

        // 6. Arabic "35块5" -> "35.5元"
        text = text.replace(Regex("""(\d+)\s*块\s*(\d)(?!\d)""")) { m ->
            "${m.groupValues[1]}.${m.groupValues[2]}元"
        }

        return text
    }

    /**
     * Finds every structured time span (start..end) in chronological appearance order.
     * Preserves explicit start & end timestamps without merging away break gaps or clamping short segments!
     */
    fun extractTimeSpans(
        normalizedText: String,
        now: LocalDateTime = LocalDateTime.now(),
        baseDateOverride: LocalDate? = null
    ): List<ExtractedTimeSpan> {
        val baseDate = baseDateOverride ?: extractExplicitDate(normalizedText, now).first
        val globalPeriodHint = detectGlobalPeriodHint(normalizedText)

        val tokens = clockTokenRegex.findAll(normalizedText).mapNotNull { m ->
            val period = m.groupValues[1]
            val h = m.groupValues[2].toIntOrNull() ?: return@mapNotNull null
            val min = if (m.groupValues[3].isBlank()) 0 else (m.groupValues[3].toIntOrNull() ?: return@mapNotNull null)
            if (h !in 0..24 || min !in 0..59) return@mapNotNull null
            ClockToken(
                startIdx = m.range.first,
                endIdxExclusive = m.range.last + 1,
                periodHint = period,
                rawHour = h,
                minute = min
            )
        }.toList()

        if (tokens.isEmpty()) {
            // Check pure duration clauses (e.g. "先玩1小时休闲，再玩1小时竞技")
            return extractDurationOnlySpans(normalizedText, baseDate, now)
        }

        val results = mutableListOf<ExtractedTimeSpan>()
        var sessionCursor: LocalDateTime? = null
        var i = 0

        while (i < tokens.size) {
            val t1 = tokens[i]
            val t2 = tokens.getOrNull(i + 1)

            if (t2 != null && shouldPairTokens(normalizedText, t1, t2, tokens.getOrNull(i + 2))) {
                val period1 = t1.periodHint.ifBlank {
                    findNearbyPeriodHint(normalizedText, t1.startIdx)
                }.ifBlank {
                    inheritPeriodHintFromPrior(results.lastOrNull(), globalPeriodHint)
                }

                val startDate = if (sessionCursor != null && t1.periodHint.isBlank() && !normalizedText.contains("昨")) {
                    sessionCursor.toLocalDate()
                } else {
                    baseDate
                }

                val startTime = resolveDateTime(startDate, t1.rawHour, t1.minute, period1, afterRef = null)

                val period2 = t2.periodHint.ifBlank {
                    findNearbyPeriodHint(normalizedText, t2.startIdx, stopAt = t1.endIdxExclusive)
                }.ifBlank { period1 }

                var endTime = resolveDateTime(startTime.toLocalDate(), t2.rawHour, t2.minute, period2, afterRef = startTime)
                // Also handle subtle PM ambiguity like "7点到9点" when period wasn't repeated on t2
                if (!endTime.isAfter(startTime)) {
                    endTime = endTime.plusDays(1)
                }

                // Advance by 1 ONLY if t2 is explicitly reused as a transition pivot to t3
                // (e.g., "7点玩休闲，8点半转竞技到10点半结束"), NOT when t3 has its own start/end!
                val t3 = tokens.getOrNull(i + 2)
                val advanceOne = t3 != null && isSharedPivotToken(normalizedText, t2, t3, tokens.getOrNull(i + 3))
                val sliceStart = if (results.isEmpty()) 0 else tokens[i - 1].endIdxExclusive
                val sliceEnd = if (advanceOne) t2.endIdxExclusive else (t3?.startIdx ?: normalizedText.length)
                val contextSlice = computeSegmentSlice(
                    text = normalizedText,
                    tokenStart = t1.startIdx,
                    tokenEnd = t2.endIdxExclusive,
                    prevLimit = sliceStart,
                    nextLimit = sliceEnd,
                    stopAtTokenEnd = advanceOne
                )

                results.add(
                    ExtractedTimeSpan(
                        startTime = startTime,
                        endTime = endTime,
                        rawSlice = contextSlice,
                        rangeStart = t1.startIdx,
                        rangeEnd = t2.endIdxExclusive,
                        hasExplicitStartClock = true
                    )
                )
                sessionCursor = endTime
                i += if (advanceOne) 1 else 2
            } else {
                // Single clock token: check if followed by duration ("8点玩了2小时")
                val searchEnd = t2?.startIdx ?: normalizedText.length
                val afterText = normalizedText.substring(t1.endIdxExclusive, searchEnd)
                val durMins = parseFirstDurationMinutes(afterText)
                if (durMins != null) {
                    val period1 = t1.periodHint.ifBlank { findNearbyPeriodHint(normalizedText, t1.startIdx) }
                        .ifBlank { inheritPeriodHintFromPrior(results.lastOrNull(), globalPeriodHint) }
                    val startDate = if (sessionCursor != null && t1.periodHint.isBlank()) sessionCursor.toLocalDate() else baseDate
                    val startTime = resolveDateTime(startDate, t1.rawHour, t1.minute, period1, afterRef = null)
                    val endTime = startTime.plusMinutes(durMins.toLong())
                    val sliceStart = if (results.isEmpty()) 0 else tokens[i - 1].endIdxExclusive
                    val contextSlice = computeSegmentSlice(normalizedText, t1.startIdx, searchEnd, sliceStart, searchEnd)
                    results.add(
                        ExtractedTimeSpan(
                            startTime = startTime,
                            endTime = endTime,
                            rawSlice = contextSlice,
                            rangeStart = t1.startIdx,
                            rangeEnd = searchEnd,
                            hasExplicitStartClock = true
                        )
                    )
                    sessionCursor = endTime
                }
                i += 1
            }
        }

        return results
    }

    private fun shouldPairTokens(
        text: String,
        t1: ClockToken,
        t2: ClockToken,
        t3: ClockToken?
    ): Boolean {
        val between = text.substring(t1.endIdxExclusive, t2.startIdx)
        if (between.contains(';') || between.contains('；') || between.contains('。') || between.contains('\n')) {
            return false
        }
        // Standard connectors (including words before 到/至, e.g., "2点11分开竞技，到3点04")
        if (between.contains("到") || between.contains("至") || between.contains("-") ||
            between.contains("~") || between.contains("—") || between.contains("～")
        ) {
            return true
        }
        // No "到" only valid when t2 ends the clause cleanly ("7点开，9点结束") OR switches mode ("7点休闲，8点半转竞技...")
        val afterT2Limit = t3?.startIdx ?: text.length
        val afterT2 = text.substring(t2.endIdxExclusive, afterT2Limit).trim()
        if (Regex("""^(?:结束|下机|结账|走|离店|停止|完)""").containsMatchIn(afterT2)) {
            return true
        }
        if (t3 != null && isSharedPivotToken(text, t2, t3, null)) {
            return true
        }
        return false
    }

    private fun isSharedPivotToken(
        text: String,
        t2: ClockToken,
        t3: ClockToken,
        t4: ClockToken?
    ): Boolean {
        // If t3 -> t4 is itself a range ("3点04，3点17分到3点24"), t2 is NOT a pivot!
        if (t4 != null) {
            val between34 = text.substring(t3.endIdxExclusive, t4.startIdx)
            if (between34.contains("到") || between34.contains("至") || between34.contains("-") || between34.contains("~")) {
                return false
            }
        }
        val between23 = text.substring(t2.endIdxExclusive, t3.startIdx)
        if (between23.contains(';') || between23.contains('；') || between23.contains('。')) {
            return false
        }
        return between23.contains("转") || between23.contains("换") || between23.contains("改") || between23.contains("接着")
    }

    private fun computeSegmentSlice(
        text: String,
        tokenStart: Int,
        tokenEnd: Int,
        prevLimit: Int,
        nextLimit: Int,
        stopAtTokenEnd: Boolean = false
    ): String {
        val leftComma = text.lastIndexOf('，', (tokenStart - 1).coerceAtLeast(0))
            .coerceAtLeast(text.lastIndexOf(',', (tokenStart - 1).coerceAtLeast(0)))
        val safeLeft = maxOf(prevLimit, if (leftComma >= 0) leftComma + 1 else prevLimit)

        val safeRight = if (stopAtTokenEnd) {
            tokenEnd
        } else {
            val rightComma = listOf(
                text.indexOf('，', tokenEnd),
                text.indexOf(',', tokenEnd),
                text.indexOf('；', tokenEnd),
                text.indexOf(';', tokenEnd),
                text.indexOf('。', tokenEnd)
            ).filter { it >= 0 }.minOrNull() ?: nextLimit
            minOf(nextLimit, rightComma)
        }

        val base = text.substring(tokenStart, safeRight.coerceAtLeast(tokenEnd))
        val prefix = if (safeLeft < tokenStart) text.substring(safeLeft, tokenStart) else ""
        return (prefix + base).trim()
    }

    private fun extractDurationOnlySpans(
        normalizedText: String,
        baseDate: LocalDate,
        now: LocalDateTime
    ): List<ExtractedTimeSpan> {
        val subParts = normalizedText.split(Regex("""[,，]+|\s*(?:然后|接着|之后|再|转)\s*"""))
            .map { it.trim() }
            .filter { it.isNotBlank() }
        val partsWithDur = subParts.filter { parseFirstDurationMinutes(it) != null }
        if (partsWithDur.size < 2) return emptyList()

        val spans = mutableListOf<ExtractedTimeSpan>()
        var cursor = LocalDateTime.of(baseDate, LocalTime.of(now.hour, now.minute))
        for (part in partsWithDur) {
            val mins = parseFirstDurationMinutes(part) ?: continue
            val end = cursor.plusMinutes(mins.toLong())
            spans.add(
                ExtractedTimeSpan(
                    startTime = cursor,
                    endTime = end,
                    rawSlice = part,
                    rangeStart = 0,
                    rangeEnd = 0,
                    durationMinutesOnly = mins,
                    hasExplicitStartClock = false
                )
            )
            cursor = end
        }
        return spans
    }

    fun matchesConfigName(text: String, configName: String): Boolean {
        val cleanName = configName.trim()
        if (cleanName.isEmpty()) return false
        if (text.contains(cleanName, ignoreCase = true)) return true

        var stripped = cleanName
        stopSuffixes.forEach { suffix ->
            if (stripped.endsWith(suffix) && stripped.length > suffix.length + 1) {
                stripped = stripped.removeSuffix(suffix)
            }
        }
        if (stripped.length >= 2 && text.contains(stripped, ignoreCase = true)) return true

        return configKeywordPool.any { kw ->
            cleanName.contains(kw, ignoreCase = true) && text.contains(kw, ignoreCase = true)
        }
    }

    fun findBestMatchingConfig(
        slice: String,
        configs: List<BillingConfigWithRules>
    ): BillingConfigWithRules? {
        if (configs.isEmpty()) return null
        // 1. Exact name match (longest wins)
        configs.filter { slice.contains(it.config.name, ignoreCase = true) }
            .maxByOrNull { it.config.name.length }
            ?.let { return it }

        // 2. Stripped-suffix stem match ("竞技" -> "竞技模式")
        val stemMatches = configs.mapNotNull { cwr ->
            var stem = cwr.config.name.trim()
            stopSuffixes.forEach { s -> if (stem.endsWith(s) && stem.length > s.length + 1) stem = stem.removeSuffix(s) }
            if (stem.length >= 2 && slice.contains(stem, ignoreCase = true)) {
                cwr to stem.length
            } else null
        }.maxByOrNull { it.second }?.first
        if (stemMatches != null) return stemMatches

        // 3. Keyword overlap
        for (kw in configKeywordPool) {
            if (slice.contains(kw, ignoreCase = true)) {
                configs.firstOrNull { it.config.name.contains(kw, ignoreCase = true) }?.let { return it }
            }
        }
        return null
    }

    fun matchesAddonName(text: String, addonName: String): Boolean {
        val clean = addonName.trim()
        if (clean.isEmpty()) return false
        if (text.contains(clean, ignoreCase = true)) return true
        // Strip common trailing nouns ("费", "房", "畅饮") if >= 2 chars left
        for (suffix in listOf("费", "房", "畅饮", "加收", "服务")) {
            if (clean.endsWith(suffix) && clean.length - suffix.length >= 2) {
                if (text.contains(clean.removeSuffix(suffix), ignoreCase = true)) return true
            }
        }
        return false
    }

    fun isAddonNegated(text: String, addonName: String): Boolean {
        val clean = addonName.trim()
        if (clean.isEmpty()) return false
        val stems = buildList {
            add(clean)
            for (suffix in listOf("费", "房", "畅饮", "加收", "服务")) {
                if (clean.endsWith(suffix) && clean.length - suffix.length >= 2) {
                    add(clean.removeSuffix(suffix))
                }
            }
        }
        return stems.any { stem ->
            Regex("""(?:不加|不要|不用|去掉|取消|免)\s*${Regex.escape(stem)}""").containsMatchIn(text)
        }
    }

    fun extractAllDurations(normalizedText: String): List<Int> {
        val out = mutableListOf<Int>()
        durationHoursRegex.findAll(normalizedText).forEach { m ->
            m.groupValues[1].toDoubleOrNull()?.let { out.add((it * 60).toInt().coerceAtLeast(1)) }
        }
        durationMinutesRegex.findAll(normalizedText).forEach { m ->
            m.groupValues[1].toIntOrNull()?.let { out.add(it.coerceAtLeast(1)) }
        }
        return out
    }

    fun parseFirstDurationMinutes(normalizedText: String): Int? {
        durationHoursRegex.find(normalizedText)?.let {
            val h = it.groupValues[1].toDoubleOrNull() ?: return@let
            return (h * 60).toInt().coerceAtLeast(1)
        }
        durationMinutesRegex.find(normalizedText)?.let {
            return it.groupValues[1].toIntOrNull()?.coerceAtLeast(1)
        }
        return null
    }

    private fun extractAmounts(normalizedText: String): List<Double> {
        return explicitAmountRegex.findAll(normalizedText).mapNotNull { m ->
            (m.groupValues[1].ifBlank { m.groupValues[2] }).toDoubleOrNull()
        }.filter { it > 0.0 }.toList()
    }

    /**
     * Parses explicit historical or relative calendar dates from Chinese text:
     * "2026-12-20", "2026年12月20号", "12月20号", "12/20", "3天前", "上周五", "大前天", "前天", "昨天", "今天".
     * Returns `(resolvedDate, hasExplicitDateMention)`.
     */
    fun extractExplicitDate(rawText: String, now: LocalDateTime = LocalDateTime.now()): Pair<LocalDate, Boolean> {
        val today = now.toLocalDate()
        val text = rawText.trim()

        // 1. Full YYYY-MM-DD / YYYY/MM/DD / YYYY年M月D日/号
        Regex("""(20\d{2})\s*[-/.年]\s*(\d{1,2})\s*[-/.月]\s*(\d{1,2})\s*[日号]?""").find(text)?.let { m ->
            val y = m.groupValues[1].toIntOrNull()
            val mon = m.groupValues[2].toIntOrNull()
            val d = m.groupValues[3].toIntOrNull()
            if (y != null && mon != null && d != null) {
                runCatching { LocalDate.of(y, mon, d) }.getOrNull()?.let { return it to true }
            }
        }

        // 2. Month & Day ("12月20号", "去年12月20日", "上个月15号")
        Regex("""(?:(去年|今年|明年|上个?月)\s*)?(\d{1,2})\s*月\s*(\d{1,2})\s*[日号]?(?!分)""").find(text)?.let { m ->
            val yearHint = m.groupValues[1]
            val mon = m.groupValues[2].toIntOrNull()
            val d = m.groupValues[3].toIntOrNull()
            if (mon != null && d != null) {
                val baseYear = when {
                    yearHint.contains("去年") -> today.year - 1
                    yearHint.contains("明年") -> today.year + 1
                    else -> today.year
                }
                runCatching { LocalDate.of(baseYear, mon, d) }.getOrNull()?.let { candidate ->
                    val resolved = if (yearHint.isBlank() && candidate.isAfter(today.plusDays(1))) {
                        candidate.minusYears(1)
                    } else {
                        candidate
                    }
                    return resolved to true
                }
            }
        }

        // 3. "上个月15号" (without explicit month number)
        Regex("""上个?月\s*(\d{1,2})\s*[日号]""").find(text)?.let { m ->
            val d = m.groupValues[1].toIntOrNull()
            if (d != null && d in 1..31) {
                val prevMonth = today.minusMonths(1)
                val safeDay = d.coerceAtMost(prevMonth.lengthOfMonth())
                return LocalDate.of(prevMonth.year, prevMonth.month, safeDay) to true
            }
        }

        // 4. Slash M/D (e.g., "12/20", safe against clock/time dashes)
        Regex("""(?<![\d.])(\d{1,2})/(\d{1,2})(?![/\d:])""").find(text)?.let { m ->
            val mon = m.groupValues[1].toIntOrNull()
            val d = m.groupValues[2].toIntOrNull()
            if (mon != null && d != null) {
                runCatching { LocalDate.of(today.year, mon, d) }.getOrNull()?.let { candidate ->
                    val resolved = if (candidate.isAfter(today.plusDays(1))) candidate.minusYears(1) else candidate
                    return resolved to true
                }
            }
        }

        // 5. Relative day count ("3天前", "五天前")
        Regex("""(\d+|[一二两三四五六七八九十]+)\s*天前""").find(text)?.let { m ->
            val n = m.groupValues[1].toIntOrNull() ?: parseChineseInt(m.groupValues[1])
            if (n != null && n in 1..3650) {
                return today.minusDays(n.toLong()) to true
            }
        }

        // 6. Weekdays ("上周五", "上星期三", "本周二", "这周一")
        Regex("""(上上个?周|上周|上个周|上星期|本周|这周|这星期)([一二三四五六日天])""").find(text)?.let { m ->
            val prefix = m.groupValues[1]
            val targetDow = parseChineseDayOfWeek(m.groupValues[2])
            if (targetDow != null) {
                val currentMonday = today.minusDays((today.dayOfWeek.value - 1).toLong())
                val weekMonday = when {
                    prefix.startsWith("上上") -> currentMonday.minusWeeks(2)
                    prefix.startsWith("上") -> currentMonday.minusWeeks(1)
                    else -> currentMonday
                }
                val resolved = weekMonday.plusDays((targetDow.value - 1).toLong())
                return resolved to true
            }
        }

        // 7. Colloquial recent days
        return when {
            text.contains("大前天") -> today.minusDays(3) to true
            text.contains("前天") -> today.minusDays(2) to true
            text.contains("昨晚") || text.contains("昨天") || text.contains("昨夜") || text.contains("昨早") ->
                today.minusDays(1) to true
            text.contains("今天") || text.contains("今晚") || text.contains("今早") ->
                today to true
            else -> today to false
        }
    }

    fun stripLeadingDatePhrases(rawText: String): String {
        var s = rawText.trim()
        val datePrefixRegex = Regex(
            """^(?:20\d{2}\s*[-/.年]\s*\d{1,2}\s*[-/.月]\s*\d{1,2}\s*[日号]?|(?:去年|今年|明年)?\s*\d{1,2}\s*月\s*\d{1,2}\s*[日号]?|上个?月\s*\d{1,2}\s*[日号]|\d{1,2}/\d{1,2}|(?:\d+|[一二两三四五六七八九十]+)\s*天前|(?:上上个?周|上周|上个周|上星期|本周|这周|这星期)[一二三四五六日天]|大前天|前天|昨晚|昨天|昨夜|昨早|今天|今晚|今早)[，,\s]*"""
        )
        while (true) {
            val next = datePrefixRegex.replaceFirst(s, "").trim()
            if (next == s) break
            s = next
        }
        return s
    }

    /**
     * Strips date expressions and clock tokens before extracting plain recharge/consume amounts
     * so digits like "2026-12-20", "12月20号", or "3天前" are never mistaken for money amounts.
     */
    fun stripDateTokensForMoneySearch(normalizedText: String): String {
        return normalizedText
            .replace(Regex("""20\d{2}\s*[-/.年]\s*\d{1,2}\s*[-/.月]\s*\d{1,2}\s*[日号]?"""), " ")
            .replace(Regex("""(?:去年|今年|明年|上个?月)?\s*\d{1,2}\s*月\s*\d{1,2}\s*[日号]?"""), " ")
            .replace(Regex("""(?<![\d.])\d{1,2}/\d{1,2}(?![/\d:])"""), " ")
            .replace(Regex("""(\d+|[一二两三四五六七八九十]+)\s*天前"""), " ")
            .replace(clockTokenRegex, " ")
    }

    private fun parseChineseDayOfWeek(ch: String): java.time.DayOfWeek? = when (ch) {
        "一" -> java.time.DayOfWeek.MONDAY
        "二" -> java.time.DayOfWeek.TUESDAY
        "三" -> java.time.DayOfWeek.WEDNESDAY
        "四" -> java.time.DayOfWeek.THURSDAY
        "五" -> java.time.DayOfWeek.FRIDAY
        "六" -> java.time.DayOfWeek.SATURDAY
        "日", "天" -> java.time.DayOfWeek.SUNDAY
        else -> null
    }

    private fun detectGlobalPeriodHint(text: String): String {
        return when {
            text.contains("凌晨") || text.contains("半夜") || text.contains("夜里") -> "凌晨"
            text.contains("昨晚") || text.contains("今晚") || text.contains("晚上") || text.contains("傍晚") -> "晚上"
            text.contains("下午") -> "下午"
            text.contains("中午") -> "中午"
            text.contains("早上") || text.contains("上午") -> "上午"
            else -> ""
        }
    }

    private fun inheritPeriodHintFromPrior(prior: ExtractedTimeSpan?, fallbackGlobal: String): String {
        if (prior == null) return fallbackGlobal
        return when {
            prior.endTime.hour in 0..5 -> "凌晨"
            prior.endTime.hour >= 18 -> "晚上"
            prior.endTime.hour in 12..17 -> "下午"
            else -> fallbackGlobal
        }
    }

    private fun findNearbyPeriodHint(text: String, index: Int, stopAt: Int = 0): String {
        val from = maxOf(stopAt, (index - 8).coerceAtLeast(0))
        val snippet = text.substring(from, index)
        return when {
            snippet.contains("凌晨") || snippet.contains("半夜") || snippet.contains("夜里") -> "凌晨"
            snippet.contains("晚上") || snippet.contains("今晚") || snippet.contains("昨晚") || snippet.contains("傍晚") -> "晚上"
            snippet.contains("下午") -> "下午"
            snippet.contains("中午") -> "中午"
            snippet.contains("上午") || snippet.contains("早上") || snippet.contains("早晨") -> "上午"
            else -> ""
        }
    }

    private fun resolveDateTime(
        baseDate: LocalDate,
        rawHour: Int,
        minute: Int,
        periodHint: String,
        afterRef: LocalDateTime?
    ): LocalDateTime {
        var h = rawHour.coerceIn(0, 24)
        var extraDays = 0L

        if (h == 24) {
            h = 0
            extraDays = 1L
        } else {
            h = when {
                periodHint.contains("凌晨") || periodHint.contains("半夜") || periodHint.contains("夜里") ->
                    if (h == 12) 0 else h
                periodHint.contains("下午") || periodHint.contains("傍晚") || periodHint.contains("晚") ->
                    when {
                        h == 12 && periodHint.contains("晚") -> {
                            extraDays = 1L
                            0
                        }
                        h in 1..11 -> h + 12
                        else -> h
                    }
                periodHint.contains("中午") ->
                    if (h in 1..2) h + 12 else h
                else -> h
            }
        }

        var dt = LocalDateTime.of(baseDate.plusDays(extraDays), LocalTime.of(h % 24, minute.coerceIn(0, 59)))
        if (afterRef != null && !dt.isAfter(afterRef)) {
            // If same clock period failed ("下午5点到6点" -> 17:00..06:00 missing PM, try +12h first if sensible)
            if (periodHint.isBlank() && rawHour in 1..11 && afterRef.hour >= 12) {
                val pmCandidate = LocalDateTime.of(afterRef.toLocalDate(), LocalTime.of(rawHour + 12, minute))
                if (pmCandidate.isAfter(afterRef)) {
                    return pmCandidate
                }
            }
            dt = dt.plusDays(1)
        }
        return dt
    }

    private fun chineseSimpleDigit(ch: String): Int? = when (ch.trim()) {
        "零", "〇" -> 0
        "一" -> 1
        "二", "两" -> 2
        "三" -> 3
        "四" -> 4
        "五" -> 5
        "六" -> 6
        "七" -> 7
        "八" -> 8
        "九" -> 9
        "十" -> 10
        else -> null
    }

    private fun parseChineseMinute(raw: String): Int? {
        val cleaned = raw.trim()
        if (cleaned.startsWith("零") || cleaned.startsWith("〇")) {
            val digit = chineseSimpleDigit(cleaned.drop(1))
            return digit?.takeIf { it in 0..9 }
        }
        return parseChineseInt(cleaned)?.takeIf { it in 0..59 }
    }

    fun parseChineseInt(raw: String): Int? {
        val s = raw.trim()
        if (s.isEmpty()) return null
        if (s.all { it.isDigit() }) return s.toIntOrNull()

        // Spoken shorthand like "一百五" -> 150, "两千五" -> 2500
        Regex("""^([一二两三四五六七八九])百([一二三四五六七八九])$""").matchEntire(s)?.let { m ->
            val h = chineseSimpleDigit(m.groupValues[1]) ?: return@let
            val t = chineseSimpleDigit(m.groupValues[2]) ?: return@let
            return h * 100 + t * 10
        }

        var total = 0
        var current = 0
        var hasValid = false

        for (ch in s) {
            val d = chineseSimpleDigit(ch.toString())
            when {
                d != null && d in 0..9 -> {
                    current = d
                    hasValid = true
                }
                ch == '十' -> {
                    total += (if (current == 0) 1 else current) * 10
                    current = 0
                    hasValid = true
                }
                ch == '百' -> {
                    total += (if (current == 0) 1 else current) * 100
                    current = 0
                    hasValid = true
                }
                ch == '千' -> {
                    total += (if (current == 0) 1 else current) * 1000
                    current = 0
                    hasValid = true
                }
                ch == '万' -> {
                    total = (total + current) * 10000
                    current = 0
                    hasValid = true
                }
                else -> return null
            }
        }
        return if (hasValid) total + current else null
    }
}
