package com.riyadm.wakenudge.data.repo

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.riyadm.wakenudge.core.WakeJson
import com.riyadm.wakenudge.domain.model.EscapeAuditLog
import com.riyadm.wakenudge.domain.model.EscapeEvent
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

interface EscapeAuditStore {
    val events: Flow<List<EscapeEvent>>
    suspend fun record(event: EscapeEvent)
    suspend fun clear()

    companion object {
        fun noop(): EscapeAuditStore = object : EscapeAuditStore {
            override val events: Flow<List<EscapeEvent>> = flowOf(emptyList())
            override suspend fun record(event: EscapeEvent) = Unit
            override suspend fun clear() = Unit
        }
    }
}

@Singleton
class EscapeAuditRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : EscapeAuditStore {

    override val events: Flow<List<EscapeEvent>> = dataStore.data.map { prefs ->
        val raw = prefs[KEY_AUDIT_LOG] ?: return@map emptyList()
        runCatching { WakeJson.instance.decodeFromString(EscapeAuditLog.serializer(), raw).events }
            .getOrDefault(emptyList())
    }

    override suspend fun record(event: EscapeEvent) {
        dataStore.edit { prefs ->
            val current = prefs[KEY_AUDIT_LOG]?.let { raw ->
                runCatching { WakeJson.instance.decodeFromString(EscapeAuditLog.serializer(), raw).events }
                    .getOrNull()
            }.orEmpty()
            val updated = (listOf(event) + current.filterNot { it.id == event.id }).take(MAX_EVENTS)
            prefs[KEY_AUDIT_LOG] = WakeJson.instance.encodeToString(EscapeAuditLog.serializer(), EscapeAuditLog(updated))
        }
    }

    override suspend fun clear() {
        dataStore.edit { prefs -> prefs.remove(KEY_AUDIT_LOG) }
    }

    private companion object {
        val KEY_AUDIT_LOG = stringPreferencesKey("escape_audit_log_v1")
        const val MAX_EVENTS = 150
    }
}
