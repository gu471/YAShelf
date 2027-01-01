package de.gu471.yashelf.oberflaeche

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

internal const val APPNAME = "YAShelf"

/** Drei Bücher auf einem Brett. Maße wie in symbole/yashelf.svg (Feld 108 × 108); dort und in symbol_vordergrund.xml mit ändern. */
private fun DrawScope.buecher(buch: Color, mitte: Color) {
    drawRoundRect(buch, Offset(26f, 30f), Size(14f, 48f), CornerRadius(2f)); drawRoundRect(mitte, Offset(43f, 24f), Size(16f, 54f), CornerRadius(2f))
    drawPath(Path().apply { moveTo(63f, 34f); lineTo(76f, 30f); lineTo(89f, 75f); lineTo(76f, 79f); close() }, buch); drawLine(mitte, Offset(22f, 82f), Offset(92f, 82f), 4f, StrokeCap.Round)
}

/** Ohne weiße Karte und in den Farben der Oberfläche, damit es auch im Dunkeln zu sehen ist. */
@Composable internal fun Logo(hoehe: Int) { val f = LocalFarben.current
    Canvas(Modifier.height(hoehe.dp).width((hoehe * 74f / 62f).dp).testTag("logo")) { val m = size.height / 62f; withTransform({ scale(m, m, Offset.Zero); translate(-20f, -23f) }) { buecher(f.akzent, f.text) } } }

/** Logo und Name. */
@Composable internal fun Titel(modifier: Modifier = Modifier, text: String = APPNAME, gross: Int = 21) = Row(modifier, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Logo(gross + 5); Schrift(text, Modifier.testTag("name"), gross, true) }

/** Für das Fenster am Rechner, mit Karte wie im Menüeintrag; [buch]: die Entwicklungsfassung ist orange. */
class Fenstersymbol(private val buch: Color = HELL.akzent) : Painter() {
    override val intrinsicSize = Size(256f, 256f)
    override fun DrawScope.onDraw() { val m = size.minDimension / 108f; withTransform({ scale(m, m, Offset.Zero) }) {
        drawRoundRect(Color.White, Offset(4f, 4f), Size(100f, 100f), CornerRadius(22f)); drawRoundRect(Color(0xFF9E9E9E), Offset(4f, 4f), Size(100f, 100f), CornerRadius(22f), Stroke(2f)); buecher(buch, HELL.text) } }
}
