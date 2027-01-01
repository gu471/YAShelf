package de.gu471.yashelf

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.Base64

/**
 * Description of the latest version (`aktuell.txt`, written by `bau packagesDir`): version, files with size and checksum, news.
 * Only valid with a matching signature (`aktuell.txt.sig`). That secures the files too: their checksums are in it.
 */
class Update(val version: String, val files: Map<String, RemoteFile>, val new: Map<String, List<String>>) {
    class RemoteFile(val name: String, val targetSize: Long, val sha256: String)
    fun releaseNotes() = new[Language.languageCode] ?: new["en"].orEmpty()

    companion object {
        const val HEADER = "YAShelf-Update 1"; private const val LARGEST = 400_000_000L
        private val VERSION_PATTERN = Regex("""\d{1,2}\.\d{1,2}\.\d{1,2}""")
        fun certificate(pem: String): X509Certificate = CertificateFactory.getInstance("X.509").generateCertificate(pem.encodeToByteArray().inputStream()) as X509Certificate
        private fun pieces(v: String) = v.split('.').map { it.toInt() }
        fun isNewer(a: String, than: String): Boolean { val differing = pieces(a).zip(pieces(than)).firstOrNull { (x, y) -> x != y } ?: return false
            return differing.first > differing.second }

        /** Throws [IOException] if the signature or structure is wrong. */
        fun read(text: ByteArray, signatureBytes: ByteArray, pem: String = UPDATE_CERTIFICATE): Update {
            val genuine = runCatching { Signature.getInstance("SHA256withRSA").run { initVerify(certificate(pem).publicKey); update(text); verify(Base64.getMimeDecoder().decode(signatureBytes)) } }.getOrDefault(false)
            if (!genuine) throw IOException(tr("Die Unterschrift des Updates stimmt nicht. Es wird nicht benutzt."))
            val z = text.decodeToString().lines().filter { it.isNotBlank() }.map { it.split('\t') }
            val version = z.firstOrNull { it[0] == "version" }?.getOrNull(1)
            if (z.firstOrNull()?.get(0) != HEADER || version == null || !VERSION_PATTERN.matches(version)) throw IOException(tr("Die Angaben zum Update sind nicht lesbar."))
            val files = z.filter { it[0] == "datei" && it.size == 5 }.associate { it[1] to RemoteFile(it[2], it[3].toLongOrNull() ?: -1, it[4]) }
            if (files.values.any { !Regex("[A-Za-z0-9][A-Za-z0-9._-]*").matches(it.name) || it.targetSize !in 1..LARGEST }) throw IOException(tr("Die Angaben zum Update sind nicht lesbar."))
            return Update(version, files, z.filter { it[0].startsWith("neu-") && it.size == 2 }.groupBy({ it[0].removePrefix("neu-") }, { it[1] }))
        }
    }
}

/** Fetches updates from the releases on GitLab. Nothing is transmitted but the request itself. */
class UpdateSource(private val baseUrl: String = UPDATE_URL) {
    private fun <T> opened(address: String, read: (HttpURLConnection) -> T): T? {
        val v = URI(address).toURL().openConnection() as HttpURLConnection
        v.connectTimeout = 10_000; v.readTimeout = 20_000; v.setRequestProperty("User-Agent", "YAShelf/$VERSION")
        try { val c = v.responseCode; if (c == 404) return null; if (c != 200) throw IOException(tr("{0} antwortet mit {1}", v.url.host, c)); return read(v) } finally { v.disconnect() } }
    private fun shrink(name: String) = opened("$baseUrl/permalink/latest/downloads/$name") { v -> v.inputStream.use { s -> val output = java.io.ByteArrayOutputStream(); val p = ByteArray(8192)
        while (true) { val n = s.read(p); if (n < 0) break; output.write(p, 0, n); if (output.size() > 100_000) throw IOException(tr("Die Angaben zum Update sind nicht lesbar.")) }; output.toByteArray() } }
    /** Text and signature of the latest version; null = none released yet. */
    fun latest(): Pair<ByteArray, ByteArray>? { val t = shrink("aktuell.txt") ?: return null; return t to (shrink("aktuell.txt.sig") ?: throw IOException(tr("Die Unterschrift des Updates stimmt nicht. Es wird nicht benutzt."))) }

    /** Downloads to [target] and checks size and checksum; an already complete file is kept. */
    fun load(u: Update, d: Update.RemoteFile, target: File, progressCallback: (Int) -> Unit = {}) {
        if (target.isFile && target.length() == d.targetSize && total(target) == d.sha256) return
        target.parentFile.mkdirs(); val tmp = File(target.parentFile, ".${target.name}.tmp"); val m = MessageDigest.getInstance("SHA-256"); var present = 0L
        try {
            opened("$baseUrl/v${u.version}/downloads/${d.name}") { v -> v.inputStream.use { input -> tmp.outputStream().use { output -> val p = ByteArray(65536)
                while (true) { val n = input.read(p); if (n < 0) break; present += n; if (present > d.targetSize) break; output.write(p, 0, n); m.update(p, 0, n); progressCallback((present * 100 / d.targetSize).toInt()) }; output.fd.sync() } } }
                ?: throw IOException(tr("{0} nicht gefunden", d.name))
            if (present != d.targetSize || hex(m.digest()) != d.sha256) throw IOException(tr("{0} ist beschädigt angekommen. Bitte noch einmal versuchen.", d.name))
            if (!tmp.renameTo(target)) throw IOException(tr("Umbenennen nach {0} fehlgeschlagen", target))
        } finally { tmp.delete() }
    }
    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    private fun total(f: File) = MessageDigest.getInstance("SHA-256").let { m -> f.inputStream().use { s -> val p = ByteArray(65536); while (true) { val n = s.read(p); if (n < 0) break; m.update(p, 0, n) } }; hex(m.digest()) }
}
