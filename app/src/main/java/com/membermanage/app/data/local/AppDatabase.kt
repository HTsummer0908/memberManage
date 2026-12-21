package com.membermanage.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.membermanage.app.data.local.dao.AccountDao
import com.membermanage.app.data.local.dao.BillingDao
import com.membermanage.app.data.local.dao.MemberDao
import com.membermanage.app.data.local.dao.TransactionDao
import com.membermanage.app.data.local.entity.AccountEntity
import com.membermanage.app.data.local.entity.BillingConfigEntity
import com.membermanage.app.data.local.entity.MemberEntity
import com.membermanage.app.data.local.entity.PriceRuleEntity
import com.membermanage.app.data.local.entity.TransactionEntity

@Database(
    entities = [
        AccountEntity::class,
        MemberEntity::class,
        BillingConfigEntity::class,
        PriceRuleEntity::class,
        TransactionEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun memberDao(): MemberDao
    abstract fun billingDao(): BillingDao
    abstract fun transactionDao(): TransactionDao

    companion object {
        fun create(context: Context): AppDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "member_manage.db"
            ).build()
        }
    }
}
