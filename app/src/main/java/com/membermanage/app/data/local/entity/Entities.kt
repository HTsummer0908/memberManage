package com.membermanage.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

object TransactionType {
    const val RECHARGE = "RECHARGE"
    const val PLAY_CONSUME = "PLAY_CONSUME"
    const val MANUAL_CONSUME = "MANUAL_CONSUME"
}

object CustomerType {
    const val MEMBER = "MEMBER"
    const val WALK_IN = "WALK_IN"
}

object PaymentMode {
    const val BALANCE = "BALANCE"
    const val DIRECT_PAY = "DIRECT_PAY"
    const val COMBINED = "COMBINED"

    fun balanceDeductedCents(
        paymentMode: String,
        amountCents: Long,
        directPayCents: Long = 0L
    ): Long {
        val safeAmount = amountCents.coerceAtLeast(0L)
        return when (paymentMode) {
            DIRECT_PAY -> 0L
            COMBINED -> (safeAmount - directPayCents.coerceIn(0L, safeAmount)).coerceAtLeast(0L)
            else -> safeAmount
        }
    }

    fun directPaidCents(
        paymentMode: String,
        amountCents: Long,
        directPayCents: Long = 0L
    ): Long {
        val safeAmount = amountCents.coerceAtLeast(0L)
        return when (paymentMode) {
            DIRECT_PAY -> safeAmount
            COMBINED -> directPayCents.coerceIn(0L, safeAmount)
            else -> 0L
        }
    }

    data class PaymentAllocation(
        val actualPaymentMode: String,
        val balanceDeductedCents: Long,
        val directPayCents: Long
    )

    fun resolveAllocation(
        requestedMode: String,
        availableBalanceCents: Long,
        amountCents: Long
    ): PaymentAllocation {
        val safeAmount = amountCents.coerceAtLeast(0L)
        return when (requestedMode) {
            DIRECT_PAY -> PaymentAllocation(DIRECT_PAY, 0L, safeAmount)
            COMBINED -> when {
                safeAmount == 0L -> PaymentAllocation(BALANCE, 0L, 0L)
                availableBalanceCents <= 0L -> PaymentAllocation(DIRECT_PAY, 0L, safeAmount)
                availableBalanceCents >= safeAmount -> PaymentAllocation(BALANCE, safeAmount, 0L)
                else -> PaymentAllocation(COMBINED, availableBalanceCents, safeAmount - availableBalanceCents)
            }
            else -> PaymentAllocation(BALANCE, safeAmount, 0L)
        }
    }
}

object EntrySource {
    const val MANUAL = "MANUAL"
    const val AI_ASSISTANT = "AI_ASSISTANT"
}

@Entity(
    tableName = "accounts",
    indices = [Index(value = ["username"], unique = true)]
)
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val username: String,
    @ColumnInfo(name = "password_hash") val passwordHash: String,
    val salt: String,
    @ColumnInfo(name = "password_hint") val passwordHint: String = "",
    @ColumnInfo(name = "display_name") val displayName: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "quick_durations_csv") val quickDurationsCsv: String = DEFAULT_QUICK_DURATIONS_CSV
) {
    companion object {
        const val DEFAULT_QUICK_DURATIONS_CSV = "30,60,90,120,180"
    }
}

val AccountEntity.hasPassword: Boolean
    get() = passwordHash.isNotEmpty()

@Entity(
    tableName = "members",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["account_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["account_id"])]
)
data class MemberEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "account_id") val accountId: Long,
    val name: String,
    val phone: String = "",
    val source: String = "",
    @ColumnInfo(name = "customer_type") val customerType: String = CustomerType.MEMBER,
    @ColumnInfo(name = "favorite_game") val favoriteGame: String = "",
    val note: String = "",
    @ColumnInfo(name = "balance_cents") val balanceCents: Long = 0L,
    @ColumnInfo(name = "total_recharge_cents") val totalRechargeCents: Long = 0L,
    @ColumnInfo(name = "total_consume_cents") val totalConsumeCents: Long = 0L,
    @ColumnInfo(name = "total_play_minutes") val totalPlayMinutes: Int = 0,
    @ColumnInfo(name = "is_archived") val isArchived: Boolean = false,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)

@Entity(
    tableName = "billing_configs",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["account_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["account_id"])]
)
data class BillingConfigEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "account_id") val accountId: Long,
    val name: String,
    @ColumnInfo(name = "default_hourly_price_cents") val defaultHourlyPriceCents: Long,
    @ColumnInfo(name = "billing_unit_minutes") val billingUnitMinutes: Int = 30,
    @ColumnInfo(name = "is_default") val isDefault: Boolean = false,
    @ColumnInfo(name = "created_at") val createdAt: Long
)

@Entity(
    tableName = "price_rules",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["account_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = BillingConfigEntity::class,
            parentColumns = ["id"],
            childColumns = ["config_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["account_id"]),
        Index(value = ["config_id"])
    ]
)
data class PriceRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "account_id") val accountId: Long,
    @ColumnInfo(name = "config_id") val configId: Long,
    val label: String,
    @ColumnInfo(name = "start_minute_of_day") val startMinuteOfDay: Int,
    @ColumnInfo(name = "end_minute_of_day") val endMinuteOfDay: Int,
    @ColumnInfo(name = "hourly_price_cents") val hourlyPriceCents: Long,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0
)

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["account_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = MemberEntity::class,
            parentColumns = ["id"],
            childColumns = ["member_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["account_id"]),
        Index(value = ["member_id"]),
        Index(value = ["account_id", "created_at"])
    ]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "account_id") val accountId: Long,
    @ColumnInfo(name = "member_id") val memberId: Long,
    val type: String,
    @ColumnInfo(name = "payment_mode") val paymentMode: String = PaymentMode.BALANCE,
    @ColumnInfo(name = "amount_cents") val amountCents: Long,
    @ColumnInfo(name = "direct_pay_cents") val directPayCents: Long = 0L,
    @ColumnInfo(name = "gift_cents") val giftCents: Long = 0L,
    @ColumnInfo(name = "balance_after_cents") val balanceAfterCents: Long,
    @ColumnInfo(name = "config_name") val configName: String = "",
    @ColumnInfo(name = "start_time_millis") val startTimeMillis: Long? = null,
    @ColumnInfo(name = "end_time_millis") val endTimeMillis: Long? = null,
    @ColumnInfo(name = "duration_minutes") val durationMinutes: Int = 0,
    @ColumnInfo(name = "billed_minutes") val billedMinutes: Int = 0,
    @ColumnInfo(name = "calculated_cents") val calculatedCents: Long = 0L,
    @ColumnInfo(name = "fee_breakdown_json") val feeBreakdownJson: String = "",
    val note: String = "",
    @ColumnInfo(name = "is_voided") val isVoided: Boolean = false,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "is_deleted") val isDeleted: Boolean = false,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
    @ColumnInfo(name = "updated_at") val updatedAt: Long? = null,
    @ColumnInfo(name = "config_id") val configId: Long? = null,
    @ColumnInfo(name = "selected_addon_names_json") val selectedAddonNamesJson: String = "",
    @ColumnInfo(name = "entry_source") val entrySource: String = EntrySource.MANUAL,
    @ColumnInfo(name = "ai_source_text") val aiSourceText: String = "",
    @ColumnInfo(name = "play_segments_json") val playSegmentsJson: String = ""
)

@Entity(
    tableName = "ai_messages",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["account_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["account_id", "created_at"])
    ]
)
data class AiChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "account_id") val accountId: Long,
    @ColumnInfo(name = "client_id") val clientId: String,
    val role: String,
    val text: String,
    @ColumnInfo(name = "query_card_json") val queryCardJson: String = "",
    @ColumnInfo(name = "drafts_json") val draftsJson: String = "",
    @ColumnInfo(name = "created_at") val createdAt: Long
)

@Entity(
    tableName = "customer_sources",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["account_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["account_id"])]
)
data class CustomerSourceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "account_id") val accountId: Long,
    val name: String,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0
)

@Entity(
    tableName = "game_tags",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["account_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["account_id"])]
)
data class GameTagEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "account_id") val accountId: Long,
    val name: String,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0
)

@Entity(
    tableName = "billing_addons",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["account_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = BillingConfigEntity::class,
            parentColumns = ["id"],
            childColumns = ["config_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["account_id"]),
        Index(value = ["config_id"])
    ]
)
data class BillingAddonEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "account_id") val accountId: Long,
    @ColumnInfo(name = "config_id") val configId: Long,
    val name: String,
    @ColumnInfo(name = "extra_hourly_price_cents") val extraHourlyPriceCents: Long,
    @ColumnInfo(name = "has_time_range") val hasTimeRange: Boolean = false,
    @ColumnInfo(name = "start_minute_of_day") val startMinuteOfDay: Int = 0,
    @ColumnInfo(name = "end_minute_of_day") val endMinuteOfDay: Int = 1440,
    @ColumnInfo(name = "default_enabled") val defaultEnabled: Boolean = false,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0
)

data class BillingConfigWithRules(
    @Embedded val config: BillingConfigEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "config_id"
    )
    val rules: List<PriceRuleEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "config_id"
    )
    val addons: List<BillingAddonEntity> = emptyList()
)

data class TransactionWithMember(
    @Embedded val transaction: TransactionEntity,
    @ColumnInfo(name = "member_name") val memberName: String
)
