package com.membermanage.app

import android.app.Application
import com.membermanage.app.data.ai.AiLlmClient
import com.membermanage.app.data.backup.AutoBackupManager
import com.membermanage.app.data.backup.BackupManager
import com.membermanage.app.data.local.AppDatabase
import com.membermanage.app.data.repository.AccountRepository
import com.membermanage.app.data.repository.AiAssistantRepository
import com.membermanage.app.data.repository.BillingRepository
import com.membermanage.app.data.repository.CustomerSourceRepository
import com.membermanage.app.data.repository.GameTagRepository
import com.membermanage.app.data.repository.MemberRepository
import com.membermanage.app.data.repository.TransactionRepository
import com.membermanage.app.data.session.SessionPreferences
import com.membermanage.app.data.update.AppUpdateManager

class AppContainer(application: Application) {
    val database: AppDatabase = AppDatabase.create(application)
    val sessionPreferences: SessionPreferences = SessionPreferences(application)
    val accountRepository: AccountRepository = AccountRepository(database, sessionPreferences)
    val memberRepository: MemberRepository = MemberRepository(database)
    val customerSourceRepository: CustomerSourceRepository = CustomerSourceRepository(database)
    val gameTagRepository: GameTagRepository = GameTagRepository(database)
    val billingRepository: BillingRepository = BillingRepository(database)
    val transactionRepository: TransactionRepository = TransactionRepository(database)
    val aiAssistantRepository: AiAssistantRepository = AiAssistantRepository(database)
    val aiLlmClient: AiLlmClient = AiLlmClient()
    val backupManager: BackupManager = BackupManager(database)
    val autoBackupManager: AutoBackupManager = AutoBackupManager(application, database, backupManager, sessionPreferences)
    val appUpdateManager: AppUpdateManager = AppUpdateManager(application)
}

class MemberManageApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
