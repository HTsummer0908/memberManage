package com.membermanage.app.data.session

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "member_manage_session")

class SessionPreferences(private val context: Context) {
    private val keyAccountId = longPreferencesKey("current_account_id")

    val currentAccountId: Flow<Long?> = context.dataStore.data.map { prefs ->
        val id = prefs[keyAccountId]
        if (id != null && id > 0L) id else null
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
}
