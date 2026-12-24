package com.headsup.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.mutableStateOf
import com.headsup.app.ui.AppTheme
import com.headsup.app.ui.MainModel
import com.headsup.app.ui.MainScreen

class MainActivity : ComponentActivity() {
    private val model: MainModel by viewModels()
    private val requestedTab = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) requestedTab.value = intent.getStringExtra(TAB)
        setContent { AppTheme { MainScreen(model, requestedTab.value) { requestedTab.value = null } } }
    }

    override fun onStart() {
        super.onStart()
        model.syncIfOld()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        requestedTab.value = intent.getStringExtra(TAB)
    }

    companion object {
        const val TAB = "tab"
        const val UPCOMING = "UPCOMING"
        const val UPDATES = "UPDATES"
        const val SETTINGS = "SETTINGS"
    }
}
