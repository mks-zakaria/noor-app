package com.zakaria.noor

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.lifecycleScope
import com.zakaria.noor.notify.Alarms
import com.zakaria.noor.notify.Ticker
import com.zakaria.noor.ui.LocalApp
import com.zakaria.noor.ui.NoorTheme
import com.zakaria.noor.ui.Root
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as NoorApp
        app.warm()
        setContent {
            val dark = when (app.state.settings.theme) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
            LaunchedEffect(dark) {
                val clear = android.graphics.Color.TRANSPARENT
                val bars = if (dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear)
                enableEdgeToEdge(bars, bars)
            }
            CompositionLocalProvider(
                LocalApp provides app,
                LocalLayoutDirection provides if (app.state.lang == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr,
            ) { NoorTheme(dark) { Root() } }
        }
    }

    override fun onResume() {
        super.onResume()
        val app = application as NoorApp
        app.state.applyCountry(app.state.place?.country ?: "")
        Alarms.reschedule(this)
        Ticker.refresh(this)
        lifecycleScope.launch { Locator.update(app); Ticker.refresh(app) }
    }

    override fun onStop() { super.onStop(); Ticker.refresh(this) }
}
