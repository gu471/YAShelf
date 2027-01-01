package de.gu471.yashelf.oberflaeche

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.decodeToImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class Farben(val grund: Color, val flaeche: Color, val text: Color, val leise: Color, val linie: Color, val akzent: Color, val aufAkzent: Color)
val HELL = Farben(Color(0xFFF7F5F1), Color.White, Color(0xFF1F2328), Color(0xFF5E6670), Color(0xFFDAD6CE), Color(0xFF1F5F8B), Color.White)
val DUNKEL = Farben(Color(0xFF16181B), Color(0xFF202327), Color(0xFFECEAE6), Color(0xFFA5ACB4), Color(0xFF3A3F45), Color(0xFF8CC4EC), Color(0xFF10202C))
val LocalFarben = staticCompositionLocalOf { HELL }

@Composable fun Thema(dunkel: Boolean = isSystemInDarkTheme(), inhalt: @Composable () -> Unit) =
    CompositionLocalProvider(LocalFarben provides if (dunkel) DUNKEL else HELL) { key(Sprachwahl.stand) { inhalt() } }

@Composable fun Schrift(text: String, modifier: Modifier = Modifier, gross: Int = 15, fett: Boolean = false, farbe: Color = LocalFarben.current.text, zeilen: Int = Int.MAX_VALUE) =
    BasicText(text, modifier, TextStyle(color = farbe, fontSize = gross.sp, lineHeight = (gross * 1.4).sp, fontWeight = if (fett) FontWeight.SemiBold else FontWeight.Normal),
        maxLines = zeilen, overflow = TextOverflow.Ellipsis)

/** Antippbares Schild: Filter, Genre, Tag, Autor, Reihe. */
@Composable fun Schild(text: String, an: Boolean = false, kennung: String = text, klick: () -> Unit) {
    val f = LocalFarben.current; val form = RoundedCornerShape(16.dp)
    Box(Modifier.testTag(kennung).clip(form).background(if (an) f.akzent else f.flaeche).border(1.dp, if (an) f.akzent else f.linie, form)
        .clickable(onClick = klick).padding(horizontal = 12.dp, vertical = 6.dp)) { Schrift(text, gross = 14, farbe = if (an) f.aufAkzent else f.text, zeilen = 1) }
}

@Composable fun Eingabezeile(wert: String, platzhalter: String, kennung: String, modifier: Modifier = Modifier, mehrzeilig: Boolean = false, aendern: (String) -> Unit) {
    val f = LocalFarben.current; val form = RoundedCornerShape(8.dp)
    BasicTextField(wert, aendern, modifier.testTag(kennung), singleLine = !mehrzeilig, textStyle = TextStyle(color = f.text, fontSize = 16.sp), cursorBrush = SolidColor(f.akzent),
        decorationBox = { feld -> Box(Modifier.background(f.flaeche, form).border(1.dp, f.linie, form).padding(12.dp, 10.dp), Alignment.CenterStart) {
            if (wert.isEmpty()) Schrift(platzhalter, gross = 16, farbe = f.leise, zeilen = 1); feld() } })
}

@Composable fun Linie() = Box(Modifier.fillMaxWidth().height(1.dp).background(LocalFarben.current.linie))

/** Zuletzt gezeigte Cover, damit beim Scrollen nicht jedes Mal neu gelesen wird (Dateinamen sind eindeutig je Bild). */
private const val BILDER_MAX = 80
private val bilder = LinkedHashMap<String, ImageBitmap>()
val LocalBilder = staticCompositionLocalOf<suspend (String) -> ByteArray?> { { null } }

/** Cover oder leere Fläche mit dem Anfangsbuchstaben. */
@Composable fun Cover(datei: String, titel: String, breite: Dp, modifier: Modifier = Modifier) {
    val laden = LocalBilder.current; val f = LocalFarben.current
    val bild by produceState(bilder[datei], datei) {
        value = bilder[datei]
        if (value == null && datei.isNotEmpty()) value = laden(datei)?.let { d -> runCatching { d.decodeToImageBitmap() }.getOrNull() }?.also { b ->
            bilder[datei] = b; if (bilder.size > BILDER_MAX) bilder.remove(bilder.keys.first()) }
    }
    val form = RoundedCornerShape(3.dp)
    Box(modifier.width(breite).height(breite * 1.5f).clip(form).background(f.linie), Alignment.Center) {
        val b = bild
        if (b != null) Image(b, "Cover: $titel", Modifier.fillMaxSize(), contentScale = ContentScale.Fit, filterQuality = FilterQuality.Medium)
        else Schrift(titel.take(1), gross = (breite.value / 2.6f).toInt(), farbe = f.leise)
    }
}
