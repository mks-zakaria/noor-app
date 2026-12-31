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
}
