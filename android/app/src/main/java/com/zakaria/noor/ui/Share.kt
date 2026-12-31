package com.zakaria.noor.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class ShareContent(val arabic: String, val translit: String, val meaning: String, val reference: String) {
    val second get() = meaning.ifEmpty { translit }
    fun plain(footer: String) = listOf(arabic, translit, meaning, if (reference.isEmpty()) "" else "— $reference", "$footer\nhttps://${Store.LINK}").filter { it.isNotEmpty() }.joinToString("\n\n")
}
val LocalShare = staticCompositionLocalOf<(ShareContent) -> Unit> { {} }

@Composable fun ShareButton(content: ShareContent) {
    val share = LocalShare.current
    IconButton({ share(content) }) { Icon(Icons.Default.Share, t("share.title"), Modifier.size(20.dp), C.primary) }
}

/** Fixed colours: the picture must look the same on every phone it reaches. */
class CardStyle(val id: String, val from: Long, val to: Long, val surface: Long, val text: Long, val second: Long, val accent: Long) {
    val backdrop get() = Brush.linearGradient(listOf(Color(from), Color(to)))
    companion object {
        val all = listOf(
            CardStyle("emerald", 0xFF0E7A5F, 0xFF0A4A4E, 0xFFFBFDFC, 0xFF0B1F1A, 0xFF4B6157, 0xFF0E7A5F),
            CardStyle("night", 0xFF102A24, 0xFF04100D, 0xFF0F211C, 0xFFECF4F0, 0xFF9FB3AB, 0xFF34C99A),
            CardStyle("sand", 0xFFC99A3B, 0xFF8A5A2B, 0xFFFDF8EE, 0xFF2A1F10, 0xFF6B573A, 0xFFA97A28),
            CardStyle("ink", 0xFF2B2F31, 0xFF101314, 0xFFF7F7F5, 0xFF14181A, 0xFF5C6467, 0xFF14181A),
        )
    }
}

/** 360 × 450 units, whatever the screen: the density is set from the width it is given. */
@Composable
fun ShareCard(c: ShareContent, s: CardStyle, translation: Boolean, modifier: Modifier = Modifier) = BoxWithConstraints(modifier.fillMaxWidth().aspectRatio(0.8f)) {
    CompositionLocalProvider(LocalDensity provides Density(constraints.maxWidth / 360f, 1f)) {
        val shape = RoundedCornerShape(22.dp)
        Box(Modifier.fillMaxSize().background(s.backdrop).padding(20.dp)) {
            Column(Modifier.fillMaxSize().shadow(14.dp, shape).background(Color(s.surface), shape).border(1.dp, Color(s.accent).copy(alpha = 0.14f), shape).padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                    Box(Modifier.size(14.dp, 1.dp).background(Color(s.accent).copy(alpha = 0.5f)))
                    Text(c.reference.uppercase(), color = Color(s.second), fontSize = 9.sp, letterSpacing = 1.1.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, lineHeight = 12.sp)
                }
                Column(Modifier.weight(1f).padding(vertical = 12.dp), Arrangement.spacedBy(14.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                    val big = when (c.arabic.length) { in 0..49 -> 32; in 50..109 -> 27; in 110..199 -> 22; in 200..339 -> 18; in 340..519 -> 15; else -> 13 }
                    BasicText(c.arabic, Modifier.weight(3f, false), TextStyle(Color(s.text), fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, textDirection = TextDirection.Rtl, lineHeight = 1.9.em),
                        autoSize = TextAutoSize.StepBased(5.sp, big.sp, 0.5.sp))
                    if (translation && c.second.isNotEmpty()) {
                        Box(Modifier.size(34.dp, 1.dp).background(Color(s.accent).copy(alpha = 0.22f)))
                        val small = when (c.second.length) { in 0..119 -> 13f; in 120..259 -> 11.5f; in 260..419 -> 10f; else -> 9f }
                        BasicText(c.second, Modifier.weight(2f, false), TextStyle(Color(s.second), fontFamily = FontFamily.Serif, textAlign = TextAlign.Center, lineHeight = 1.45.em),
                            autoSize = TextAutoSize.StepBased(4.sp, small.sp, 0.5.sp))
                    }
                }
                Row(Modifier.align(Alignment.End), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                    Icon(Icons.Default.NightsStay, null, Modifier.size(14.dp), Color(s.accent))
                    Column {
                        Text("Noor", color = Color(s.text), fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold)
                        Text(Store.LINK, color = Color(s.second), fontSize = 7.sp, lineHeight = 9.sp)
                    }
                }
            }
        }
    }
}

/** Pick a paper, then share. The preview itself becomes the picture. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareSheet(c: ShareContent, close: () -> Unit) {
    val s = state; val context = LocalContext.current; val scope = rememberCoroutineScope(); val layer = rememberGraphicsLayer()
    var translation by remember { mutableStateOf(true) }
    var copied by remember { mutableStateOf(false) }
    val style = CardStyle.all.firstOrNull { it.id == s.settings.shareStyle } ?: CardStyle.all[0]
    val footer = t("share.footer"); val title = t("share.title")
    ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = C.background) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp), Arrangement.spacedBy(16.dp)) {
            Box(Modifier.clip(RoundedCornerShape(18.dp))) {
                ShareCard(c, style, translation, Modifier.drawWithContent { layer.record { this@drawWithContent.drawContent() }; drawLayer(layer) })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                for (o in CardStyle.all) Column(Modifier.clickable { s.settings = s.settings.copy(shareStyle = o.id) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    val on = o.id == style.id
                    Box(Modifier.size(46.dp).background(o.backdrop, RoundedCornerShape(9.dp)).border(2.dp, if (on) C.primary else Color.Transparent, RoundedCornerShape(9.dp)))
                    Text(t("share.style.${o.id}"), color = if (on) C.primary else C.secondary, fontSize = 11.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
                }
            }
            if (c.second.isNotEmpty()) Row(Modifier.fillMaxWidth().clickable { translation = !translation }, verticalAlignment = Alignment.CenterVertically) { Text(t("share.includeTranslation"), Modifier.weight(1f), color = C.text); Switch(translation, null) }
            Button({ scope.launch { sharePicture(context, layer.toImageBitmap().asAndroidBitmap(), c.plain(footer), title) } }, Modifier.fillMaxWidth().height(50.dp)) { Text(t("share.action")) }
            OutlinedButton({ context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Noor", c.plain(footer))); copied = true }, Modifier.fillMaxWidth()) { Text(t(if (copied) "share.copied" else "share.copyText")) }
        }
    }
}

/** Writes the 1080 × 1350 picture to a private folder and lends it to the app the user picks. */
suspend fun writePicture(context: Context, source: Bitmap): File = withContext(Dispatchers.IO) {
    val soft = if (source.config == Bitmap.Config.HARDWARE) source.copy(Bitmap.Config.ARGB_8888, false) else source
    val file = File(context.cacheDir, "share").apply { mkdirs() }.resolve("noor.png")
    file.outputStream().use { Bitmap.createScaledBitmap(soft, 1080, 1350, true).compress(Bitmap.CompressFormat.PNG, 100, it) }
    file
}
private suspend fun sharePicture(context: Context, source: Bitmap, text: String, title: String) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.share", writePicture(context, source))
    val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_TEXT, text).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(null, uri)
    context.startActivity(Intent.createChooser(send, title))
}
