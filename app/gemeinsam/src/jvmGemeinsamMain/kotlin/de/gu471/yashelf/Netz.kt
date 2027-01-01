package de.gu471.yashelf

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI

/** Holt eine Adresse; null = gibt es nicht (404). Wirft [IOException] bei Netzfehlern. */
fun interface Netz { fun holen(adresse: String): ByteArray? }

object EchtesNetz : Netz {
    /** Open Library bittet um höchstens eine Abfrage je Sekunde und 100 Titelbilder in fünf Minuten, K10plus nennt keine Grenze: Mindestabstand in ms je Server. */
    private val ABSTAND = mapOf("openlibrary.org" to 1000L, "covers.openlibrary.org" to 3000L, "sru.k10plus.de" to 500L); private val frei = HashMap<String, Long>()
    private fun drosseln(server: String) { val a = ABSTAND[server] ?: return; val jetzt = System.currentTimeMillis()
        val dran = synchronized(frei) { maxOf(jetzt, frei[server] ?: 0).also { frei[server] = it + a } }
        if (dran > jetzt) Thread.sleep(dran - jetzt) }
    override fun holen(adresse: String): ByteArray? {
        drosseln(URI(adresse).host)
        val v = URI(adresse).toURL().openConnection() as HttpURLConnection
        v.connectTimeout = 10_000; v.readTimeout = 20_000; v.setRequestProperty("User-Agent", "YAShelf/$VERSION")
        try {
            val c = v.responseCode
            if (c == 404) return null
            if (c == 429) throw IOException(tr("{0} nimmt gerade keine weiteren Abfragen an (429), bitte in einigen Minuten noch einmal", v.url.host))
            if (c != 200) throw IOException(tr("{0} antwortet mit {1}", v.url.host, c))
            return v.inputStream.use { it.readBytes() }
        } finally { v.disconnect() }
    }
}
