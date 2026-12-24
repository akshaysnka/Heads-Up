package com.headsup.app.alert

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.headsup.app.App
import kotlinx.coroutines.launch

/** Runs [work] while keeping the broadcast alive. */
internal fun BroadcastReceiver.background(context: Context, work: suspend (App) -> Unit) {
    val app = context.applicationContext as App
    val pending = goAsync()
    app.scope.launch {
        try { work(app) } finally { pending.finish() }
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = background(context) { it.engine.tick() }
}

/** Alarms are lost on restart and app update, and wrong after a clock or time zone change. */
class SystemReceiver : BroadcastReceiver() {
    private val expected = setOf(
        Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
    )
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action in expected) background(context) { it.engine.tick() }
    }
}

class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ids = intent.getStringArrayExtra(IDS)?.toList().orEmpty()
        if (intent.action == DONE && ids.isNotEmpty()) background(context) { it.engine.setDone(ids, true) }
    }

    companion object {
        const val DONE = "com.headsup.app.DONE"
        const val IDS = "ids"
    }
}
