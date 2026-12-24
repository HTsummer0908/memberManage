package com.membermanage.app.data.backup

import android.content.Context
import com.membermanage.app.data.local.AppDatabase
import com.membermanage.app.data.session.SessionPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class AutoBackupManager(
    context: Context,
    private val db: AppDatabase,
    private val backupManager: BackupManager,
    private val sessionPreferences: SessionPreferences
) {
    private val store = AutoBackupStore(File(context.filesDir, "auto_backups"))
    private val dateFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    suspend fun runDailyBackupIfNeeded(): Result<AutoBackupEntry?> = withContext(Dispatchers.IO) {
        val zone = ZoneId.systemDefault()
        val todayKey = LocalDate.now(zone).format(dateFormatter)
        val lastKey = sessionPreferences.lastAutoBackupDate.first()
        store.runDailyBackupIfNeeded(
            todayDateKey = todayKey,
            lastBackupDateKey = lastKey,
            nowMillis = System.currentTimeMillis(),
            zoneId = zone,
            exportAllAccounts = {
                runCatching {
                    val accounts = db.accountDao().getAllAccountsOnce()
                    accounts.map { account ->
                        backupManager.exportAccountPayload(account.id).getOrThrow()
                    }
                }
            },
            onBackupRecorded = { dateKey ->
                sessionPreferences.setLastAutoBackupDate(dateKey)
            }
        )
    }

    suspend fun listBackups(): List<AutoBackupEntry> = withContext(Dispatchers.IO) {
        store.listBackups()
    }

    fun encodeSingleAccountJson(payload: AccountBackupPayload): String {
        return store.encodeSingleAccountJson(payload)
    }
}
