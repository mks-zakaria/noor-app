package com.zakaria.noor

import android.app.Application
import com.zakaria.noor.data.AppState
import com.zakaria.noor.data.Content

class NoorApp : Application() {
    /** Set first, in onCreate: it loads the ministry tables that every prayer time (screen, alarm, widget) depends on. */
    lateinit var content: Content
        private set
    val state by lazy { AppState(this) }

    override fun onCreate() { super.onCreate(); content = Content(assets) }
    /** Called when a screen opens, not for alarms and widgets. */
    fun warm() { val lang = state.lang; Thread { content.warm(lang); content.hisn.forEach { com.zakaria.noor.ui.symbol(it.icon) } }.apply { priority = Thread.MIN_PRIORITY + 1 }.start() }
}
