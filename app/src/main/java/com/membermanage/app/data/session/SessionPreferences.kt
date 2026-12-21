package com.membermanage.app.data.session

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "member_manage_session")

class SessionPreferences(private val context: Context) {
    private val keyAccountId = longPreferencesKey("current_account_id")
    private val keyTutorialCompletedAccounts = stringSetPreferencesKey("tutorial_completed_accounts")
    private val keyPendingTutorialMemberId = longPreferencesKey("pending_tutorial_member_id")
    private val keyPendingTutorialAccountId = longPreferencesKey("pending_tutorial_account_id")

    val currentAccountId: Flow<Long?> = context.dataStore.data.map { prefs ->
        val id = prefs[keyAccountId]
        if (id != null && id > 0L) id else null
    }

    val completedTutorialAccountIds: Flow<Set<Long>> = context.dataStore.data.map { prefs ->
        prefs[keyTutorialCompletedAccounts]
            ?.mapNotNull { it.toLongOrNull() }
            ?.toSet()
            ?: emptySet()
    }

    val pendingTutorialCleanup: Flow<Pair<Long, Long>?> = context.dataStore.data.map { prefs ->
        val accId = prefs[keyPendingTutorialAccountId]
        val memId = prefs[keyPendingTutorialMemberId]
        if (accId != null && accId > 0L && memId != null && memId > 0L) accId to memId else null
    }

    suspend fun setCurrentAccountId(accountId: Long?) {
        context.dataStore.edit { prefs ->
            if (accountId == null || accountId <= 0L) {
                prefs.remove(keyAccountId)
            } else {
                prefs[keyAccountId] = accountId
            }
        }
    }

    suspend fun markTutorialCompleted(accountId: Long) {
        context.dataStore.edit { prefs ->
            val current = prefs[keyTutorialCompletedAccounts].orEmpty().toMutableSet()
            current.add(accountId.toString())
            prefs[keyTutorialCompletedAccounts] = current
        }
    }

    suspend fun setPendingTutorialMember(accountId: Long?, memberId: Long?) {
        context.dataStore.edit { prefs ->
            if (accountId != null && accountId > 0L && memberId != null && memberId > 0L) {
                prefs[keyPendingTutorialAccountId] = accountId
                prefs[keyPendingTutorialMemberId] = memberId
            } else {
                prefs.remove(keyPendingTutorialAccountId)
                prefs.remove(keyPendingTutorialMemberId)
            }
        }
    }
}
