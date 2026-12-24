package com.membermanage.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SegmentedPillLayoutTest {

    @Test
    fun equalWidthSlots_coverTotalWidthWithoutGaps() {
        listOf(360, 1001, 1080).forEach { totalWidth ->
            listOf(2, 3, 4).forEach { count ->
                val slots = calculateEqualWidthSlots(totalWidth, count)
                assertEquals(count, slots.size)
                assertEquals(totalWidth, slots.sumOf { it.second })
                for (i in 0 until count - 1) {
                    assertEquals(slots[i].first + slots[i].second, slots[i + 1].first)
                }
                assertEquals(0, slots.first().first)
                assertEquals(totalWidth, slots.last().first + slots.last().second)
            }
        }
    }

    @Test
    fun interpolatePillBounds_interpolatesBothOffsetAndWidthAcrossVariableSlots() {
        // Variable-width tabs e.g. "近7日"(90px), "近30日"(110px), "本月"(80px)
        val slots = listOf(0 to 90, 90 to 110, 200 to 80)
        val total = 280

        assertEquals(0 to 90, interpolatePillBounds(slots, 0f, total))
        assertEquals(90 to 110, interpolatePillBounds(slots, 1f, total))
        assertEquals(200 to 80, interpolatePillBounds(slots, 2f, total))

        // Midpoint between slot 0 (0, 90) and slot 1 (90, 110) -> (45, 100)
        assertEquals(45 to 100, interpolatePillBounds(slots, 0.5f, total))
        // Midpoint between slot 1 (90, 110) and slot 2 (200, 80) -> (145, 95)
        assertEquals(145 to 95, interpolatePillBounds(slots, 1.5f, total))

        // Clamps safely for out-of-range positions
        assertEquals(0 to 90, interpolatePillBounds(slots, -0.5f, total))
        val clampedEnd = interpolatePillBounds(slots, 5f, total)
        assertEquals(200 to 80, clampedEnd)
        assertTrue(clampedEnd.first + clampedEnd.second <= total)
    }

    @Test
    fun calculateLoopingScrollTarget_wrapsViaShortestPath() {
        // 60-minute wheel with virtualCount = 60000, currently at block 500 minute 59 (30059)
        assertEquals(30060, calculateLoopingScrollTarget(30059, 60, 0, 60000))
        // Currently at block 500 minute 0 (30000), targeting 59 wraps backward by 1
        assertEquals(29999, calculateLoopingScrollTarget(30000, 60, 59, 60000))
        // 25-value hour wheel (0..24), wrapping 24 -> 0 takes +1 step
        assertEquals(12525, calculateLoopingScrollTarget(12524, 25, 0, 25000))
        assertEquals(12499, calculateLoopingScrollTarget(12500, 25, 24, 25000))
    }
}
