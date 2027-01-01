package de.gu471.yashelf.ui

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

internal const val APP_NAME = "YAShelf"

/** Three books on a shelf board. Dimensions as in symbole/yashelf.svg (108 × 108 canvas); change them there and in symbol_vordergrund.xml too. */
private fun DrawScope.books(book: Color, centerCrop: Color) {
    drawRoundRect(book, Offset(26f, 30f), Size(14f, 48f), CornerRadius(2f)); drawRoundRect(centerCrop, Offset(43f, 24f), Size(16f, 54f), CornerRadius(2f))
    drawPath(Path().apply { moveTo(63f, 34f); lineTo(76f, 30f); lineTo(89f, 75f); lineTo(76f, 79f); close() }, book); drawLine(centerCrop, Offset(22f, 82f), Offset(92f, 82f), 4f, StrokeCap.Round)
}

/** Without the white card and in the colors of the UI, so that it is visible in the dark too. */
@Composable internal fun Logo(height: Int) { val f = LocalPalette.current
    Canvas(Modifier.height(height.dp).width((height * 74f / 62f).dp).testTag("logo")) { val m = size.height / 62f; withTransform({ scale(m, m, Offset.Zero); translate(-20f, -23f) }) { books(f.accent, f.text) } } }

/** Logo and name. */
@Composable internal fun TitleParts(modifier: Modifier = Modifier, text: String = APP_NAME, large: Int = 21) = Row(modifier, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Logo(large + 5); Label(text, Modifier.testTag("name"), large, true) }

/** For the window on the computer, with a card as in the menu entry; [book]: the development version is orange. */
class WindowIcon(private val book: Color = LIGHT.accent) : Painter() {
    override val intrinsicSize = Size(256f, 256f)
    override fun DrawScope.onDraw() { val m = size.minDimension / 108f; withTransform({ scale(m, m, Offset.Zero) }) {
        drawRoundRect(Color.White, Offset(4f, 4f), Size(100f, 100f), CornerRadius(22f)); drawRoundRect(Color(0xFF9E9E9E), Offset(4f, 4f), Size(100f, 100f), CornerRadius(22f), Stroke(2f)); books(book, LIGHT.text) } }
}
