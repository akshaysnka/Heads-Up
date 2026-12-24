package com.headsup.app

import android.app.Application
import com.headsup.app.alert.Engine
import com.headsup.app.alert.Notifier
import com.headsup.app.data.AppDb
import com.headsup.app.data.SecretStore
import com.headsup.app.data.Settings
import com.headsup.app.sync.SyncWorker
import com.headsup.app.sync.Syncer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class App : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val db by lazy { AppDb.open(this) }
    val settings by lazy { Settings(this) }
    val secrets by lazy { SecretStore(this) }
    val notifier by lazy { Notifier(this) }
    val engine by lazy { Engine(this, db, settings, notifier) }
    val syncer by lazy { Syncer(this) }

    override fun onCreate() {
        super.onCreate()
        BuildHooks.start(this)
        SyncWorker.schedule(this)
        scope.launch { engine.tick() }
    }
}
