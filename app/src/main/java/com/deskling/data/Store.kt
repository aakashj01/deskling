package com.deskling.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.deskling.core.Alarm
import com.deskling.core.CalEvent
import com.deskling.core.Countdown
import com.deskling.core.DeskJson
import com.deskling.core.FocusEntry
import com.deskling.core.PetState
import com.deskling.core.WeatherSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.nullable

private val Context.deskStore: DataStore<Preferences> by preferencesDataStore(name = "deskling")

/** One JSON document stored under one key, exposed as a hot StateFlow. */
class JsonDoc<T>(
    private val store: DataStore<Preferences>,
    name: String,
    private val serializer: KSerializer<T>,
    private val default: T,
    scope: CoroutineScope,
) {
    private val key = stringPreferencesKey(name)

    private fun decode(raw: String?): T =
        raw?.let { runCatching { DeskJson.decodeFromString(serializer, it) }.getOrNull() } ?: default

    // Read once synchronously so the first frame already has real data (small docs only).
    private val initial: T = runBlocking { decode(store.data.first()[key]) }

    val flow: StateFlow<T> = store.data.map { decode(it[key]) }.stateIn(scope, SharingStarted.Eagerly, initial)

    val value: T get() = flow.value

    suspend fun update(transform: (T) -> T): T {
        var result = default
        store.edit { prefs ->
            val next = transform(decode(prefs[key]))
            result = next
            prefs[key] = DeskJson.encodeToString(serializer, next)
        }
        return result
    }
}

class Stores(context: Context, scope: CoroutineScope) {
    private val ds = context.applicationContext.deskStore
    val settings = JsonDoc(ds, "settings", Settings.serializer(), Settings(), scope)
    val alarms = JsonDoc(ds, "alarms", ListSerializer(Alarm.serializer()), emptyList(), scope)
    val snooze = JsonDoc(ds, "snooze", SnoozeState.serializer().nullable, null, scope)
    val pet = JsonDoc(ds, "pet", PetState.serializer(), PetState(), scope)
    val focusLog = JsonDoc(ds, "focus_log", ListSerializer(FocusEntry.serializer()), emptyList(), scope)
    val focusTimer = JsonDoc(ds, "focus_timer", FocusTimerState.serializer(), FocusTimerState(), scope)
    val countdowns = JsonDoc(ds, "countdowns", ListSerializer(Countdown.serializer()), emptyList(), scope)
    val note = JsonDoc(ds, "note", StickyNote.serializer(), StickyNote(), scope)
    val weather = JsonDoc(ds, "weather", WeatherSnapshot.serializer().nullable, null, scope)
    val events = JsonDoc(ds, "events", ListSerializer(CalEvent.serializer()), emptyList(), scope)
}
