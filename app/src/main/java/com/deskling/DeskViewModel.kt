package com.deskling

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.deskling.alarm.AlarmScheduler
import com.deskling.core.Alarm
import com.deskling.core.Countdown
import com.deskling.core.FocusEntry
import com.deskling.core.FocusMath
import com.deskling.core.FocusPhase
import com.deskling.core.PetEngine
import com.deskling.core.PetEvent
import com.deskling.core.Place
import com.deskling.core.Slot
import com.deskling.core.Species
import com.deskling.data.FocusTimerState
import com.deskling.data.Settings
import com.deskling.data.StickyNote
import com.deskling.focus.Soundscape
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class DeskViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as DesklingApp
    val stores = app.stores
    val petResults = app.petResults
    val soundscape = Soundscape()

    var weatherStatus by mutableStateOf<String?>(null)
        private set
    var calendarStatus by mutableStateOf<String?>(null)
    /** Link index → why it couldn't be read, from the last refresh. */
    var calendarLinkProblems by mutableStateOf<Map<Int, String>>(emptyMap())
        private set
    var soundPreview by mutableStateOf(false)
        private set

    init {
        AlarmScheduler.rescheduleAll(app)
        viewModelScope.launch {
            stores.settings.flow.map { it.place to it.fahrenheit }.distinctUntilChanged().collectLatest { (place, f) ->
                if (place == null) return@collectLatest
                while (true) {
                    val r = app.weather.refresh(place, f)
                    weatherStatus = r.exceptionOrNull()?.let { "Weather offline" }
                    delay(if (r.isSuccess) 15 * 60_000L else 2 * 60_000L)
                }
            }
        }
        viewModelScope.launch {
            stores.settings.flow.map { Triple(it.useDeviceCalendar, it.icsLinks, it.hiddenCalendarIds) }.distinctUntilChanged().collectLatest {
                while (true) {
                    refreshCalendarNow()
                    delay(20 * 60_000L)
                }
            }
        }
        viewModelScope.launch {
            while (true) {
                val t = stores.focusTimer.value
                if (t.running && System.currentTimeMillis() >= t.endsAt) completePhase()
                delay(400)
            }
        }
        viewModelScope.launch {
            while (true) {
                stores.pet.update { PetEngine.decay(it, Instant.now()) }
                delay(10 * 60_000L)
            }
        }
    }

    suspend fun refreshCalendarNow() {
        val s = stores.settings.value
        if (!s.useDeviceCalendar && s.icsLinks.isEmpty()) { stores.events.update { emptyList() }; return }
        val r = app.calendar.refresh(s)
        calendarStatus = r.exceptionOrNull()?.let { "Calendar offline" }
        calendarLinkProblems = app.calendar.problems.associate { it.index to it.message }
    }

    fun refreshCalendar() { viewModelScope.launch { refreshCalendarNow() } }

    // ---------------------------------------------------------------- settings
    fun updateSettings(f: (Settings) -> Settings) { viewModelScope.launch { stores.settings.update(f) } }
    suspend fun searchPlaces(q: String) = app.weather.search(q)
    fun setPlace(p: Place?) = updateSettings { it.copy(place = p) }

    // ---------------------------------------------------------------- alarms
    fun saveAlarm(a: Alarm) {
        viewModelScope.launch {
            stores.alarms.update { list -> if (list.any { it.id == a.id }) list.map { if (it.id == a.id) a else it } else list + a }
            AlarmScheduler.rescheduleAll(app)
        }
    }
    fun deleteAlarm(id: Int) {
        viewModelScope.launch {
            stores.alarms.update { list -> list.filterNot { it.id == id } }
            stores.snooze.update { s -> if (s?.alarmId == id) null else s }
            AlarmScheduler.rescheduleAll(app)
        }
    }
    fun cancelSnooze() { viewModelScope.launch { stores.snooze.update { null }; AlarmScheduler.rescheduleAll(app) } }
    fun newAlarmId(): Int = (stores.alarms.value.maxOfOrNull { it.id } ?: 0) + 1

    // ---------------------------------------------------------------- countdowns & note
    fun addCountdown(title: String, date: LocalDate, yearly: Boolean) {
        viewModelScope.launch { stores.countdowns.update { it + Countdown(System.currentTimeMillis(), title.trim(), date.toString(), yearly) } }
    }
    fun deleteCountdown(id: Long) { viewModelScope.launch { stores.countdowns.update { l -> l.filterNot { it.id == id } } } }
    fun saveNote(n: StickyNote) { viewModelScope.launch { stores.note.update { n.copy(updatedAt = System.currentTimeMillis()) } } }

    // ---------------------------------------------------------------- focus
    private fun phaseMs(phase: FocusPhase, s: Settings = stores.settings.value): Long = 60_000L * when (phase) {
        FocusPhase.FOCUS -> s.focusMinutes
        FocusPhase.SHORT_BREAK -> s.shortBreakMinutes
        FocusPhase.LONG_BREAK -> s.longBreakMinutes
    }

    private fun today() = LocalDate.now().toString()

    fun focusStart() {
        viewModelScope.launch {
            val t = stores.focusTimer.update { t ->
                val fresh = if (t.completedDate != today()) t.copy(completedToday = 0, completedDate = today()) else t
                val remaining = if (fresh.remainingMs <= 0) phaseMs(fresh.phase) else fresh.remainingMs
                fresh.copy(running = true, endsAt = System.currentTimeMillis() + remaining, remainingMs = remaining)
            }
            if (t.phase == FocusPhase.FOCUS) startSound()
        }
    }

    fun focusPause() {
        viewModelScope.launch {
            stores.focusTimer.update { t -> if (!t.running) t else t.copy(running = false, remainingMs = (t.endsAt - System.currentTimeMillis()).coerceAtLeast(0)) }
            if (!soundPreview) soundscape.stop()
        }
    }

    fun focusReset() {
        viewModelScope.launch {
            val ms = phaseMs(FocusPhase.FOCUS)
            stores.focusTimer.update { it.copy(phase = FocusPhase.FOCUS, running = false, remainingMs = ms, phaseTotalMs = ms) }
            if (!soundPreview) soundscape.stop()
        }
    }

    fun focusSkip() { viewModelScope.launch { advance(rewarded = false) } }

    /** Keeps an idle (not started) timer in step with the chosen lengths. */
    fun syncIdleTimer() {
        viewModelScope.launch {
            stores.focusTimer.update { t ->
                val ms = phaseMs(t.phase)
                if (!t.running && t.remainingMs == t.phaseTotalMs && ms != t.phaseTotalMs) t.copy(remainingMs = ms, phaseTotalMs = ms) else t
            }
        }
    }

    private suspend fun completePhase() = advance(rewarded = true)

    private suspend fun advance(rewarded: Boolean) {
        val before = stores.focusTimer.value
        var count = if (before.completedDate == today()) before.completedToday else 0
        if (before.phase == FocusPhase.FOCUS && rewarded) {
            val minutes = (before.phaseTotalMs / 60_000L).toInt()
            stores.focusLog.update { (it + FocusEntry(System.currentTimeMillis(), minutes)).takeLast(2000) }
            count++
            app.petEvent(PetEvent.FocusCompleted(minutes))
        }
        if (rewarded) soundscape.chime()
        val next = FocusMath.nextPhase(before.phase, count)
        val ms = phaseMs(next)
        // Breaks start on their own; the next focus waits for you.
        val autoStart = next != FocusPhase.FOCUS && rewarded
        stores.focusTimer.update {
            FocusTimerState(next, autoStart, if (autoStart) System.currentTimeMillis() + ms else 0, ms, ms, count, today())
        }
        if (next != FocusPhase.FOCUS && !soundPreview) soundscape.stop()
    }

    private fun startSound() {
        val s = stores.settings.value
        if (s.focusSound != "none") soundscape.play(s.focusSound, s.soundVolume)
    }

    fun toggleSoundPreview() {
        soundPreview = !soundPreview
        if (soundPreview) {
            val s = stores.settings.value
            soundscape.play(if (s.focusSound == "none") "rain" else s.focusSound, s.soundVolume)
        } else if (!(stores.focusTimer.value.running && stores.focusTimer.value.phase == FocusPhase.FOCUS)) soundscape.stop()
    }

    fun setSound(kind: String, volume: Float) {
        updateSettings { it.copy(focusSound = kind, soundVolume = volume) }
        val playing = soundPreview || (stores.focusTimer.value.running && stores.focusTimer.value.phase == FocusPhase.FOCUS)
        if (kind == "none") { soundscape.stop(); soundPreview = false }
        else if (playing) { soundscape.stop(); soundscape.play(kind, volume) }
        soundscape.volume = volume
    }

    fun focusSessionsToday(): Int = FocusMath.sessionsOn(stores.focusLog.value, LocalDate.now(), ZoneId.systemDefault())

    // ---------------------------------------------------------------- pet
    fun adopt(species: Species, name: String) {
        viewModelScope.launch { stores.pet.update { PetEngine.adopt(species, name, Instant.now()) } }
    }
    fun petEvent(e: PetEvent) { viewModelScope.launch { app.petEvent(e) } }

    /** Returns a refusal message, or null when bought. */
    suspend fun buy(itemId: String): String? {
        var msg: String? = null
        stores.pet.update { s ->
            when (val r = PetEngine.buy(s, itemId)) {
                is PetEngine.ShopResult.Ok -> r.state
                is PetEngine.ShopResult.Refused -> { msg = r.reason; s }
            }
        }
        return msg
    }
    fun equip(itemId: String) { viewModelScope.launch { stores.pet.update { PetEngine.equip(it, itemId) } } }
    fun unequip(slot: Slot) { viewModelScope.launch { stores.pet.update { PetEngine.unequip(it, slot) } } }
    fun changePet(species: Species, name: String) {
        viewModelScope.launch { stores.pet.update { PetEngine.changePet(it, species, name, Instant.now()) } }
    }
    fun renamePet(name: String) { viewModelScope.launch { stores.pet.update { it.copy(name = name.trim().ifBlank { it.name }) } } }

    override fun onCleared() {
        soundscape.stop()
        super.onCleared()
    }
}
