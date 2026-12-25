package com.headsup.app.ui

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.headsup.app.App
import com.headsup.app.data.ThemeChoice

/** Digits share one width, so times line up down the list. */
private val Type = Typography().run {
    copy(
        labelLarge = labelLarge.copy(fontFeatureSettings = "tnum"),
        labelMedium = labelMedium.copy(fontFeatureSettings = "tnum"),
        bodySmall = bodySmall.copy(fontFeatureSettings = "tnum"),
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val app = LocalContext.current.applicationContext as App
    val choice by app.settings.theme.collectAsStateWithLifecycle()
    val dark = when (choice) {
        ThemeChoice.SYSTEM -> isSystemInDarkTheme()
        ThemeChoice.LIGHT -> false
        ThemeChoice.DARK -> true
    }
    val colors = if (dark) DarkColors else LightColors
    val activity = LocalActivity.current
    LaunchedEffect(activity, dark) { activity?.match(dark, colors.surface.toArgb()) }
    // The standard springs settle without a bounce, which suits an app that is glanced at.
    MaterialExpressiveTheme(colorScheme = colors, motionScheme = MotionScheme.standard(), typography = Type, content = content)
}

/** Keeps the status bar icons readable and stops the other theme's colour showing at the edges. */
private fun Activity.match(dark: Boolean, background: Int) {
    val bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
    (this as? ComponentActivity)?.enableEdgeToEdge(bars, bars)
    window.isNavigationBarContrastEnforced = false
    window.setBackgroundDrawable(ColorDrawable(background))
}
