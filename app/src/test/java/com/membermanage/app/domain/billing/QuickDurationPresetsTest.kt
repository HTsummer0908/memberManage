package com.membermanage.app.domain.billing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickDurationPresetsTest {

    @Test
    fun `parseCsv falls back to defaults on blank or invalid input and sorts distinct values`() {
        assertEquals(QuickDurationPresets.DEFAULT_MINUTES, QuickDurationPresets.parseCsv(""))
        assertEquals(QuickDurationPresets.DEFAULT_MINUTES, QuickDurationPresets.parseCsv("0,-5,9999,abc"))
        assertEquals(listOf(30, 60, 120), QuickDurationPresets.parseCsv("120, 30, 60, 30, 0"))
    }

    @Test
    fun `formatLabel produces concise Chinese labels`() {
        assertEquals("30分钟", QuickDurationPresets.formatLabel(30))
        assertEquals("1小时", QuickDurationPresets.formatLabel(60))
        assertEquals("1.5小时", QuickDurationPresets.formatLabel(90))
        assertEquals("2小时", QuickDurationPresets.formatLabel(120))
        assertEquals("2.5小时", QuickDurationPresets.formatLabel(150))
        assertEquals("1小时15分钟", QuickDurationPresets.formatLabel(75))
    }

    @Test
    fun `addPreset and removePreset enforce range, uniqueness, and non-empty invariant`() {
        val added = QuickDurationPresets.addPreset(listOf(30, 60), 45).getOrThrow()
        assertEquals(listOf(30, 45, 60), added)

        assertTrue(QuickDurationPresets.addPreset(added, 45).isFailure)
        assertTrue(QuickDurationPresets.addPreset(added, 0).isFailure)
        assertTrue(QuickDurationPresets.addPreset(added, 1441).isFailure)

        val removed = QuickDurationPresets.removePreset(listOf(30, 60), 30).getOrThrow()
        assertEquals(listOf(60), removed)
        assertTrue(QuickDurationPresets.removePreset(removed, 60).isFailure)
    }
}
