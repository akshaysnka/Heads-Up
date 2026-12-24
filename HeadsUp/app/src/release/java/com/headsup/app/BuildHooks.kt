package com.headsup.app

import android.content.Context
import com.headsup.app.source.Endpoints

/** The debug build swaps these to test against a fake server and a shifted clock. */
object BuildHooks {
    fun start(context: Context) = Unit
    fun now() = System.currentTimeMillis()
    fun toDeviceTime(at: Long) = at
    fun endpoints(context: Context) = Endpoints.LIVE
}
