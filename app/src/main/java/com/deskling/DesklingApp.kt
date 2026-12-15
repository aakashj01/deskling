package com.deskling

import android.app.Application
import android.content.Context
import com.deskling.core.PetEngine
import com.deskling.core.PetEvent
import com.deskling.core.PetResult
import com.deskling.data.CalendarRepo
import com.deskling.diag.CloseLog
import com.deskling.data.Stores
import com.deskling.data.WeatherRepo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import java.time.Instant
import java.time.ZoneId

class DesklingApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val stores by lazy { Stores(this, scope) }
    val weather by lazy { WeatherRepo(stores) }
    val calendar by lazy { CalendarRepo(this, stores) }

    override fun onCreate() {
        super.onCreate()
        CloseLog.install(this)
        CloseLog.startMemorySampling(this, scope)
    }

    private val _petResults = MutableSharedFlow<PetResult>(extraBufferCapacity = 16)
    /** Every game event result, so the UI can celebrate level-ups, badges and coins. */
    val petResults: SharedFlow<PetResult> = _petResults

    suspend fun petEvent(event: PetEvent): PetResult? {
        if (!stores.pet.value.adopted) return null
        var result: PetResult? = null
        stores.pet.update { s ->
            PetEngine.apply(s, event, Instant.now(), ZoneId.systemDefault()).also { result = it }.state
        }
        result?.let { _petResults.tryEmit(it) }
        return result
    }
}

val Context.desk: DesklingApp get() = applicationContext as DesklingApp
