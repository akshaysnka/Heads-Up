package com.headsup.app.sync

import android.content.Context
import android.webkit.WebSettings
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.headsup.app.App
import com.headsup.app.BuildConfig
import com.headsup.app.BuildHooks
import com.headsup.app.core.SourceId
import com.headsup.app.source.BrightspaceSource
import com.headsup.app.source.CalendarSource
import com.headsup.app.source.Http
import com.headsup.app.source.SessionJar
import com.headsup.app.source.Source
import com.headsup.app.source.TopHatSource
import com.headsup.app.source.fetchSafely
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.TimeUnit

class Syncer(private val app: App) {
    private val lock = Mutex()
    private val busy = MutableStateFlow(false)
    val running: StateFlow<Boolean> = busy

    private fun source(id: SourceId): Source? {
        val ends = BuildHooks.endpoints(app)
        val agent = userAgent(app)
        return when (id) {
            SourceId.UB_LEARNS -> BrightspaceSource(Http(agent, SessionJar(app.secrets, UB_SESSION, ends.ubLearns.host)), ends.ubLearns)
            SourceId.TOP_HAT -> TopHatSource(Http(agent, SessionJar(app.secrets, TOP_HAT_SESSION, ends.topHat.host)), ends.topHat)
            SourceId.CALENDAR -> CalendarSource(Http(agent), { app.secrets.get(CALENDAR_LINK) }, ends.ubLearns.host)
            SourceId.MANUAL -> null
        }
    }

    /** Checks every connected source, side by side. A second caller waits for its own fresh check. */
    suspend fun sync() = lock.withLock {
        busy.value = true
        try {
            coroutineScope {
                for (state in app.db.dao().states().filter { it.connected }) launch {
                    val source = source(state.source) ?: return@launch
                    val submitted = app.db.dao().items(state.source).filter { it.submitted }.mapTo(HashSet()) { it.id }
                    app.engine.apply(state.source, state.connectedAt, source.fetchSafely(BuildHooks.now(), submitted))
                }
            }
        } finally {
            busy.value = false
        }
        app.engine.tick()
    }

    companion object {
        const val UB_SESSION = "ub_session"
        const val TOP_HAT_SESSION = "top_hat_session"
        const val CALENDAR_LINK = "calendar_link"

        /** The phone's own browser name plus this app's, the same one used to sign in. */
        fun userAgent(context: Context): String {
            val browser = runCatching { WebSettings.getDefaultUserAgent(context) }.getOrDefault("Android")
            return "$browser HeadsUp/${BuildConfig.VERSION_NAME}"
        }
    }
}

class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        (applicationContext as App).syncer.sync()
        return Result.success()
    }

    companion object {
        fun schedule(context: Context) = WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "hourly", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<SyncWorker>(1, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build(),
        )
    }
}
