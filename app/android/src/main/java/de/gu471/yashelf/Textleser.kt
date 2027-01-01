package de.gu471.yashelf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.util.Log
import androidx.camera.core.ImageProxy
import com.googlecode.tesseract.android.TessBaseAPI
import com.googlecode.tesseract.android.TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE
import java.io.File

/** Liest gedruckten Text aus Kamerabildern, auf dem Gerät und ohne Netz. Nur aus einem Faden benutzen. */
internal class Textleser(c: Context) {
    private val api = TessBaseAPI()
    init {
        val sprache = if (Sprache.deutsch) "deu" else "eng"; val name = "tessdata/$sprache.traineddata"; val ziel = File(c.noBackupFilesDir, name)
        // Die Bibliothek braucht eine echte Datei. Erst vollständig kopieren, dann umbenennen; nach einem Update neu.
        val stand = File(ziel.path + "-" + c.packageManager.getPackageInfo(c.packageName, 0).lastUpdateTime)
        if (!ziel.isFile || !stand.exists()) { ziel.parentFile!!.let { it.deleteRecursively(); it.mkdirs() }; val tmp = File(ziel.path + ".tmp")
            c.assets.open(name).use { e -> tmp.outputStream().use { e.copyTo(it) } }; check(tmp.renameTo(ziel)) { "Sprachdaten nicht abgelegt" }; stand.createNewFile() }
        if (!api.init(c.noBackupFilesDir.path, sprache)) { api.recycle(); error("Tesseract startet nicht") }
        api.pageSegMode = TessBaseAPI.PageSegMode.PSM_SPARSE_TEXT
    }
    private var zahl = 0
    /** Zeilen aus der Bildmitte, die auch im Sucher zu sehen ist. */
    fun lesen(b: ImageProxy): List<String> { val t = System.nanoTime(); val bild = mitte(b); val p = Punkte(IntArray(bild.width * bild.height).also { bild.getPixels(it, 0, bild.width, 0, 0, bild.width, bild.height) }, bild.width, bild.height); bild.recycle()
        val zeilen = lesen(p); if (zahl++ % 10 == 0) Log.i("yashelf", "Text ${p.breite}x${p.hoehe}: ${(System.nanoTime() - t) / 1_000_000} ms, ${zeilen.size} Zeilen"); return zeilen }
    fun lesen(p: Punkte): List<String> { val b = Bitmap.createBitmap(p.argb, p.breite, p.hoehe, Bitmap.Config.ARGB_8888); val aus = mutableListOf<String>()
        try { api.setImage(b); api.utF8Text; val i = api.resultIterator ?: return aus; i.begin()
            do { val z = i.getUTF8Text(RIL_TEXTLINE)?.trim(); if (!z.isNullOrEmpty() && i.confidence(RIL_TEXTLINE) >= 60) aus += z } while (i.next(RIL_TEXTLINE)); i.delete()
        } finally { api.clear(); b.recycle() }; return aus }
    fun schliessen() = api.recycle()

    private fun mitte(b: ImageProxy): Bitmap { val g = b.toBitmap(); val d = b.imageInfo.rotationDegrees; val quer = d % 180 != 0
        // aufrecht gedacht: volle Breite, mittlere 45 % der Höhe
        val w = if (quer) (g.width * .45).toInt() else g.width; val h = if (quer) g.height else (g.height * .45).toInt()
        return Bitmap.createBitmap(g, (g.width - w) / 2, (g.height - h) / 2, w, h, Matrix().apply { postRotate(d.toFloat()) }, true).also { if (it !== g) g.recycle() } }

    companion object { fun moeglich(c: Context) = c.assets.list("tessdata").orEmpty().isNotEmpty() }
}
