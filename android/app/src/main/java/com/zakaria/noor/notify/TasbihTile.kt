package com.zakaria.noor.notify

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.zakaria.noor.NoorApp
import com.zakaria.noor.data.rolled
import com.zakaria.noor.data.tapped
import java.time.LocalDate

/** Counts one dhikr from Quick Settings, without opening the app. */
class TasbihTile : TileService() {
    private val app get() = application as NoorApp
    override fun onStartListening() = draw()
    override fun onClick() { app.state.tasbih = app.state.tasbih.tapped(LocalDate.now().toString()); draw(); Ticker.refresh(app) }
    private fun draw() {
        val tile = qsTile ?: return; val n = app.state.tasbih.rolled(LocalDate.now().toString()).count; val name = app.content.t("tasbih.title", app.state.lang)
        tile.state = Tile.STATE_ACTIVE
        if (Build.VERSION.SDK_INT >= 29) { tile.label = name; tile.subtitle = "$n" } else tile.label = "$name $n"
        tile.updateTile()
    }
}
