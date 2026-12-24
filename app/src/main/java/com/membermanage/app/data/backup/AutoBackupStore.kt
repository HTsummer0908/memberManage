package com.membermanage.app.data.backup

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Serializable
data class DailyAutoBackupBundle(
    val bundleVersion: Int = 1,
    val dateKey: String,
    val createdAt: Long,
    val accountBackups: List<AccountBackupPayload>
)

data class AutoBackupEntry(
    val fileName: String,
    val dateKey: String,
    val createdAt: Long,
    val fileSizeBytes: Long,
    val accountCount: Int,
    val memberCount: Int,
    val transactionCount: Int,
    val accounts: List<AccountBackupPayload>
)

class AutoBackupStore(
    private val backupDir: File,
    private val maxRetentionCount: Int = MAX_RETENTION_COUNT
) {
    private val mutex = Mutex()
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val timeFormatter = DateTimeFormatter.ofPattern("HHmmss")

    companion object {
        const val MAX_RETENTION_COUNT = 3
        const val FILE_PREFIX = "auto_backup_"
        const val FILE_SUFFIX = ".json"
    }

    suspend fun runDailyBackupIfNeeded(
        todayDateKey: String,
        lastBackupDateKey: String,
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
        exportAllAccounts: suspend () -> Result<List<AccountBackupPayload>>,
        onBackupRecorded: suspend (String) -> Unit
    ): Result<AutoBackupEntry?> = mutex.withLock {
        if (lastBackupDateKey == todayDateKey) {
            return Result.success(null)
        }
        return runCatching {
            val payloads = exportAllAccounts().getOrThrow()
            if (payloads.isEmpty()) {
                return@runCatching null
            }

            if (!backupDir.exists()) {
                backupDir.mkdirs()
            }
            cleanupTempFiles()

            // Remove any existing file from the exact same dateKey to guarantee at most one file per day
            backupDir.listFiles()
                ?.filter { it.isFile && it.name.startsWith("${FILE_PREFIX}${todayDateKey}_") && it.name.endsWith(FILE_SUFFIX) }
                ?.forEach { it.delete() }

            val timePart = Instant.ofEpochMilli(nowMillis).atZone(zoneId).format(timeFormatter)
            val finalName = "${FILE_PREFIX}${todayDateKey}_${timePart}${FILE_SUFFIX}"
            val tempFile = File(backupDir, "$finalName.tmp")
            val finalFile = File(backupDir, finalName)

            val bundle = DailyAutoBackupBundle(
                bundleVersion = 1,
                dateKey = todayDateKey,
                createdAt = nowMillis,
                accountBackups = payloads
            )
            val encoded = json.encodeToString(bundle)
            tempFile.writeText(encoded, Charsets.UTF_8)
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }

            pruneOldBackups()
            onBackupRecorded(todayDateKey)

            toEntry(finalFile, bundle)
        }
    }

    fun listBackups(): List<AutoBackupEntry> {
        if (!backupDir.exists()) return emptyList()
        return backupFilesSortedNewestFirst()
            .mapNotNull { file ->
                runCatching {
                    val raw = file.readText(Charsets.UTF_8)
                    val bundle = json.decodeFromString<DailyAutoBackupBundle>(raw)
                    toEntry(file, bundle)
                }.getOrNull()
            }
            .take(maxRetentionCount)
    }

    fun encodeSingleAccountJson(payload: AccountBackupPayload): String {
        return json.encodeToString(payload)
    }

    private fun toEntry(file: File, bundle: DailyAutoBackupBundle): AutoBackupEntry {
        return AutoBackupEntry(
            fileName = file.name,
            dateKey = bundle.dateKey,
            createdAt = bundle.createdAt,
            fileSizeBytes = file.length(),
            accountCount = bundle.accountBackups.size,
            memberCount = bundle.accountBackups.sumOf { it.members.size },
            transactionCount = bundle.accountBackups.sumOf { it.transactions.size },
            accounts = bundle.accountBackups
        )
    }

    private fun backupFilesSortedNewestFirst(): List<File> {
        return backupDir.listFiles()
            ?.filter { it.isFile && it.name.startsWith(FILE_PREFIX) && it.name.endsWith(FILE_SUFFIX) }
            ?.sortedWith(compareByDescending<File> { it.name }.thenByDescending { it.lastModified() })
            .orEmpty()
    }

    private fun pruneOldBackups() {
        val files = backupFilesSortedNewestFirst()
        if (files.size > maxRetentionCount) {
            files.drop(maxRetentionCount).forEach { it.delete() }
        }
    }

    private fun cleanupTempFiles() {
        backupDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".tmp") }
            ?.forEach { it.delete() }
    }
}
