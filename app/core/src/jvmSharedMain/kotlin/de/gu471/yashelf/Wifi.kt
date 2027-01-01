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
 * Sync over Wi-Fi (INTERNALS.md). The computer calls the phone, so no port has to be open on the computer. Everything runs over TLS 1.3; both sides
 * identify themselves with a self-generated certificate and know the other's fingerprint, which they exchanged during pairing.
 */
object Wifi {
    const val PORT = 48217
    const val SERVICE = "_yashelf._tcp"
    /** Only files like these are exchanged: no paths, no spaces, no .tmp. */
    val FILE_NAME = Regex("""[A-Za-z0-9][A-Za-z0-9-]*\.(jsonl|jpg|png)""")
    internal const val GREETING = "yashelf 1"; internal const val TIMEOUT = 20_000
    private const val LIMIT = 64L shl 20
    private val TLS = arrayOf("TLSv1.3")

    internal fun configure(s: SSLSocket) { s.enabledProtocols = TLS; s.soTimeout = TIMEOUT; s.tcpNoDelay = true }
    internal fun configure(s: SSLServerSocket) { s.enabledProtocols = TLS; s.needClientAuth = true }
    internal fun peerFingerprint(s: SSLSocket) = fingerprint(s.session.peerCertificates.first() as X509Certificate)
    internal fun fingerprint(z: X509Certificate) = MessageDigest.getInstance("SHA-256").digest(z.encoded).hex()
    internal fun sanitize(name: String) = name.filter { !it.isISOControl() }.trim().take(40).ifEmpty { "?" }

    internal fun sendFile(output: DataOutputStream, f: File) { val n = f.length(); output.writeLong(n); f.inputStream().use { input -> check(input.copyTo(output) == n) { f.name } } }
    /** First store completely under a different name, then rename: an abort leaves no half file behind. Existing files are never overwritten. */
    internal fun receiveFile(input: DataInputStream, folder: File, name: String) {
        val n = input.readLong(); if (n !in 0..LIMIT) throw IOException(tr("{0} was transferred incompletely", name))
        folder.mkdirs(); val tmp = File.createTempFile(".$name.", ".tmp", folder)
        try { tmp.outputStream().use { output -> val bufferData = ByteArray(65536); var rest = n; while (rest > 0) { val k = input.read(bufferData, 0, minOf(rest, bufferData.size.toLong()).toInt()); if (k < 0) throw EOFException(tr("{0} was transferred incompletely", name)); output.write(bufferData, 0, k); rest -= k } }
            val target = File(folder, name); if (!target.exists() && !tmp.renameTo(target)) throw IOException(tr("{0}: renaming failed", name)) } finally { tmp.delete() }
    }
    internal fun contents(folder: File) = folder.list().orEmpty().filter(FILE_NAME::matches).sorted()
}
private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

/** Key and certificate of this device. Created on first use, never leaves the device and does not belong in any synced folder. */
class Identity private constructor(private val store: KeyStore) {
    val fingerprint = Wifi.fingerprint(store.getCertificate(store.aliases().nextElement()) as X509Certificate)   // whatever the entry is called: up to 0.3.0 it had a German name

    /** [trusts] decides by the fingerprint. Names and issuers don't count, a foreign certificate does not get through. */
    internal fun sslContext(trusts: (String) -> Boolean): SSLContext = SSLContext.getInstance("TLS").apply {
        init(KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(store, PASSPHRASE) }.keyManagers, arrayOf(object : X509TrustManager {
            private fun checkNow(k: Array<out X509Certificate>?) { val z = k?.firstOrNull() ?: throw CertificateException("no certificate"); if (!trusts(Wifi.fingerprint(z))) throw CertificateException("not paired") }
            override fun checkClientTrusted(k: Array<out X509Certificate>?, kind: String?) = checkNow(k)
            override fun checkServerTrusted(k: Array<out X509Certificate>?, kind: String?) = checkNow(k)
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }), SecureRandom()) }

    companion object {
        private const val NAME = "device"; private val PASSPHRASE = "yashelf".toCharArray()   // required by the file format; the protection is the file permissions
        fun load(file: File): Identity {
            val k = KeyStore.getInstance("PKCS12"); if (file.isFile) { file.inputStream().use { k.load(it, PASSPHRASE) }; return Identity(k) }
            val keyPairValue = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
            k.load(null, PASSPHRASE); k.setKeyEntry(NAME, keyPairValue.private, PASSPHRASE, arrayOf(certificate(keyPairValue))); file.parentFile!!.mkdirs()
            val tmp = Files.createTempFile(file.parentFile!!.toPath(), ".identity", ".tmp")   // readable by the owner only
            Files.newOutputStream(tmp).use { k.store(it, PASSPHRASE) }; Files.move(tmp, file.toPath(), StandardCopyOption.ATOMIC_MOVE); return Identity(k)
        }
        /** Java and Android have no common way to get a self-signed certificate, hence the X.509 (DER) structure is built here. */
        private fun certificate(p: KeyPair): X509Certificate {
            fun derEncode(kind: Int, vararg pieces: ByteArray): ByteArray { val t = pieces.fold(ByteArray(0)) { a, b -> a + b }; val n = t.size
                return (if (n < 128) byteArrayOf(kind.toByte(), n.toByte()) else if (n < 256) byteArrayOf(kind.toByte(), 0x81.toByte(), n.toByte()) else byteArrayOf(kind.toByte(), 0x82.toByte(), (n shr 8).toByte(), n.toByte())) + t }
            val algorithmId = derEncode(0x30, derEncode(6, byteArrayOf(0x2A, 0x86.toByte(), 0x48, 0xCE.toByte(), 0x3D, 4, 3, 2)))   // ecdsa-with-SHA256
            val name = derEncode(0x30, derEncode(0x31, derEncode(0x30, derEncode(6, byteArrayOf(0x55, 4, 3)), derEncode(0x0C, "YAShelf".encodeToByteArray()))))
            val timestamp = derEncode(0x30, derEncode(0x17, "260101000000Z".encodeToByteArray()), derEncode(0x17, "491231235959Z".encodeToByteArray()))
            val contents = derEncode(0x30, derEncode(0xA0, derEncode(2, byteArrayOf(2))), derEncode(2, BigInteger(120, SecureRandom()).add(BigInteger.ONE).toByteArray()), algorithmId, name, timestamp, name, p.public.encoded)
            val signatureBytes = Signature.getInstance("SHA256withECDSA").run { initSign(p.private); update(contents); sign() }
            return CertificateFactory.getInstance("X.509").generateCertificate(derEncode(0x30, contents, algorithmId, derEncode(3, byteArrayOf(0), signatureBytes)).inputStream()) as X509Certificate
        }
    }
}

/** The paired devices, per line fingerprint, name and last address. */
class Pairings(private val file: File, private val changed: (List<Pairing>) -> Unit = {}) {
    @Volatile var all: List<Pairing> = if (file.isFile) file.readLines().map { it.split('\t') }.filter { it.size == 3 && it[0].length == 64 }.map { Pairing(it[0], it[1], it[2]) } else emptyList(); private set
    operator fun contains(fingerprint: String) = all.any { it.fingerprint == fingerprint }
    @Synchronized fun assign(k: Pairing) { if (k !in all) persist(all.filter { it.fingerprint != k.fingerprint } + k) }
    @Synchronized fun unpair(fingerprint: String) = persist(all.filter { it.fingerprint != fingerprint })
    private fun persist(new: List<Pairing>) { file.parentFile!!.mkdirs(); val tmp = File(file.path + ".tmp"); tmp.writeText(new.joinToString("") { "${it.fingerprint}\t${it.name}\t${it.address}\n" })
        Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); all = new; changed(new) }
}

/**
 * Content of the QR code on the computer: its fingerprint and a secret for this one pairing. This tells the phone whom it may trust. It uses [proof]
 * to show the computer that it has seen the code; the proof is only valid for exactly these two certificates, a third party in between would be noticed.
 */
class PairingCode private constructor(val fingerprint: String, private val secret: String) {
    val text get() = "$HEADER:$fingerprint:$secret"
    internal fun proof(phone: String): ByteArray = Mac.getInstance("HmacSHA256").run { init(SecretKeySpec(secret.encodeToByteArray(), "HmacSHA256")); doFinal("pair:$phone:$fingerprint".encodeToByteArray()) }
    companion object {
        private const val HEADER = "YASHELF2"
        fun new(computer: String) = PairingCode(computer, ByteArray(16).also { SecureRandom().nextBytes(it) }.hex())
        fun read(text: String): PairingCode? = Regex("$HEADER:([0-9a-f]{64}):([0-9a-f]{32})").matchEntire(text)?.let { PairingCode(it.groupValues[1], it.groupValues[2]) }
    }
}

/** Phone side: accepts calls from paired computers while it is open. [before] stores your own inputs as a package, [after] reads in what is new. */
class WifiServer(private val identity: Identity, private val pairings: Pairings, private val folder: Map<String, File>, private val name: String, port: Int = Wifi.PORT,
                private val before: () -> Unit = {}, private val after: (computer: String, inbound: Int, outbound: Int) -> Unit = { _, _, _ -> }, private val errorText: (Exception) -> Unit = {}) : Closeable {
    /** Set = waiting for the computer whose code was scanned. */
    @Volatile var code: PairingCode? = null
    @Volatile var paired: (String) -> Unit = {}
    private val permits = Semaphore(4)   // whoever does not identify themselves should not be able to occupy an unlimited amount
    private val opened = java.util.concurrent.ConcurrentHashMap.newKeySet<Socket>()
    private val listeningSocket = identity.sslContext { it in pairings || it == code?.fingerprint }.serverSocketFactory.createServerSocket().let { it as SSLServerSocket }.apply { Wifi.configure(this); reuseAddress = true; bind(InetSocketAddress(port)) }
    val port get() = listeningSocket.localPort
    init { Thread({ while (!listeningSocket.isClosed) try { val s = listeningSocket.accept() as SSLSocket
        if (!permits.tryAcquire()) s.close() else { opened += s; Thread({ try { s.use(::serve) } catch (e: Exception) { if (!listeningSocket.isClosed) errorText(e) } finally { opened -= s; permits.release() } }, "wifi-call").apply { isDaemon = true; start() } }
    } catch (e: IOException) { if (!listeningSocket.isClosed) { errorText(e); Thread.sleep(200) } } }, "wlan").apply { isDaemon = true; start() } }
    override fun close() { listeningSocket.close(); opened.forEach { runCatching { it.close() } } }

    private fun serve(s: SSLSocket) {
        Wifi.configure(s); s.startHandshake(); val who = Wifi.peerFingerprint(s)
        val input = DataInputStream(s.inputStream.buffered()); val output = DataOutputStream(s.outputStream.buffered())
        if (input.readUTF() != Wifi.GREETING) return
        val what = input.readUTF(); val computer = Wifi.sanitize(input.readUTF()); fun say(t: String) { output.writeUTF(t); output.flush() }
        if (what == "pair") { val c = code?.takeIf { it.fingerprint == who } ?: return say("no")
            output.writeUTF("yes"); output.write(c.proof(identity.fingerprint)); say(name); if (input.readUTF() != "yes") return
            pairings.assign(Pairing(who, computer)); code = null; say("done"); paired(computer); return }
        // check again here: during pairing, those who are not paired yet are let in too
        if (what != "sync" || who !in pairings) return say("no")
        before(); say("yes"); var inbound = 0; var outbound = 0
        fun folder() = folder[input.readUTF()] ?: throw ProtocolException("Folder")
        fun file() = input.readUTF().also { if (!Wifi.FILE_NAME.matches(it)) throw ProtocolException("File name") }
        try { while (true) when (input.readUTF()) {
            "list" -> { val l = Wifi.contents(folder()); output.writeInt(l.size); l.forEach(output::writeUTF); output.flush() }
            "get" -> { Wifi.sendFile(output, File(folder(), file())); output.flush(); outbound++ }
            "put" -> { val o = folder(); Wifi.receiveFile(input, o, file()); inbound++; say("ok") }
            "end" -> { say("ok"); return }
            else -> throw ProtocolException("Command") } } finally { after(computer, inbound, outbound) }
    }
}

/** Computer side. Every call is a call to the phone at [address]. */
class WifiClient(private val identity: Identity, private val pairings: Pairings, private val name: String, private val port: Int = Wifi.PORT) {
    class Progress(val toPhone: Int, val fromPhone: Int)
    private class Connection(val s: SSLSocket, val input: DataInputStream, val output: DataOutputStream) : Closeable by s { fun say(vararg t: String) { t.forEach(output::writeUTF); output.flush() } }

    /** null = there is nobody there, or nobody who knows us. */
    private fun dial(address: String, what: String, trusts: (String) -> Boolean): Connection? {
        val raw = Socket(); var s: SSLSocket? = null
        try { raw.connect(InetSocketAddress(address, port), 1500); s = (identity.sslContext(trusts).socketFactory.createSocket(raw, address, port, true) as SSLSocket).apply { Wifi.configure(this); startHandshake() }
            val l = Connection(s, DataInputStream(s.inputStream.buffered()), DataOutputStream(s.outputStream.buffered())); l.say(Wifi.GREETING, what, name)
            if (l.input.readUTF() == "yes") return l } catch (e: IOException) { /* next address */ }
        runCatching { s?.close() }; raw.close(); return null
    }
    /** Name of the phone if it has scanned the [code]. */
    fun pair(address: String, code: PairingCode): String? = dial(address, "pair") { true }?.use { l -> try { val who = Wifi.peerFingerprint(l.s)
        val proof = ByteArray(32).also(l.input::readFully); val phone = Wifi.sanitize(l.input.readUTF()); if (!MessageDigest.isEqual(proof, code.proof(who))) return null
        l.say("yes"); if (l.input.readUTF() != "done") return null; pairings.assign(Pairing(who, phone, address)); phone } catch (e: IOException) { null } }

    /** Missing files in both directions, [folder] one after the other (covers before the packages that refer to them). null = no paired phone at this address. */
    fun synchronize(address: String, folder: Map<String, File>): Pair<Pairing, Progress>? = dial(address, "sync") { it in pairings }?.use { l ->
        val k = pairings.all.firstOrNull { it.fingerprint == Wifi.peerFingerprint(l.s) } ?: return null; var outbound = 0; var inbound = 0
        for ((n, here) in folder) { l.say("list", n); val count = l.input.readInt(); if (count !in 0..1_000_000) throw IOException(tr("unexpected answer from the phone"))
            val there = List(count) { l.input.readUTF() }.filter(Wifi.FILE_NAME::matches).toSet(); val own = Wifi.contents(here).toSet()
            for (d in (there - own).sorted()) { l.say("get", n, d); Wifi.receiveFile(l.input, here, d); inbound++ }
            for (d in (own - there).sorted()) { l.output.writeUTF("put"); l.output.writeUTF(n); l.output.writeUTF(d); Wifi.sendFile(l.output, File(here, d)); l.output.flush(); if (l.input.readUTF() != "ok") throw IOException(tr("{0} not transferred", d)); outbound++ } }
        l.say("end"); l.input.readUTF(); pairings.assign(k.copy(address = address)); k to Progress(outbound, inbound) }
}
