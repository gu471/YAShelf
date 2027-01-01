package de.gu471.yashelf.oberflaeche

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.gu471.yashelf.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Base64

/** Gemeinsamer Ablauf für Handy und Rechner; wie installiert wird, sagt das Gerät. [art]: Schlüssel der Datei in `aktuell.txt` (apk, tar, deb). */
abstract class Aktualisierung(private val einstellungen: Einstellungen, private val merker: File, private val art: String, private val ablage: File, private val quelle: Updatequelle = Updatequelle(),
                              private val zertifikat: String = UPDATE_ZERTIFIKAT, private val version: String = VERSION, private val heute: () -> String = { java.time.LocalDate.now().toString() }) : Updates {
    final override var suchen by mutableStateOf(einstellungen["updates-suchen"]?.let { it == "ja" }); private set
    final override var installieren by mutableStateOf(einstellungen["updates-installieren"] == "ja"); private set
    override var stand by mutableStateOf<Updatestand>(Updatestand.Ruhe); protected set
    private var gefunden: Update? = null

    override fun einstellen(suchen: Boolean, installieren: Boolean): String? = try { val i = suchen && installieren && kannInstallieren
        einstellungen.setzen("updates-suchen" to if (suchen) "ja" else "nein", "updates-installieren" to if (i) "ja" else "nein"); this.suchen = suchen; this.installieren = i; null } catch (e: java.io.IOException) { e.message ?: e.toString() }

    override suspend fun pruefen(vonHand: Boolean) {
        if (!vonHand && suchen != true || stand == Updatestand.Sucht || stand is Updatestand.Laedt || stand is Updatestand.Bereit) return
        try {
            // zwischen zwei Suchen den letzten Fund zeigen, sonst wäre er nach dem ersten Start des Tages weg
            if (!vonHand && einstellungen["updates-gesucht"] == heute()) zeigen(withContext(Dispatchers.IO) { gemerkt() }, false)
            else { stand = Updatestand.Sucht; val n = withContext(Dispatchers.IO) { quelle.neueste() }; val u = n?.let { Update.lesen(it.first, it.second, zertifikat) }
                withContext(Dispatchers.IO) { if (n != null) merken(n) }; einstellungen.setzen("updates-gesucht" to heute()); zeigen(u, true) }
        } catch (e: java.io.IOException) { System.err.println("[update] $e"); stand = if (vonHand) Updatestand.Fehler(tr("Suche nicht möglich: {0}", e.message)) else Updatestand.Ruhe; return }
        if (gefunden != null && !vonHand && installieren) laden()
    }
    private fun zeigen(u: Update?, gesucht: Boolean) { gefunden = u?.takeIf { Update.neuer(it.version, version) && art in it.dateien }
        stand = gefunden?.let { Updatestand.Neu(it.version, it.neuigkeiten()) } ?: if (gesucht) Updatestand.Aktuell else Updatestand.Ruhe }
    private fun merken(n: Pair<ByteArray, ByteArray>) { merker.parentFile.mkdirs(); merker.writeText(Base64.getEncoder().encodeToString(n.first) + "\n" + Base64.getEncoder().encodeToString(n.second)) }
    private fun gemerkt(): Update? = merker.takeIf { it.isFile }?.readLines()?.takeIf { it.size == 2 }?.let { z -> runCatching { Update.lesen(Base64.getDecoder().decode(z[0]), Base64.getDecoder().decode(z[1]), zertifikat) }.getOrNull() }

    override suspend fun laden() { val u = gefunden ?: return; if (stand is Updatestand.Laedt) return; val d = u.dateien.getValue(art); val ziel = File(ablage, d.name)
        stand = Updatestand.Laedt(u.version, 0)
        stand = try { withContext(Dispatchers.IO) { quelle.laden(u, d, ziel) { p -> if ((stand as? Updatestand.Laedt)?.prozent != p) stand = Updatestand.Laedt(u.version, p) }; vorbereiten(ziel, u.version) } }
            catch (e: java.io.IOException) { e.printStackTrace(); Updatestand.Fehler(tr("Update nicht geladen: {0}", e.message)) } }

    /** Die geprüfte Datei zum Installieren bereitlegen. */
    protected abstract fun vorbereiten(datei: File, version: String): Updatestand.Bereit
}
