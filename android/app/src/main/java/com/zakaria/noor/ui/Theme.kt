package com.zakaria.noor.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zakaria.noor.NoorApp
import com.zakaria.noor.data.AppState
import com.zakaria.noor.data.Content

/** Deep emerald with a warm gold accent; the same colours as the iOS app. */
class Colors(
    val text: Color, val secondary: Color, val background: Color, val selected: Color, val card: Color, val border: Color,
    val primary: Color, val primarySoft: Color, val accent: Color, val accentSoft: Color, val danger: Color,
)
private val light = Colors(Color(0xFF0B1F1A), Color(0xFF4B6157), Color(0xFFF7FAF8), Color(0xFFE3F0EA), Color.White, Color(0xFFE2EAE6),
    Color(0xFF0E7A5F), Color(0xFFD7EFE6), Color(0xFFC99A3B), Color(0xFFF6ECD4), Color(0xFFC0392B))
private val dark = Colors(Color(0xFFECF4F0), Color(0xFF9FB3AB), Color(0xFF0A1512), Color(0xFF173029), Color(0xFF10211C), Color(0xFF1F3A32),
    Color(0xFF34C99A), Color(0xFF13352C), Color(0xFFE0B85F), Color(0xFF2B2516), Color(0xFFE57368))

val LocalColors = staticCompositionLocalOf { light }
val LocalApp = staticCompositionLocalOf<NoorApp> { error("no app") }
val C: Colors @Composable @ReadOnlyComposable get() = LocalColors.current
val state: AppState @Composable @ReadOnlyComposable get() = LocalApp.current.state
val content: Content @Composable @ReadOnlyComposable get() = LocalApp.current.content

/** The interface text for [key] in the user's language. iOS placeholders (%@) become Java ones. */
@Composable fun t(key: String, vararg args: Any): String {
    val s = content.t(key, state.lang)
    return if (args.isEmpty()) s else s.replace("%@", "%s").format(*args)
}

@Composable
fun NoorTheme(isDark: Boolean, body: @Composable () -> Unit) {
    val c = if (isDark) dark else light
    val base = if (isDark) darkColorScheme() else lightColorScheme()
    CompositionLocalProvider(LocalColors provides c) {
        MaterialTheme(base.copy(
            primary = c.primary, onPrimary = if (isDark) Color(0xFF06231A) else Color.White, primaryContainer = c.primarySoft, onPrimaryContainer = c.text,
            secondaryContainer = c.primarySoft, onSecondaryContainer = c.primary, background = c.background, onBackground = c.text,
            surface = c.background, onSurface = c.text, onSurfaceVariant = c.secondary, surfaceContainer = c.card, surfaceContainerHigh = c.card,
            surfaceContainerHighest = c.selected, surfaceContainerLow = c.card, outline = c.border, outlineVariant = c.border, error = c.danger,
        ), content = body)
    }
}

private val panelShape = RoundedCornerShape(16.dp)

@Composable
fun Panel(modifier: Modifier = Modifier, padding: Dp = 16.dp, onClick: (() -> Unit)? = null, body: @Composable ColumnScope.() -> Unit) {
    // Every list is made of these: plain modifiers cost less than a Material Surface.
    Column(modifier.fillMaxWidth().clip(panelShape).background(C.card).border(1.dp, C.border, panelShape)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(padding)) {
        CompositionLocalProvider(LocalContentColor provides C.text) { body() }
    }
}

@Composable fun Title(text: String, modifier: Modifier = Modifier, color: Color = C.text) =
    Text(text, modifier, color = color, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
@Composable fun Small(text: String, modifier: Modifier = Modifier, color: Color = C.secondary, align: TextAlign? = null) =
    Text(text, modifier, color = color, fontSize = 13.sp, lineHeight = 18.sp, textAlign = align)

/** Small green square behind an icon, as in the iOS lists. */
@Composable fun Bubble(icon: androidx.compose.ui.graphics.vector.ImageVector) =
    Box(Modifier.size(42.dp).background(C.primarySoft, RoundedCornerShape(10.dp)), Alignment.Center) { Icon(icon, null, Modifier.size(22.dp), C.primary) }
@Composable fun Chevron() = Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(20.dp), C.secondary)
@Composable fun SectionTitle(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector? = null) =
    Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        if (icon != null) Icon(icon, null, Modifier.size(18.dp), C.accent)
        Text(text, color = C.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }

/** One row of a rounded group, like an iOS inset list: corners on the ends, hairlines between. */
@Composable fun GroupRow(first: Boolean, last: Boolean, onClick: () -> Unit, body: @Composable RowScope.() -> Unit) {
    val r = 16.dp; val zero = 0.dp
    val shape = RoundedCornerShape(if (first) r else zero, if (first) r else zero, if (last) r else zero, if (last) r else zero)
    Column(Modifier.fillMaxWidth().clip(shape).background(C.card).clickable(onClick = onClick)) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically, body)
        if (!last) HorizontalDivider(Modifier.padding(start = 70.dp, end = 16.dp), color = C.border)
    }
}

/** An iOS form section: heading above, explanation below. */
@Composable fun Section(header: String? = null, footer: String? = null, body: @Composable ColumnScope.() -> Unit) = Column {
    if (header != null) Text(header, Modifier.padding(start = 16.dp, bottom = 6.dp), C.secondary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    Panel(body = body)
    if (footer != null) Small(footer, Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp))
}

/** Arabic always reads right to left and gets room for its vowel marks, whatever the interface language. */
@Composable fun Arabic(text: String, modifier: Modifier = Modifier, size: Float = 22f, color: Color = C.text, weight: FontWeight = FontWeight.Normal, align: TextAlign = TextAlign.Start) =
    Text(text, modifier, style = TextStyle(color = color, fontSize = size.sp, lineHeight = (size * 1.9f).sp, fontWeight = weight, textAlign = align, textDirection = TextDirection.Rtl))
