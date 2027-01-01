package de.gu471.yashelf

import java.io.*
import java.math.BigInteger
import java.net.InetSocketAddress
import java.net.ProtocolException
import java.net.Socket
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.*
import java.security.cert.CertificateException
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.util.concurrent.Semaphore
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import javax.net.ssl.*

/*
 * Abgleich per WLAN (TECHNIK.md). Der Rechner ruft das Handy an, so muss am Rechner kein Anschluss offen sein. Alles läuft über TLS 1.3; beide Seiten
 * weisen sich mit einem selbst erzeugten Zertifikat aus und kennen vom anderen den Fingerabdruck, den sie beim Koppeln ausgetauscht haben.
 */
object Wlan {
    const val PORT = 48217
    const val DIENST = "_yashelf._tcp"
    /** Nur solche Dateien werden getauscht: keine Pfade, keine Leerzeichen, keine .tmp. */
    val DATEINAME = Regex("""[A-Za-z0-9][A-Za-z0-9-]*\.(jsonl|jpg|png)""")
    internal const val GRUSS = "yashelf 1"; internal const val WARTEN = 20_000
    private const val GRENZE = 64L shl 20
    private val TLS = arrayOf("TLSv1.3")

    internal fun einrichten(s: SSLSocket) { s.enabledProtocols = TLS; s.soTimeout = WARTEN; s.tcpNoDelay = true }
    internal fun einrichten(s: SSLServerSocket) { s.enabledProtocols = TLS; s.needClientAuth = true }
    internal fun gegenueber(s: SSLSocket) = abdruck(s.session.peerCertificates.first() as X509Certificate)
    internal fun abdruck(z: X509Certificate) = MessageDigest.getInstance("SHA-256").digest(z.encoded).hex()
    internal fun saeubern(name: String) = name.filter { !it.isISOControl() }.trim().take(40).ifEmpty { "?" }

    internal fun senden(aus: DataOutputStream, f: File) { val n = f.length(); aus.writeLong(n); f.inputStream().use { ein -> check(ein.copyTo(aus) == n) { f.name } } }
    /** Erst vollständig unter fremdem Namen ablegen, dann umbenennen: Bei einem Abbruch bleibt keine halbe Datei. Vorhandenes wird nie überschrieben. */
    internal fun empfangen(ein: DataInputStream, ordner: File, name: String) {
        val n = ein.readLong(); if (n !in 0..GRENZE) throw IOException(tr("{0} unvollständig übertragen", name))
        ordner.mkdirs(); val tmp = File.createTempFile(".$name.", ".tmp", ordner)
        try { tmp.outputStream().use { aus -> val puffer = ByteArray(65536); var rest = n; while (rest > 0) { val k = ein.read(puffer, 0, minOf(rest, puffer.size.toLong()).toInt()); if (k < 0) throw EOFException(tr("{0} unvollständig übertragen", name)); aus.write(puffer, 0, k); rest -= k } }
            val ziel = File(ordner, name); if (!ziel.exists() && !tmp.renameTo(ziel)) throw IOException(tr("{0}: Umbenennen fehlgeschlagen", name)) } finally { tmp.delete() }
    }
    internal fun inhalt(ordner: File) = ordner.list().orEmpty().filter(DATEINAME::matches).sorted()
}
private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

/** Schlüssel und Zertifikat dieses Geräts. Entsteht beim ersten Gebrauch, verlässt das Gerät nie und gehört in keinen abgeglichenen Ordner. */
class Ausweis private constructor(private val speicher: KeyStore) {
    val abdruck = Wlan.abdruck(speicher.getCertificate(NAME) as X509Certificate)

    /** [vertraut] entscheidet am Fingerabdruck. Namen und Aussteller zählen nicht, ein fremdes Zertifikat kommt nicht durch. */
    internal fun kontext(vertraut: (String) -> Boolean): SSLContext = SSLContext.getInstance("TLS").apply {
        init(KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(speicher, WORT) }.keyManagers, arrayOf(object : X509TrustManager {
            private fun pruefen(k: Array<out X509Certificate>?) { val z = k?.firstOrNull() ?: throw CertificateException("kein Zertifikat"); if (!vertraut(Wlan.abdruck(z))) throw CertificateException("nicht gekoppelt") }
            override fun checkClientTrusted(k: Array<out X509Certificate>?, art: String?) = pruefen(k)
            override fun checkServerTrusted(k: Array<out X509Certificate>?, art: String?) = pruefen(k)
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }), SecureRandom()) }

    companion object {
        private const val NAME = "geraet"; private val WORT = "yashelf".toCharArray()   // verlangt das Dateiformat; Schutz sind die Dateirechte
        fun laden(datei: File): Ausweis {
            val k = KeyStore.getInstance("PKCS12"); if (datei.isFile) { datei.inputStream().use { k.load(it, WORT) }; return Ausweis(k) }
            val paar = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
            k.load(null, WORT); k.setKeyEntry(NAME, paar.private, WORT, arrayOf(zertifikat(paar))); datei.parentFile!!.mkdirs()
            val tmp = Files.createTempFile(datei.parentFile!!.toPath(), ".ausweis", ".tmp")   // nur für den Besitzer lesbar
            Files.newOutputStream(tmp).use { k.store(it, WORT) }; Files.move(tmp, datei.toPath(), StandardCopyOption.ATOMIC_MOVE); return Ausweis(k)
        }
        /** Java und Android haben keinen gemeinsamen Weg zu einem selbst unterschriebenen Zertifikat, deshalb hier der Aufbau nach X.509 (DER). */
        private fun zertifikat(p: KeyPair): X509Certificate {
            fun der(art: Int, vararg teile: ByteArray): ByteArray { val t = teile.fold(ByteArray(0)) { a, b -> a + b }; val n = t.size
                return (if (n < 128) byteArrayOf(art.toByte(), n.toByte()) else if (n < 256) byteArrayOf(art.toByte(), 0x81.toByte(), n.toByte()) else byteArrayOf(art.toByte(), 0x82.toByte(), (n shr 8).toByte(), n.toByte())) + t }
            val verfahren = der(0x30, der(6, byteArrayOf(0x2A, 0x86.toByte(), 0x48, 0xCE.toByte(), 0x3D, 4, 3, 2)))   // ecdsa-with-SHA256
            val name = der(0x30, der(0x31, der(0x30, der(6, byteArrayOf(0x55, 4, 3)), der(0x0C, "YAShelf".encodeToByteArray()))))
            val zeit = der(0x30, der(0x17, "260101000000Z".encodeToByteArray()), der(0x17, "491231235959Z".encodeToByteArray()))
            val inhalt = der(0x30, der(0xA0, der(2, byteArrayOf(2))), der(2, BigInteger(120, SecureRandom()).add(BigInteger.ONE).toByteArray()), verfahren, name, zeit, name, p.public.encoded)
            val unterschrift = Signature.getInstance("SHA256withECDSA").run { initSign(p.private); update(inhalt); sign() }
            return CertificateFactory.getInstance("X.509").generateCertificate(der(0x30, inhalt, verfahren, der(3, byteArrayOf(0), unterschrift)).inputStream()) as X509Certificate
        }
    }
}

/** Die gekoppelten Geräte, je Zeile Fingerabdruck, Name und letzte Adresse. */
class Kopplungen(private val datei: File, private val geaendert: (List<Kopplung>) -> Unit = {}) {
    @Volatile var alle: List<Kopplung> = if (datei.isFile) datei.readLines().map { it.split('\t') }.filter { it.size == 3 && it[0].length == 64 }.map { Kopplung(it[0], it[1], it[2]) } else emptyList(); private set
    operator fun contains(abdruck: String) = alle.any { it.abdruck == abdruck }
    @Synchronized fun setzen(k: Kopplung) { if (k !in alle) schreiben(alle.filter { it.abdruck != k.abdruck } + k) }
    @Synchronized fun entfernen(abdruck: String) = schreiben(alle.filter { it.abdruck != abdruck })
    private fun schreiben(neu: List<Kopplung>) { datei.parentFile!!.mkdirs(); val tmp = File(datei.path + ".tmp"); tmp.writeText(neu.joinToString("") { "${it.abdruck}\t${it.name}\t${it.adresse}\n" })
        Files.move(tmp.toPath(), datei.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); alle = neu; geaendert(neu) }
}

/**
 * Inhalt des QR-Codes am Rechner: sein Fingerabdruck und ein Geheimnis für dieses eine Koppeln. Das Handy weiß damit, wem es trauen darf. Dem Rechner
 * zeigt es mit [beweis], dass es den Code gesehen hat; der Beweis gilt nur für genau diese beiden Zertifikate, ein Dritter dazwischen fiele auf.
 */
class Koppelcode private constructor(val abdruck: String, private val geheim: String) {
    val text get() = "$KOPF:$abdruck:$geheim"
    internal fun beweis(handy: String): ByteArray = Mac.getInstance("HmacSHA256").run { init(SecretKeySpec(geheim.encodeToByteArray(), "HmacSHA256")); doFinal("koppeln:$handy:$abdruck".encodeToByteArray()) }
    companion object {
        private const val KOPF = "YASHELF1"
        fun neu(rechner: String) = Koppelcode(rechner, ByteArray(16).also { SecureRandom().nextBytes(it) }.hex())
        fun lesen(text: String): Koppelcode? = Regex("$KOPF:([0-9a-f]{64}):([0-9a-f]{32})").matchEntire(text)?.let { Koppelcode(it.groupValues[1], it.groupValues[2]) }
    }
}

/** Handy-Seite: nimmt Anrufe gekoppelter Rechner an, solange sie offen ist. [vorher] legt eigene Eingaben als Paket ab, [nachher] liest Neues ein. */
class WlanHandy(private val ausweis: Ausweis, private val kopplungen: Kopplungen, private val ordner: Map<String, File>, private val name: String, port: Int = Wlan.PORT,
                private val vorher: () -> Unit = {}, private val nachher: (rechner: String, her: Int, hin: Int) -> Unit = { _, _, _ -> }, private val fehler: (Exception) -> Unit = {}) : Closeable {
    /** Gesetzt = wartet auf den Rechner, dessen Code gescannt wurde. */
    @Volatile var code: Koppelcode? = null
    @Volatile var gekoppelt: (String) -> Unit = {}
    private val plaetze = Semaphore(4)   // wer sich nicht ausweist, soll nicht beliebig viel belegen
    private val offen = java.util.concurrent.ConcurrentHashMap.newKeySet<Socket>()
    private val horcht = ausweis.kontext { it in kopplungen || it == code?.abdruck }.serverSocketFactory.createServerSocket().let { it as SSLServerSocket }.apply { Wlan.einrichten(this); reuseAddress = true; bind(InetSocketAddress(port)) }
    val port get() = horcht.localPort
    init { Thread({ while (!horcht.isClosed) try { val s = horcht.accept() as SSLSocket
        if (!plaetze.tryAcquire()) s.close() else { offen += s; Thread({ try { s.use(::bedienen) } catch (e: Exception) { if (!horcht.isClosed) fehler(e) } finally { offen -= s; plaetze.release() } }, "wlan-anruf").apply { isDaemon = true; start() } }
    } catch (e: IOException) { if (!horcht.isClosed) { fehler(e); Thread.sleep(200) } } }, "wlan").apply { isDaemon = true; start() } }
    override fun close() { horcht.close(); offen.forEach { runCatching { it.close() } } }

    private fun bedienen(s: SSLSocket) {
        Wlan.einrichten(s); s.startHandshake(); val wer = Wlan.gegenueber(s)
        val ein = DataInputStream(s.inputStream.buffered()); val aus = DataOutputStream(s.outputStream.buffered())
        if (ein.readUTF() != Wlan.GRUSS) return
        val was = ein.readUTF(); val rechner = Wlan.saeubern(ein.readUTF()); fun sag(t: String) { aus.writeUTF(t); aus.flush() }
        if (was == "koppeln") { val c = code?.takeIf { it.abdruck == wer } ?: return sag("nein")
            aus.writeUTF("ja"); aus.write(c.beweis(ausweis.abdruck)); sag(name); if (ein.readUTF() != "ja") return
            kopplungen.setzen(Kopplung(wer, rechner)); code = null; sag("fertig"); gekoppelt(rechner); return }
        // hier noch einmal prüfen: Beim Koppeln wird auch hereingelassen, wer noch nicht gekoppelt ist
        if (was != "abgleichen" || wer !in kopplungen) return sag("nein")
        vorher(); sag("ja"); var her = 0; var hin = 0
        fun ordner() = ordner[ein.readUTF()] ?: throw ProtocolException("Ordner")
        fun datei() = ein.readUTF().also { if (!Wlan.DATEINAME.matches(it)) throw ProtocolException("Dateiname") }
        try { while (true) when (ein.readUTF()) {
            "liste" -> { val l = Wlan.inhalt(ordner()); aus.writeInt(l.size); l.forEach(aus::writeUTF); aus.flush() }
            "hole" -> { Wlan.senden(aus, File(ordner(), datei())); aus.flush(); hin++ }
            "nimm" -> { val o = ordner(); Wlan.empfangen(ein, o, datei()); her++; sag("ok") }
            "ende" -> { sag("ok"); return }
            else -> throw ProtocolException("Befehl") } } finally { nachher(rechner, her, hin) }
    }
}

/** Rechner-Seite. Jeder Aufruf ist ein Anruf beim Handy unter [adresse]. */
class WlanRechner(private val ausweis: Ausweis, private val kopplungen: Kopplungen, private val name: String, private val port: Int = Wlan.PORT) {
    class Stand(val zumHandy: Int, val vomHandy: Int)
    private class Leitung(val s: SSLSocket, val ein: DataInputStream, val aus: DataOutputStream) : Closeable by s { fun sag(vararg t: String) { t.forEach(aus::writeUTF); aus.flush() } }

    /** null = dort ist niemand, oder niemand, der uns kennt. */
    private fun anrufen(adresse: String, was: String, vertraut: (String) -> Boolean): Leitung? {
        val roh = Socket(); var s: SSLSocket? = null
        try { roh.connect(InetSocketAddress(adresse, port), 1500); s = (ausweis.kontext(vertraut).socketFactory.createSocket(roh, adresse, port, true) as SSLSocket).apply { Wlan.einrichten(this); startHandshake() }
            val l = Leitung(s, DataInputStream(s.inputStream.buffered()), DataOutputStream(s.outputStream.buffered())); l.sag(Wlan.GRUSS, was, name)
            if (l.ein.readUTF() == "ja") return l } catch (e: IOException) { /* nächste Adresse */ }
        runCatching { s?.close() }; roh.close(); return null
    }
    /** Name des Handys, wenn es den [code] gescannt hat. */
    fun koppeln(adresse: String, code: Koppelcode): String? = anrufen(adresse, "koppeln") { true }?.use { l -> try { val wer = Wlan.gegenueber(l.s)
        val beweis = ByteArray(32).also(l.ein::readFully); val handy = Wlan.saeubern(l.ein.readUTF()); if (!MessageDigest.isEqual(beweis, code.beweis(wer))) return null
        l.sag("ja"); if (l.ein.readUTF() != "fertig") return null; kopplungen.setzen(Kopplung(wer, handy, adresse)); handy } catch (e: IOException) { null } }

    /** Fehlende Dateien in beide Richtungen, [ordner] der Reihe nach (Cover vor Paketen, die auf sie verweisen). null = kein gekoppeltes Handy unter dieser Adresse. */
    fun abgleichen(adresse: String, ordner: Map<String, File>): Pair<Kopplung, Stand>? = anrufen(adresse, "abgleichen") { it in kopplungen }?.use { l ->
        val k = kopplungen.alle.firstOrNull { it.abdruck == Wlan.gegenueber(l.s) } ?: return null; var hin = 0; var her = 0
        for ((n, hier) in ordner) { l.sag("liste", n); val zahl = l.ein.readInt(); if (zahl !in 0..1_000_000) throw IOException(tr("Unerwartete Antwort vom Handy"))
            val dort = List(zahl) { l.ein.readUTF() }.filter(Wlan.DATEINAME::matches).toSet(); val eigene = Wlan.inhalt(hier).toSet()
            for (d in (dort - eigene).sorted()) { l.sag("hole", n, d); Wlan.empfangen(l.ein, hier, d); her++ }
            for (d in (eigene - dort).sorted()) { l.aus.writeUTF("nimm"); l.aus.writeUTF(n); l.aus.writeUTF(d); Wlan.senden(l.aus, File(hier, d)); l.aus.flush(); if (l.ein.readUTF() != "ok") throw IOException(tr("{0} nicht übertragen", d)); hin++ } }
        l.sag("ende"); l.ein.readUTF(); kopplungen.setzen(k.copy(adresse = adresse)); k to Stand(hin, her) }
}
