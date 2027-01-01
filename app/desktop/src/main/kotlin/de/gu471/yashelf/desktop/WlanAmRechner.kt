package de.gu471.yashelf.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder
import de.gu471.yashelf.*
import de.gu471.yashelf.oberflaeche.WlanAbgleich
import kotlinx.coroutines.*
import java.io.File
import java.net.*

/**
 * Sucht das Handy im eigenen Netz mit einer mDNS-Frage nach [Wlan.DIENST]. Gefragt und gehorcht wird auf dem mDNS-Anschluss selbst: Dessen Antworten an alle
 * lassen übliche Firewalls durch, Antworten nur an uns dagegen nicht. Wer wirklich antwortet, entscheidet erst der Ausweis beim Anruf.
 */
object Geraetesuche {
    private val GRUPPE = InetSocketAddress(InetAddress.getByName("224.0.0.251"), 5353)
    private val DIENSTNAME = Wlan.DIENST.substringBefore('.')
    internal val FRAGE = byteArrayOf(0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0) + "${Wlan.DIENST}.local".split('.').fold(ByteArray(0)) { a, t -> a + t.length.toByte() + t.encodeToByteArray() } + byteArrayOf(0, 0, 12, 0, 1)
    internal fun istAntwort(d: ByteArray, n: Int) = n > 12 && d[2].toInt() and 0x80 != 0 && DIENSTNAME in String(d, 0, n, Charsets.ISO_8859_1)

    /** Ruft [fund] je Adresse einmal auf, bis er true gibt oder [dauer] ms um sind. */
    fun finden(dauer: Long, fund: (String) -> Boolean): Boolean {
        val netze = NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback && it.supportsMulticast() && it.inetAddresses.toList().any { a -> a is Inet4Address } }
        MulticastSocket(null as SocketAddress?).use { s -> s.reuseAddress = true; s.bind(InetSocketAddress(5353)); s.timeToLive = 255; s.soTimeout = 250
            val dabei = netze.filter { n -> runCatching { s.joinGroup(GRUPPE, n) }.onFailure { System.err.println("[wlan] ${n.name}: $it") }.isSuccess }
            val start = System.nanoTime(); var gefragt = 0; val schon = mutableSetOf<String>(); val puffer = ByteArray(9000); fun ms() = (System.nanoTime() - start) / 1_000_000
            while (ms() < dauer) {
                if (ms() >= gefragt * 1000L) { gefragt++; for (n in dabei) runCatching { s.networkInterface = n; s.send(DatagramPacket(FRAGE, FRAGE.size, GRUPPE)) }.onFailure { System.err.println("[wlan] ${n.name}: $it") } }
                val p = DatagramPacket(puffer, puffer.size); try { s.receive(p) } catch (e: SocketTimeoutException) { continue }
                val von = p.address as? Inet4Address ?: continue
                if (istAntwort(puffer, p.length) && schon.add(von.hostAddress) && fund(von.hostAddress)) return true
            } }
        return false
    }
}

class WlanAmRechner(lokal: File, private val ordner: Map<String, File>, name: String) : WlanAbgleich {
    override var kopplungen by mutableStateOf(emptyList<Kopplung>()); private set
    override var code by mutableStateOf<List<BooleanArray>?>(null); private set
    private val gekoppelt = Kopplungen(File(lokal, "wlan-kopplungen.tsv")) { kopplungen = it }.also { kopplungen = it.alle }
    private val ausweis by lazy { Ausweis.laden(File(lokal, "wlan-ausweis.p12")) }
    private val rechner by lazy { WlanRechner(ausweis, gekoppelt, name) }

    override fun aufheben(abdruck: String) = gekoppelt.entfernen(abdruck)
    override suspend fun koppeln(eingabe: () -> String): String? = withContext(Dispatchers.IO) { val c = Koppelcode.neu(ausweis.abdruck)
        try { code = qr(c.text); withTimeoutOrNull(180_000) { var name: String? = null
            while (name == null) { ensureActive(); eingabe().trim().takeIf(ADRESSE::matches)?.let { name = rechner.koppeln(it, c) }
                if (name == null) Geraetesuche.finden(1500) { a -> name = rechner.koppeln(a, c); name != null }; delay(200) }
            name } } catch (e: java.io.IOException) { e.printStackTrace(); null } finally { code = null } }

    /** Zuerst die zuletzt bekannten Adressen, dann suchen. */
    fun abgleichen(): String {
        val fertig = mutableListOf<Pair<Kopplung, WlanRechner.Stand>>(); val offen = gekoppelt.alle.map { it.abdruck }.toMutableSet(); val versucht = mutableSetOf<String>()
        fun versuch(a: String): Boolean { if (a.isNotEmpty() && versucht.add(a)) rechner.abgleichen(a, ordner)?.let { fertig += it; offen -= it.first.abdruck }; return offen.isEmpty() }
        if (!gekoppelt.alle.map { it.adresse }.any(::versuch)) Geraetesuche.finden(5000, ::versuch)
        if (fertig.isEmpty()) throw HandyAbgleich.Fehler(tr("Handy nicht gefunden. YAShelf am Handy öffnen, beide im selben WLAN, oder das Kabel nehmen"))
        val hin = fertig.sumOf { it.second.zumHandy }; val her = fertig.sumOf { it.second.vomHandy }
        return if (hin + her == 0) tr("Handy ist auf demselben Stand.") else tr("Abgeglichen: {0} Dateien zum Handy, {1} vom Handy.", hin, her)
    }
    companion object {
        private val ADRESSE = Regex("""(\d{1,3}\.){3}\d{1,3}""")
        internal fun qr(text: String): List<BooleanArray> = Encoder.encode(text, ErrorCorrectionLevel.M, mapOf(EncodeHintType.CHARACTER_SET to "UTF-8")).matrix.let { m -> List(m.height) { y -> BooleanArray(m.width) { x -> m[x, y].toInt() == 1 } } }
    }
}
