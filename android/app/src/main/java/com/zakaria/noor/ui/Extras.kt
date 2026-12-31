package com.zakaria.noor.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object Store {
    const val LINK = "play.google.com/store/apps/details?id=com.zakaria.noor"
    fun open(c: Context) {
        runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.zakaria.noor"))) }
            .onFailure { runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://$LINK"))) } }
    }
}

/** Shown once a day on opening: the running total of adkar. */
@Composable
fun Celebration(count: Int, close: () -> Unit) {
    val scale = remember { Animatable(0.85f) }
    LaunchedEffect(Unit) { scale.animateTo(1f, spring(dampingRatio = 0.7f)) }
    androidx.activity.compose.BackHandler(onBack = close)
    val none = remember { MutableInteractionSource() }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).clickable(none, null, onClick = close), Alignment.Center) {
        Surface(Modifier.padding(24.dp).widthIn(max = 360.dp).graphicsLayer { scaleX = scale.value; scaleY = scale.value }.clickable(none, null) {}, RoundedCornerShape(24.dp), C.card) {
            Column(Modifier.padding(32.dp), Arrangement.spacedBy(20.dp), Alignment.CenterHorizontally) {
                Icon(Icons.Default.AutoAwesome, null, Modifier.size(48.dp), C.accent)
                Text(t("adkar.celebrateTitle"), color = C.text, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text("$count", color = C.primary, fontSize = 64.sp, fontWeight = FontWeight.Bold)
                Small(t("adkar.celebrateSubtitle"), align = TextAlign.Center)
                Button(close, Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp)) { Text(t("adkar.celebrateDismiss"), fontSize = 17.sp) }
            }
        }
    }
}

/** Offered once, after a week of real use. */
@Composable
fun RateCard() {
    val s = state; val context = LocalContext.current; val done = { s.usage = s.usage.copy(rateDone = true) }
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.Star, null, tint = C.accent); Title(t("rate.title"), Modifier.weight(1f))
            IconButton(done) { Icon(Icons.Default.Close, t("rate.dismiss"), Modifier.size(18.dp), C.secondary) }
        }
        Small(t("rate.body"))
        Button({ Store.open(context); done() }, Modifier.fillMaxWidth().padding(top = 10.dp)) { Text(t("rate.action")) }
    }
}
