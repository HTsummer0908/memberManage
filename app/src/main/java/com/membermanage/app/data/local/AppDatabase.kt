package com.membermanage.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.membermanage.app.data.local.dao.AccountDao
import com.membermanage.app.data.local.dao.AiMessageDao
import com.membermanage.app.data.local.dao.BillingDao
import com.membermanage.app.data.local.dao.CustomerSourceDao
import com.membermanage.app.data.local.dao.GameTagDao
import com.membermanage.app.data.local.dao.MemberDao
import com.membermanage.app.data.local.dao.TransactionDao
import com.membermanage.app.data.local.entity.AccountEntity
import com.membermanage.app.data.local.entity.AiChatMessageEntity
import com.membermanage.app.data.local.entity.BillingAddonEntity
import com.membermanage.app.data.local.entity.BillingConfigEntity
import com.membermanage.app.data.local.entity.CustomerSourceEntity
import com.membermanage.app.data.local.entity.GameTagEntity
import com.membermanage.app.data.local.entity.MemberEntity
import com.membermanage.app.data.local.entity.PriceRuleEntity
import com.membermanage.app.data.local.entity.TransactionEntity

@Database(
    entities = [
        AccountEntity::class,
        MemberEntity::class,
        CustomerSourceEntity::class,
        GameTagEntity::class,
        BillingConfigEntity::class,
        PriceRuleEntity::class,
        BillingAddonEntity::class,
        TransactionEntity::class,
        AiChatMessageEntity::class
    ],
    version = 8,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun memberDao(): MemberDao
    abstract fun customerSourceDao(): CustomerSourceDao
    abstract fun gameTagDao(): GameTagDao
    abstract fun billingDao(): BillingDao
    abstract fun transactionDao(): TransactionDao
    abstract fun aiMessageDao(): AiMessageDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE members ADD COLUMN source TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS customer_sources (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        account_id INTEGER NOT NULL,
                        name TEXT NOT NULL,
                        sort_order INTEGER NOT NULL,
                        FOREIGN KEY(account_id) REFERENCES accounts(id) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_customer_sources_account_id ON customer_sources(account_id)")
                db.execSQL("INSERT INTO customer_sources (account_id, name, sort_order) SELECT id, '闲鱼', 0 FROM accounts")
                db.execSQL("INSERT INTO customer_sources (account_id, name, sort_order) SELECT id, '小红书', 1 FROM accounts")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE members ADD COLUMN customer_type TEXT NOT NULL DEFAULT 'MEMBER'")
                db.execSQL("ALTER TABLE members ADD COLUMN favorite_game TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE transactions ADD COLUMN payment_mode TEXT NOT NULL DEFAULT 'BALANCE'")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS game_tags (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        account_id INTEGER NOT NULL,
                        name TEXT NOT NULL,
                        sort_order INTEGER NOT NULL,
                        FOREIGN KEY(account_id) REFERENCES accounts(id) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_game_tags_account_id ON game_tags(account_id)")
                db.execSQL("INSERT INTO game_tags (account_id, name, sort_order) SELECT id, '桌游', 0 FROM accounts")
                db.execSQL("INSERT INTO game_tags (account_id, name, sort_order) SELECT id, 'Switch', 1 FROM accounts")
                db.execSQL("INSERT INTO game_tags (account_id, name, sort_order) SELECT id, '麻将', 2 FROM accounts")
                db.execSQL("INSERT INTO game_tags (account_id, name, sort_order) SELECT id, '剧本杀', 3 FROM accounts")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS billing_addons (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        account_id INTEGER NOT NULL,
                        config_id INTEGER NOT NULL,
                        name TEXT NOT NULL,
                        extra_hourly_price_cents INTEGER NOT NULL,
                        has_time_range INTEGER NOT NULL,
                        start_minute_of_day INTEGER NOT NULL,
                        end_minute_of_day INTEGER NOT NULL,
                        default_enabled INTEGER NOT NULL,
                        sort_order INTEGER NOT NULL,
                        FOREIGN KEY(account_id) REFERENCES accounts(id) ON DELETE CASCADE,
                        FOREIGN KEY(config_id) REFERENCES billing_configs(id) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_billing_addons_account_id ON billing_addons(account_id)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_billing_addons_config_id ON billing_addons(config_id)")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE accounts ADD COLUMN password_hint TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE accounts ADD COLUMN quick_durations_csv TEXT NOT NULL DEFAULT '30,60,90,120,180'")
                db.execSQL("ALTER TABLE transactions ADD COLUMN is_deleted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE transactions ADD COLUMN deleted_at INTEGER")
                db.execSQL("ALTER TABLE transactions ADD COLUMN updated_at INTEGER")
                db.execSQL("ALTER TABLE transactions ADD COLUMN config_id INTEGER")
                db.execSQL("ALTER TABLE transactions ADD COLUMN selected_addon_names_json TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN entry_source TEXT NOT NULL DEFAULT 'MANUAL'")
                db.execSQL("ALTER TABLE transactions ADD COLUMN ai_source_text TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE transactions ADD COLUMN play_segments_json TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS ai_messages (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        account_id INTEGER NOT NULL,
                        client_id TEXT NOT NULL,
                        role TEXT NOT NULL,
                        text TEXT NOT NULL,
                        query_card_json TEXT NOT NULL DEFAULT '',
                        drafts_json TEXT NOT NULL DEFAULT '',
                        created_at INTEGER NOT NULL,
                        FOREIGN KEY(account_id) REFERENCES accounts(id) ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_ai_messages_account_id_created_at ON ai_messages(account_id, created_at)")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN direct_pay_cents INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun create(context: Context): AppDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "member_manage.db"
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8)
                .build()
        }
    }
}
