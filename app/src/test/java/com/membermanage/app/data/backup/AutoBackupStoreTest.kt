package com.membermanage.app.data.backup

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.time.ZoneId

class AutoBackupStoreTest {

    private fun samplePayload(username: String, memberCount: Int = 1) = AccountBackupPayload(
        exportedAt = 1734864000000L,
        accountUsername = username,
        accountDisplayName = "店长-$username",
        members = (1..memberCount).map {
            BackupMember(
                originalId = it.toLong(),
                name = "会员$it",
                balanceCents = 1000L,
                totalRechargeCents = 1000L,
                totalConsumeCents = 0L,
                totalPlayMinutes = 0,
                createdAt = 1L,
                updatedAt = 1L
            )
        },
        billingConfigs = emptyList(),
        transactions = emptyList()
    )

    @Test
    fun `daily backup runs at most once per day, skips empty accounts, and retains latest 3 copies`() = runTest {
        val tempDir = Files.createTempDirectory("auto_backup_test").toFile()
        try {
            val zone = ZoneId.of("Asia/Shanghai")
            val store = AutoBackupStore(tempDir, maxRetentionCount = 3)
            var lastRecorded = ""

            // Leftover temp file should be cleaned up on write
            File(tempDir, "stale.tmp").writeText("partial")

            // Empty account list -> skipped and date not marked complete
            val emptyRes = store.runDailyBackupIfNeeded(
                todayDateKey = "2026-12-20",
                lastBackupDateKey = lastRecorded,
                nowMillis = LocalDate.of(2026, 12, 20).atTime(9, 0).atZone(zone).toInstant().toEpochMilli(),
                zoneId = zone,
                exportAllAccounts = { Result.success(emptyList()) },
                onBackupRecorded = { lastRecorded = it }
            ).getOrThrow()
            assertNull(emptyRes)
            assertEquals("", lastRecorded)
            assertTrue(store.listBackups().isEmpty())

            // Run across 5 consecutive days -> only latest 3 kept
            for (day in 20..24) {
                val dateKey = "2026-12-$day"
                val ms = LocalDate.of(2026, 12, day).atTime(9, 30).atZone(zone).toInstant().toEpochMilli()
                val created = store.runDailyBackupIfNeeded(
                    todayDateKey = dateKey,
                    lastBackupDateKey = lastRecorded,
                    nowMillis = ms,
                    zoneId = zone,
                    exportAllAccounts = { Result.success(listOf(samplePayload("shop1", memberCount = day - 19), samplePayload("shop2"))) },
                    onBackupRecorded = { lastRecorded = it }
                ).getOrThrow()
                assertNotNull(created)
                assertEquals(dateKey, lastRecorded)

                // Second open on same day must be skipped
                val second = store.runDailyBackupIfNeeded(
                    todayDateKey = dateKey,
                    lastBackupDateKey = lastRecorded,
                    nowMillis = ms + 3600_000L,
                    zoneId = zone,
                    exportAllAccounts = { error("Should not export twice on same day") },
                    onBackupRecorded = { lastRecorded = it }
                ).getOrThrow()
                assertNull(second)
            }

            val retained = store.listBackups()
            assertEquals(3, retained.size)
            assertEquals(listOf("2026-12-24", "2026-12-23", "2026-12-22"), retained.map { it.dateKey })
            assertEquals(2, retained.first().accountCount)
            assertEquals(6, retained.first().memberCount) // 5 + 1
            assertTrue(tempDir.listFiles().orEmpty().none { it.name.endsWith(".tmp") })

            val rawJson = File(tempDir, retained.first().fileName).readText(Charsets.UTF_8)
            assertTrue(!rawJson.contains("passwordHash"))
            assertTrue(!rawJson.contains("\"salt\""))
            assertTrue(!rawJson.contains("passwordHint"))
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
