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
 * Beschreibung der neuesten Fassung (`aktuell.txt`, geschrieben von `bau pakete`): Version, Dateien mit Größe und Prüfsumme, Neuigkeiten.
 * Gilt nur mit passender Unterschrift (`aktuell.txt.sig`). Damit sind auch die Dateien gesichert: Ihre Prüfsummen stehen darin.
 */
class Update(val version: String, val dateien: Map<String, Datei>, val neu: Map<String, List<String>>) {
    class Datei(val name: String, val groesse: Long, val sha256: String)
    fun neuigkeiten() = neu[Sprache.kuerzel] ?: neu["en"].orEmpty()

    companion object {
        const val KOPF = "YAShelf-Update 1"; private const val GROESSTE = 400_000_000L
        private val VERSIONSFORM = Regex("""\d{1,2}\.\d{1,2}\.\d{1,2}""")
        fun zertifikat(pem: String): X509Certificate = CertificateFactory.getInstance("X.509").generateCertificate(pem.encodeToByteArray().inputStream()) as X509Certificate
        private fun teile(v: String) = v.split('.').map { it.toInt() }
        fun neuer(a: String, als: String): Boolean { val verschieden = teile(a).zip(teile(als)).firstOrNull { (x, y) -> x != y } ?: return false
            return verschieden.first > verschieden.second }

        /** Wirft [IOException], wenn Unterschrift oder Aufbau nicht stimmen. */
        fun lesen(text: ByteArray, unterschrift: ByteArray, pem: String = UPDATE_ZERTIFIKAT): Update {
            val echt = runCatching { Signature.getInstance("SHA256withRSA").run { initVerify(zertifikat(pem).publicKey); update(text); verify(Base64.getMimeDecoder().decode(unterschrift)) } }.getOrDefault(false)
            if (!echt) throw IOException(tr("Die Unterschrift des Updates stimmt nicht. Es wird nicht benutzt."))
            val z = text.decodeToString().lines().filter { it.isNotBlank() }.map { it.split('\t') }
            val version = z.firstOrNull { it[0] == "version" }?.getOrNull(1)
            if (z.firstOrNull()?.get(0) != KOPF || version == null || !VERSIONSFORM.matches(version)) throw IOException(tr("Die Angaben zum Update sind nicht lesbar."))
            val dateien = z.filter { it[0] == "datei" && it.size == 5 }.associate { it[1] to Datei(it[2], it[3].toLongOrNull() ?: -1, it[4]) }
            if (dateien.values.any { !Regex("[A-Za-z0-9][A-Za-z0-9._-]*").matches(it.name) || it.groesse !in 1..GROESSTE }) throw IOException(tr("Die Angaben zum Update sind nicht lesbar."))
            return Update(version, dateien, z.filter { it[0].startsWith("neu-") && it.size == 2 }.groupBy({ it[0].removePrefix("neu-") }, { it[1] }))
        }
    }
}

/** Holt Updates von den Veröffentlichungen auf GitLab. Übertragen wird nichts als die Anfrage selbst. */
class Updatequelle(private val basis: String = UPDATE_ADRESSE) {
    private fun <T> offen(adresse: String, lesen: (HttpURLConnection) -> T): T? {
        val v = URI(adresse).toURL().openConnection() as HttpURLConnection
        v.connectTimeout = 10_000; v.readTimeout = 20_000; v.setRequestProperty("User-Agent", "YAShelf/$VERSION")
        try { val c = v.responseCode; if (c == 404) return null; if (c != 200) throw IOException(tr("{0} antwortet mit {1}", v.url.host, c)); return lesen(v) } finally { v.disconnect() } }
    private fun klein(name: String) = offen("$basis/permalink/latest/downloads/$name") { v -> v.inputStream.use { s -> val aus = java.io.ByteArrayOutputStream(); val p = ByteArray(8192)
        while (true) { val n = s.read(p); if (n < 0) break; aus.write(p, 0, n); if (aus.size() > 100_000) throw IOException(tr("Die Angaben zum Update sind nicht lesbar.")) }; aus.toByteArray() } }
    /** Text und Unterschrift der neuesten Fassung; null = noch keine veröffentlicht. */
    fun neueste(): Pair<ByteArray, ByteArray>? { val t = klein("aktuell.txt") ?: return null; return t to (klein("aktuell.txt.sig") ?: throw IOException(tr("Die Unterschrift des Updates stimmt nicht. Es wird nicht benutzt."))) }

    /** Lädt nach [ziel] und prüft Größe und Prüfsumme; eine schon vollständige Datei bleibt. */
    fun laden(u: Update, d: Update.Datei, ziel: File, fortschritt: (Int) -> Unit = {}) {
        if (ziel.isFile && ziel.length() == d.groesse && summe(ziel) == d.sha256) return
        ziel.parentFile.mkdirs(); val tmp = File(ziel.parentFile, ".${ziel.name}.tmp"); val m = MessageDigest.getInstance("SHA-256"); var da = 0L
        try {
            offen("$basis/v${u.version}/downloads/${d.name}") { v -> v.inputStream.use { ein -> tmp.outputStream().use { aus -> val p = ByteArray(65536)
                while (true) { val n = ein.read(p); if (n < 0) break; da += n; if (da > d.groesse) break; aus.write(p, 0, n); m.update(p, 0, n); fortschritt((da * 100 / d.groesse).toInt()) }; aus.fd.sync() } } }
                ?: throw IOException(tr("{0} nicht gefunden", d.name))
            if (da != d.groesse || hex(m.digest()) != d.sha256) throw IOException(tr("{0} ist beschädigt angekommen. Bitte noch einmal versuchen.", d.name))
            if (!tmp.renameTo(ziel)) throw IOException(tr("Umbenennen nach {0} fehlgeschlagen", ziel))
        } finally { tmp.delete() }
    }
    private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }
    private fun summe(f: File) = MessageDigest.getInstance("SHA-256").let { m -> f.inputStream().use { s -> val p = ByteArray(65536); while (true) { val n = s.read(p); if (n < 0) break; m.update(p, 0, n) } }; hex(m.digest()) }
}
