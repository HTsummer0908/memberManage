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
}
