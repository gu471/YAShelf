package de.gu471.yashelf.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder
import de.gu471.yashelf.*
import de.gu471.yashelf.ui.WifiSync
import kotlinx.coroutines.*
import java.io.File
import java.net.*

/**
 * Looks for the phone on the local network with an mDNS query for [Wifi.SERVICE]. Queries are sent and listened for on the mDNS port itself: common firewalls let
 * its replies to everyone through, but not replies addressed only to us. Who really answers is only decided by the credentials at call time.
 */
object DeviceDiscovery {
    private val GROUP = InetSocketAddress(InetAddress.getByName("224.0.0.251"), 5353)
    private val SERVICE_NAME = Wifi.SERVICE.substringBefore('.')
    internal val QUERY = byteArrayOf(0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0) + "${Wifi.SERVICE}.local".split('.').fold(ByteArray(0)) { a, t -> a + t.length.toByte() + t.encodeToByteArray() } + byteArrayOf(0, 0, 12, 0, 1)
    internal fun isResponse(d: ByteArray, n: Int) = n > 12 && d[2].toInt() and 0x80 != 0 && SERVICE_NAME in String(d, 0, n, Charsets.ISO_8859_1)

    /** Calls [onFound] once per address until it returns true or [duration] ms have passed. */
    fun locate(duration: Long, onFound: (String) -> Boolean): Boolean {
        val networks = NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback && it.supportsMulticast() && it.inetAddresses.toList().any { a -> a is Inet4Address } }
        MulticastSocket(null as SocketAddress?).use { s -> s.reuseAddress = true; s.bind(InetSocketAddress(5353)); s.timeToLive = 255; s.soTimeout = 250
            val joined = networks.filter { n -> runCatching { s.joinGroup(GROUP, n) }.onFailure { System.err.println("[wlan] ${n.name}: $it") }.isSuccess }
            val start = System.nanoTime(); var asked = 0; val alreadySet = mutableSetOf<String>(); val bufferData = ByteArray(9000); fun ms() = (System.nanoTime() - start) / 1_000_000
            while (ms() < duration) {
                if (ms() >= asked * 1000L) { asked++; for (n in joined) runCatching { s.networkInterface = n; s.send(DatagramPacket(QUERY, QUERY.size, GROUP)) }.onFailure { System.err.println("[wlan] ${n.name}: $it") } }
                val p = DatagramPacket(bufferData, bufferData.size); try { s.receive(p) } catch (e: SocketTimeoutException) { continue }
                val from = p.address as? Inet4Address ?: continue
                if (isResponse(bufferData, p.length) && alreadySet.add(from.hostAddress) && onFound(from.hostAddress)) return true
            } }
        return false
    }
}

class WifiOnComputer(localDir: File, private val folder: Map<String, File>, name: String) : WifiSync {
    override var pairings by mutableStateOf(emptyList<Pairing>()); private set
    override var code by mutableStateOf<List<BooleanArray>?>(null); private set
    private val paired = Pairings(File(localDir, "wlan-kopplungen.tsv")) { pairings = it }.also { pairings = it.all }
    private val identity by lazy { Identity.load(File(localDir, "wlan-ausweis.p12")) }
    private val computer by lazy { WifiClient(identity, paired, name) }

    override fun revoke(fingerprint: String) = paired.unpair(fingerprint)
    override suspend fun pair(input: () -> String): String? = withContext(Dispatchers.IO) { val c = PairingCode.new(identity.fingerprint)
        try { code = qr(c.text); withTimeoutOrNull(180_000) { var name: String? = null
            while (name == null) { ensureActive(); input().trim().takeIf(ADDRESS::matches)?.let { name = computer.pair(it, c) }
                if (name == null) DeviceDiscovery.locate(1500) { a -> name = computer.pair(a, c); name != null }; delay(200) }
            name } } catch (e: java.io.IOException) { e.printStackTrace(); null } finally { code = null } }

    /** First the last known addresses, then search. */
    fun synchronize(): String {
        val finished = mutableListOf<Pair<Pairing, WifiClient.Progress>>(); val opened = paired.all.map { it.fingerprint }.toMutableSet(); val attempted = mutableSetOf<String>()
        fun attempt(a: String): Boolean { if (a.isNotEmpty() && attempted.add(a)) computer.synchronize(a, folder)?.let { finished += it; opened -= it.first.fingerprint }; return opened.isEmpty() }
        if (!paired.all.map { it.address }.any(::attempt)) DeviceDiscovery.locate(5000, ::attempt)
        if (finished.isEmpty()) throw PhoneSync.Failure(tr("Handy nicht gefunden. YAShelf am Handy öffnen, beide im selben WLAN, oder das Kabel nehmen"))
        val outbound = finished.sumOf { it.second.toPhone }; val inbound = finished.sumOf { it.second.fromPhone }
        return if (outbound + inbound == 0) tr("Handy ist auf demselben Stand.") else tr("Abgeglichen: {0} Dateien zum Handy, {1} vom Handy.", outbound, inbound)
    }
    companion object {
        private val ADDRESS = Regex("""(\d{1,3}\.){3}\d{1,3}""")
        internal fun qr(text: String): List<BooleanArray> = Encoder.encode(text, ErrorCorrectionLevel.M, mapOf(EncodeHintType.CHARACTER_SET to "UTF-8")).matrix.let { m -> List(m.height) { y -> BooleanArray(m.width) { x -> m[x, y].toInt() == 1 } } }
    }
}
