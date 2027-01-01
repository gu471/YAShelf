package de.gu471.yashelf.desktop

import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import de.gu471.yashelf.Koppelcode
import kotlin.test.*

class GeraetesucheTest {
    @Test fun frageUndAntwort() { val f = Geraetesuche.FRAGE; assertFalse(Geraetesuche.istAntwort(f, f.size), "die eigene Frage"); val a = f.copyOf().also { it[2] = 0x84.toByte() }; assertTrue(Geraetesuche.istAntwort(a, a.size)); assertFalse(Geraetesuche.istAntwort(a, 12)); assertEquals(12 + 9 + 5 + 6 + 1 + 4, f.size) }
    @Test fun qrIstLesbar() { val t = Koppelcode.neu("a1".repeat(32)).text; val q = WlanAmRechner.qr(t); val k = 4; val n = (q.size + 8) * k
        val bild = IntArray(n * n) { i -> val x = i % n / k - 4; val y = i / n / k - 4; if (q.getOrNull(y)?.getOrNull(x) == true) 0 else 0xFFFFFF }
        assertEquals(t, QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(n, n, bild)))).text) }
}
