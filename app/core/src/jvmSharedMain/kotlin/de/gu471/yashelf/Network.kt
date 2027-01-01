package de.gu471.yashelf

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI

/** Fetches an address; null = does not exist (404). Throws [IOException] on network errors. */
fun interface Network { fun fetch(address: String): ByteArray? }

object RealNetwork : Network {
    /** Open Library asks for at most one request per second and 100 cover images in five minutes, K10plus states no limit: minimum interval in ms per server. */
    private val SPACING = mapOf("openlibrary.org" to 1000L, "covers.openlibrary.org" to 3000L, "sru.k10plus.de" to 500L); private val vacant = HashMap<String, Long>()
    private fun throttle(server: String) { val a = SPACING[server] ?: return; val nowTime = System.currentTimeMillis()
        val slot = synchronized(vacant) { maxOf(nowTime, vacant[server] ?: 0).also { vacant[server] = it + a } }
        if (slot > nowTime) Thread.sleep(slot - nowTime) }
    override fun fetch(address: String): ByteArray? {
        throttle(URI(address).host)
        val v = URI(address).toURL().openConnection() as HttpURLConnection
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
