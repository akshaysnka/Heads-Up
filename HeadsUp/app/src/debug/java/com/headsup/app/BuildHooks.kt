package com.headsup.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.headsup.app.alert.background
import com.headsup.app.core.SourceId
import com.headsup.app.source.Endpoints
import com.headsup.app.sync.Syncer
import okhttp3.HttpUrl.Companion.toHttpUrl

object BuildHooks {
    @Volatile private var shift = 0L
    private fun prefs(c: Context) = c.getSharedPreferences("debug", Context.MODE_PRIVATE)

    fun start(context: Context) { shift = prefs(context).getLong("shift", 0) }
    fun now() = System.currentTimeMillis() + shift
    fun toDeviceTime(at: Long) = at - shift
    fun setShift(context: Context, ms: Long) { shift = ms; prefs(context).edit().putLong("shift", ms).commit() }

    fun endpoints(context: Context): Endpoints {
        val base = prefs(context).getString("server", null) ?: return Endpoints.LIVE
        return Endpoints(base.toHttpUrl(), base.toHttpUrl())
    }
    fun setServer(context: Context, url: String?) { prefs(context).edit().putString("server", url).commit() }
}

/** Test controls, driven by `adb shell am broadcast`. Exists only in the debug build. */
class DebugReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = background(context) { app ->
        intent.getStringExtra("server")?.let { BuildHooks.setServer(app, it.ifEmpty { null }) }
        if (intent.hasExtra("now")) BuildHooks.setShift(app, intent.getLongExtra("now", 0) - System.currentTimeMillis())
        if (intent.getBooleanExtra("realtime", false)) BuildHooks.setShift(app, 0)
        intent.getStringExtra("connect")?.split(",")?.map { SourceId.valueOf(it) }?.forEach {
            when (it) {
                SourceId.UB_LEARNS -> app.secrets.set(Syncer.UB_SESSION, "session=ub")
                SourceId.TOP_HAT -> app.secrets.set(Syncer.TOP_HAT_SESSION, "session=th")
                SourceId.CALENDAR -> app.secrets.set(Syncer.CALENDAR_LINK, "${BuildHooks.endpoints(app).ubLearns}feed.ics?token=t")
                SourceId.MANUAL -> Unit
            }
            app.engine.connect(it)
        }
        if (intent.getBooleanExtra("sync", false)) app.syncer.sync() else app.engine.tick()
    }
}
