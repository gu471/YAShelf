package de.gu471.yashelf.desktop

import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import de.gu471.yashelf.PairingCode
import kotlin.test.*

class DeviceDiscoveryTest {
    @Test fun questionAndAnswer() { val f = DeviceDiscovery.QUERY; assertFalse(DeviceDiscovery.isResponse(f, f.size), "die eigene Frage"); val a = f.copyOf().also { it[2] = 0x84.toByte() }; assertTrue(DeviceDiscovery.isResponse(a, a.size)); assertFalse(DeviceDiscovery.isResponse(a, 12)); assertEquals(12 + 9 + 5 + 6 + 1 + 4, f.size) }
    @Test fun qrIsReadable() { val t = PairingCode.new("a1".repeat(32)).text; val q = WifiOnComputer.qr(t); val k = 4; val n = (q.size + 8) * k
        val picture = IntArray(n * n) { i -> val x = i % n / k - 4; val y = i / n / k - 4; if (q.getOrNull(y)?.getOrNull(x) == true) 0 else 0xFFFFFF }
        assertEquals(t, QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(n, n, picture)))).text) }
}
