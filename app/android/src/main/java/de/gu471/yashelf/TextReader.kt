package de.gu471.yashelf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.util.Log
import androidx.camera.core.ImageProxy
import com.googlecode.tesseract.android.TessBaseAPI
import com.googlecode.tesseract.android.TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE
import java.io.File

/** Reads printed text from camera images, on the device and without network. Use from one thread only. */
internal class TextReader(c: Context) {
    private val api = TessBaseAPI()
    init {
        val language = if (Language.isGerman) "deu" else "eng"; val name = "tessdata/$language.traineddata"; val target = File(c.noBackupFilesDir, name)
        // The library needs a real file. Copy it completely first, then rename; redo after an update.
        val state = File(target.path + "-" + c.packageManager.getPackageInfo(c.packageName, 0).lastUpdateTime)
        if (!target.isFile || !state.exists()) { target.parentFile!!.let { it.deleteRecursively(); it.mkdirs() }; val tmp = File(target.path + ".tmp")
            c.assets.open(name).use { e -> tmp.outputStream().use { e.copyTo(it) } }; check(tmp.renameTo(target)) { "Sprachdaten nicht abgelegt" }; state.createNewFile() }
        if (!api.init(c.noBackupFilesDir.path, language)) { api.recycle(); error("Tesseract startet nicht") }
        api.pageSegMode = TessBaseAPI.PageSegMode.PSM_SPARSE_TEXT
    }
    private var count = 0
    /** Lines from the middle of the image, which is also what the viewfinder shows. */
    fun read(b: ImageProxy): List<String> { val t = System.nanoTime(); val picture = centerCrop(b); val p = PixelImage(IntArray(picture.width * picture.height).also { picture.getPixels(it, 0, picture.width, 0, 0, picture.width, picture.height) }, picture.width, picture.height); picture.recycle()
        val rows = read(p); if (count++ % 10 == 0) Log.i("yashelf", "Text ${p.width}x${p.height}: ${(System.nanoTime() - t) / 1_000_000} ms, ${rows.size} Zeilen"); return rows }
    fun read(p: PixelImage): List<String> { val b = Bitmap.createBitmap(p.argb, p.width, p.height, Bitmap.Config.ARGB_8888); val output = mutableListOf<String>()
        try { api.setImage(b); api.utF8Text; val i = api.resultIterator ?: return output; i.begin()
            do { val z = i.getUTF8Text(RIL_TEXTLINE)?.trim(); if (!z.isNullOrEmpty() && i.confidence(RIL_TEXTLINE) >= 60) output += z } while (i.next(RIL_TEXTLINE)); i.delete()
        } finally { api.clear(); b.recycle() }; return output }
    fun shutdownReader() = api.recycle()

    private fun centerCrop(b: ImageProxy): Bitmap { val g = b.toBitmap(); val d = b.imageInfo.rotationDegrees; val sideways = d % 180 != 0
        // thought of as upright: full width, middle 45 % of the height
        val w = if (sideways) (g.width * .45).toInt() else g.width; val h = if (sideways) g.height else (g.height * .45).toInt()
        return Bitmap.createBitmap(g, (g.width - w) / 2, (g.height - h) / 2, w, h, Matrix().apply { postRotate(d.toFloat()) }, true).also { if (it !== g) g.recycle() } }

    companion object { fun possible(c: Context) = c.assets.list("tessdata").orEmpty().isNotEmpty() }
}
