package de.gu471.yashelf.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import com.google.zxing.BarcodeFormat
import com.google.zxing.oned.EAN13Writer
import de.gu471.yashelf.*
import de.gu471.yashelf.collection.books.*
import de.gu471.yashelf.ui.*
import java.io.File

/**
 * Frames for the animation in the README: the real scan page with a painted camera image, two new books and one that is already there, then one of them is opened.
 * [data]: folder with invented books. They also serve as the "network", so nothing is requested from outside.
 */
internal fun demo(data: File, target: File) {
    val all = Store(File(data, "local"), File(data, "packages"), "demo").load().items.filter { it.isbn.isNotEmpty() && it.cover.isNotEmpty() }
    val new = all.filter { it.series.isNotEmpty() }.sortedBy { it.added }.let { listOf(it[0], it[3]) }; val known = all.first { it !in new }
    val work = File(target, "work"); work.deleteRecursively(); File(data, "cover").copyRecursively(File(work, "cover"))
    val network = object : DataSource { override fun searchFor(number: String, withPicture: Boolean, withDetails: Boolean, withBlurb: Boolean): DataSource.Found { Thread.sleep(700); val b = all.first { it.isbn == number }
        return DataSource.Found(Item(b.id, b.values.filterKeys { it.key != "read" && it !in setOf(Field.COVER, Field.ADDED, Field.RATING) }), File(data, "cover/${b.cover}").readBytes(), emptyList()) } }
    val store = Store(File(work, "local"), File(work, "packages"), "demo"); store.createEntry(all - new.toSet()); store.markRead("network")
    val source = StoreSource(store, File(work, "cover"), network) { "2026-12-20" }

    val scans = listOf(new[0], new[1], known); var time by mutableStateOf(0f); var tap by mutableStateOf<Offset?>(null)   // seconds
    val colors = scans.map { Color(javax.imageio.ImageIO.read(File(data, "cover/${it.cover}")).getRGB(8, 8)) }
    val codes = scans.map { b -> EAN13Writer().encode(b.isbn, BarcodeFormat.EAN_13, 1, 1).let { m -> List(m.width) { m[it, 0] } } }
    val device = Device(textCamera = { _, _ -> }, scanner = { m, report ->
        Box(m.clipToBounds()) { Canvas(Modifier0) { camera(time, colors, codes) } }
        val i = (time / PER_BOOK).toInt(); val within = time - i * PER_BOOK
        LaunchedEffect(time) { if (i in scans.indices && within in .8f..1.5f) report(scans[i].isbn) }
    })
    val scene = ImageComposeScene(824, 1830, Density(2f)) { AppTheme(false) { Box { CompositionLocalProvider(LocalDevice provides device) { YAShelfApp(source, Page.BatchScanner) }
        tap?.let { p -> Canvas(Modifier0) { drawCircle(Color(0x66888888), 44f, p); drawCircle(Color(0xAA444444), 44f, p, style = androidx.compose.ui.graphics.drawscope.Stroke(4f)) } } } } }
    // In real time, because the scan session measures real time
    val start = System.nanoTime(); val row = Offset(420f, 1150f); val tapAt = scans.size * PER_BOOK + .9f; var pressed = false; var released = false; var n = 0
    while (time < tapAt + 3.2f) {
        time = n / FPS; while (System.nanoTime() - start < n * 1e9 / FPS) Thread.sleep(2)
        if (!pressed && time >= tapAt) { pressed = true; tap = row; scene.sendPointerEvent(PointerEventType.Press, row) }
        if (!released && time >= tapAt + .2f) { released = true; scene.sendPointerEvent(PointerEventType.Release, row) }
        if (time >= tapAt + .4f) tap = null
        File(target, "frame-%03d.png".format(n)).writeBytes(scene.render((time * 1e9).toLong()).encodeToData()!!.bytes); n++
    }
    scene.close(); work.deleteRecursively()
}

private const val FPS = 10f
private const val PER_BOOK = 2.4f
private val Modifier0 = androidx.compose.ui.Modifier.fillMaxSize()

/** A table, and on it the back of a book that is pushed into the image and out again. */
private fun DrawScope.camera(time: Float, colors: List<Color>, codes: List<List<Boolean>>) {
    drawRect(Brush.linearGradient(listOf(Color(0xFF8A6A4B), Color(0xFF5E4630))))
    for (k in 1..6) drawLine(Color(0x22000000), Offset(0f, size.height * k / 6.5f), Offset(size.width, size.height * k / 6.5f + 14f), 3f)
    val i = (time / PER_BOOK).toInt(); if (i !in colors.indices) return
    fun ease(x: Float) = x.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
    val t = time - i * PER_BOOK; val shift = (1 - ease(t / .7f)) * size.width - ease((t - 1.8f) / .6f) * size.width
    val w = size.width * .62f; val x = (size.width - w) / 2 + shift; val y = -size.height * .35f; val h = size.height * 1.25f
    rotate(-3f + i * 2.5f, Offset(x + w / 2, size.height / 2)) {
        drawRoundRect(Color(0x55000000), Offset(x + 10, y + 12), Size(w, h), CornerRadius(8f)); drawRoundRect(colors[i], Offset(x, y), Size(w, h), CornerRadius(8f))
        val ink = if (colors[i].red + colors[i].green + colors[i].blue > 1.6f) Color(0x66000000) else Color(0x88FFFFFF)
        for (k in 0..3) drawRect(ink, Offset(x + w * .1f, size.height * .08f + k * 24f), Size(w * (if (k == 3) .45f else .8f), 8f))
        val bw = w * .56f; val bh = size.height * .36f; val bx = x + (w - bw) / 2; val by = size.height * .42f; drawRect(Color.White, Offset(bx, by), Size(bw, bh))
        val c = codes[i]; val u = bw * .86f / c.size; c.forEachIndexed { k, black -> if (black) drawRect(Color.Black, Offset(bx + bw * .07f + k * u, by + bh * .1f), Size(u + .3f, bh * .8f)) }
    }
}
