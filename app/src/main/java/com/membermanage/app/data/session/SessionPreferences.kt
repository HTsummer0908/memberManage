package com.membermanage.app.data.session

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.membermanage.app.domain.update.MirrorUrlHelper
import com.membermanage.app.domain.update.UpdatePreferencesState
import com.membermanage.app.ui.ai.AiProviderConfig
import com.membermanage.app.ui.ai.AiProviderPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "member_manage_session")

class SessionPreferences(private val context: Context) {
    private val keyAccountId = longPreferencesKey("current_account_id")
    private val keyHasSeenWelcome = booleanPreferencesKey("has_seen_welcome")
    private val keyTutorialCompletedAccounts = stringSetPreferencesKey("tutorial_completed_accounts")
    private val keyPendingTutorialMemberId = longPreferencesKey("pending_tutorial_member_id")
    private val keyPendingTutorialAccountId = longPreferencesKey("pending_tutorial_account_id")
    private val keyAutoCheckUpdates = booleanPreferencesKey("update_auto_check")
    private val keyUseUpdateMirror = booleanPreferencesKey("update_use_mirror")
    private val keyUpdateMirrorPrefix = stringPreferencesKey("update_mirror_prefix")
    private val keyIgnoredUpdateVersion = stringPreferencesKey("update_ignored_version")
    private val keyLastSilentCheckAt = longPreferencesKey("update_last_silent_check_at")
    private val keyLastAutoBackupDate = stringPreferencesKey("last_auto_backup_date")
    private val keyAiPreset = stringPreferencesKey("ai_provider_preset")
    private val keyAiBaseUrl = stringPreferencesKey("ai_provider_base_url")
    private val keyAiModel = stringPreferencesKey("ai_provider_model")
    private val keyAiApiKey = stringPreferencesKey("ai_provider_api_key")

    val currentAccountId: Flow<Long?> = context.dataStore.data.map { prefs ->
        val id = prefs[keyAccountId]
        if (id != null && id > 0L) id else null
    }

    val hasSeenWelcome: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[keyHasSeenWelcome] ?: false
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

    val updatePreferences: Flow<UpdatePreferencesState> = context.dataStore.data.map { prefs ->
        UpdatePreferencesState(
            autoCheckEnabled = prefs[keyAutoCheckUpdates] ?: true,
            useMirror = prefs[keyUseUpdateMirror] ?: false,
            mirrorPrefix = prefs[keyUpdateMirrorPrefix] ?: MirrorUrlHelper.DEFAULT_MIRROR_PREFIX,
            ignoredVersion = prefs[keyIgnoredUpdateVersion] ?: "",
            lastSilentCheckAt = prefs[keyLastSilentCheckAt] ?: 0L
        )
    }

    val lastAutoBackupDate: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[keyLastAutoBackupDate] ?: ""
    }

    val aiProviderConfig: Flow<AiProviderConfig> = context.dataStore.data.map { prefs ->
        val presetName = prefs[keyAiPreset] ?: AiProviderPreset.DEEPSEEK.name
        val preset = AiProviderPreset.entries.firstOrNull { it.name == presetName }
            ?: AiProviderPreset.DEEPSEEK
        val baseUrl = prefs[keyAiBaseUrl]?.takeIf { it.isNotBlank() } ?: preset.defaultBaseUrl
        val model = prefs[keyAiModel]?.takeIf { it.isNotBlank() } ?: preset.defaultModel
        val apiKey = prefs[keyAiApiKey] ?: ""
        AiProviderConfig(
            preset = preset,
            baseUrl = baseUrl,
            model = model,
            apiKey = apiKey
        )
    }

    suspend fun saveAiProviderConfig(config: AiProviderConfig) {
        context.dataStore.edit { prefs ->
            prefs[keyAiPreset] = config.preset.name
            prefs[keyAiBaseUrl] = config.baseUrl.trim()
            prefs[keyAiModel] = config.model.trim()
            prefs[keyAiApiKey] = config.apiKey.trim()
        }
    }

    suspend fun setLastAutoBackupDate(dateKey: String) {
        context.dataStore.edit { prefs ->
            prefs[keyLastAutoBackupDate] = dateKey.trim()
        }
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

    suspend fun markWelcomeSeen() {
        context.dataStore.edit { prefs ->
            prefs[keyHasSeenWelcome] = true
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

    suspend fun setAutoCheckUpdates(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[keyAutoCheckUpdates] = enabled
        }
    }

    suspend fun setUseMirrorAcceleration(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[keyUseUpdateMirror] = enabled
        }
    }

    suspend fun setMirrorPrefix(prefix: String) {
        context.dataStore.edit { prefs ->
            prefs[keyUpdateMirrorPrefix] = prefix.trim()
        }
    }

    suspend fun setIgnoredUpdateVersion(versionName: String) {
        context.dataStore.edit { prefs ->
            prefs[keyIgnoredUpdateVersion] = versionName.trim()
        }
    }

    suspend fun setLastSilentCheckAt(timestampMillis: Long) {
        context.dataStore.edit { prefs ->
            prefs[keyLastSilentCheckAt] = timestampMillis
        }
    }
}
