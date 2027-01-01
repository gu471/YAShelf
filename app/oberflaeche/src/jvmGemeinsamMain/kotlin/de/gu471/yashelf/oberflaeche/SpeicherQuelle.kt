package de.gu471.yashelf.oberflaeche

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.gu471.yashelf.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger

/** [Quelle] über [Speicher] und [Datenquelle]; für Linux und Android. Cover: unveränderliche Dateien `<kennung>-<prüfsumme>.jpg`. */
class SpeicherQuelle(val speicher: Speicher, private val cover: File, private val daten: Datenquelle? = datenquelle(speicher.sammlung),
                     private val heute: () -> String = { java.time.LocalDate.now().toString() }) : Quelle {
    init { speicher.sprache?.let(Sprache::waehlen) }   // vor allem anderen, was Texte bildet
    override var bestand by mutableStateOf(speicher.laden()); private set
    override var meldung by mutableStateOf(meldungText()); private set
    private fun meldungText() = speicher.probleme.takeIf { it.isNotEmpty() }?.let { (if (speicher.gesperrt) tr("App veraltet, Eingabe gesperrt. ") else "") + tr("Nicht gelesen: ") + it.joinToString("; ") }

    override var netzHinweisOffen by mutableStateOf(speicher.sammlung.ausDemNetz && !speicher.gelesen("netz")); private set
    override fun netzHinweisGelesen() { sicher { speicher.gelesenSetzen("netz") }; netzHinweisOffen = false }

    override var sprache by mutableStateOf(speicher.sprache); private set
    override fun spracheSetzen(kuerzel: String?) = sicher { speicher.sprache = kuerzel; sprache = kuerzel; Sprache.waehlen(kuerzel); meldung = meldungText() }

    private fun sicher(f: () -> Unit): String? = try { f(); null } catch (e: Exception) { e.printStackTrace(); e.message ?: e.toString() }
    override fun setzen(id: String, werte: Map<Feld, String>) = sicher { bestand = speicher.setzen(werte.map { Triple(id, it.key.schluessel, it.value) }) }
    override fun genreAnlegen(name: String) = sicher { bestand = speicher.setzen(listOf(Triple(sammlung.genreListe, name.trim(), "ja"))) }
    override fun loeschen(id: String) = sicher { bestand = speicher.setzen(listOf(Triple(id, GELOESCHT, "ja"))) }
    override val datumHeute get() = heute()
    override fun neuLaden() { bestand = speicher.laden(); meldung = meldungText() }
    override suspend fun coverSetzen(id: String, bild: ByteArray?) = bildSetzen(id, bild, Feld.COVER, id)
    override suspend fun textfotoSetzen(id: String, bild: ByteArray) = bildSetzen(id, bild, Feld.TEXTFOTO, "$id-text")
    private suspend fun bildSetzen(id: String, bild: ByteArray?, feld: Feld, name: String): String? = try {
        setzen(id, if (bild == null) mapOf(feld to "", Feld.GESUCHT to "") else mapOf(feld to withContext(Dispatchers.IO) { bildSpeichern(name, bild) }))
    } catch (e: java.io.IOException) { e.printStackTrace(); e.message ?: e.toString() }
    override suspend fun bild(datei: String): ByteArray? = withContext(Dispatchers.IO) { File(cover, File(datei).name).takeIf { it.isFile }?.readBytes() }

    private fun bildSpeichern(id: String, d: ByteArray): String {
        val name = "$id-" + MessageDigest.getInstance("SHA-256").digest(d).take(4).joinToString("") { "%02x".format(it) } + if (d[0] == 0x89.toByte()) ".png" else ".jpg"
        val ziel = File(cover, name); if (ziel.exists()) return name
        if (!cover.isDirectory && !cover.mkdirs()) throw java.io.IOException(tr("Ordner {0} nicht anlegbar", cover))
        val tmp = File(cover, ".$name.tmp"); tmp.outputStream().use { it.write(d); it.fd.sync() }
        if (!tmp.renameTo(ziel)) { tmp.delete(); throw java.io.IOException(tr("Umbenennen nach {0} fehlgeschlagen", ziel)) }
        return name
    }

    override fun erhalten(id: String) = setzen(id, mapOf(Feld.WUNSCH to "", Feld.HINZUGEFUEGT to heute()))
    private fun schonDa(e: Eintrag) = if (e.wunsch) tr("Steht auf deiner Wunschliste: {0}", sammlung.name(e)) else tr("Schon vorhanden: {0}", sammlung.name(e))

    override suspend fun anlegen(nummer: String, wunsch: Boolean): Quelle.Ergebnis {
        val art = sammlung.nummer.name; val nr = sammlung.nummerLesen(nummer) ?: return Quelle.Ergebnis(tr("„{0}“ ist keine gültige {1}.", nummer, art))
        bestand.alle.firstOrNull { sammlung.nummer(it) == nr }?.let { return Quelle.Ergebnis(schonDa(it), it.id) }
        val id = sammlung.kennung(nr)
        // erst die Nummer sichern, dann suchen: ohne Netz oder bei Abbruch ist das Stück trotzdem erfasst
        sicher { speicher.anlegen(listOf(Eintrag(id, mapOf(sammlung.nummer to nr, Feld.HINZUGEFUEGT to heute(), Feld.WUNSCH to if (wunsch) "ja" else "")))); bestand = speicher.bestand() }?.let { return Quelle.Ergebnis(tr("Nicht gespeichert: {0}", it)) }
        val fehler = einesErgaenzen(bestand.alle.first { it.id == id }).fehler
        val b = bestand.alle.firstOrNull { it.id == id }; val titel = b?.titel.orEmpty()
        if (b != null && Liste.doppelt(bestand.gleicheListe(b), b, sammlung) != null) return Quelle.Ergebnis(tr("Angelegt: {0}. Steht auch ohne {1} in der App: öffnen und zusammenführen.", titel, art), id, doppelt = true)
        // dasselbe Werk auf der jeweils anderen Liste: nur sagen, nichts verschieben
        if (b != null && titel.isNotEmpty() && Liste.andereAusgabe(if (wunsch) bestand.eintraege else bestand.wuensche, b, sammlung) != null)
            return Quelle.Ergebnis(if (wunsch) tr("Vorgemerkt: {0}. Eine andere Ausgabe hast du schon.", titel) else tr("Angelegt: {0}. Eine andere Ausgabe steht auf deiner Wunschliste.", titel), id, doppelt = true)
        return Quelle.Ergebnis(when { titel.isNotEmpty() -> if (wunsch) tr("Vorgemerkt: {0}", titel) else tr("Angelegt: {0}", titel); fehler != null -> tr("{0} gespeichert, aber keine Verbindung ({1}). Später „Fehlendes laden“.", art, fehler)
            daten == null -> tr("{0} gespeichert. Bitte von Hand ausfüllen.", art); else -> tr("{0} gespeichert, aber keine Quelle kennt sie. Bitte von Hand ausfüllen.", art) }, id)
    }

    override suspend fun anlegenOhneNummer(eintrag: Eintrag, trotzdem: Boolean): Quelle.Ergebnis {
        if (eintrag.titel.isBlank()) return Quelle.Ergebnis(tr("Der Titel darf nicht leer sein."))
        val da = bestand.alle.firstOrNull { it.id == eintrag.id } ?: Liste.andereAusgabe(bestand.alle, eintrag, sammlung)
        if (da != null && !trotzdem) return Quelle.Ergebnis(schonDa(da), da.id, doppelt = true)
        val vergeben = bestand.alle.map { it.id }.toSet()
        val id = if (eintrag.id !in vergeben) eintrag.id else (2..99).map { "${eintrag.id}-$it" }.first { it !in vergeben }
        sicher { speicher.anlegen(listOf(Eintrag(id, eintrag.werte + (Feld.HINZUGEFUEGT to heute())))); bestand = speicher.bestand() }?.let { return Quelle.Ergebnis(tr("Nicht gespeichert: {0}", it)) }
        return Quelle.Ergebnis(tr("Angelegt: {0}", eintrag.titel), id)
    }

    override var letzte by mutableStateOf(speicher.letzte); private set
    override suspend fun einspielen(plan: Importplan, art: String) = sicher { try { speicher.einspielen(plan.neu, plan.aenderungen, plan.genreListe) { neu -> Letzte(art, heute(), neu, plan.aenderungen.size) } } finally { bestand = speicher.bestand(); letzte = speicher.letzte } }
    override fun ruecknahmen() = speicher.ruecknahmen()
    override suspend fun zuruecknehmen() = sicher { try { speicher.zuruecknehmen() } finally { bestand = speicher.bestand(); letzte = speicher.letzte } }
    override fun zurueckholen(id: String) = sicher { bestand = speicher.setzen(listOf(Triple(id, GELOESCHT, ""))) }

    override suspend fun nummerNachtragen(id: String, nummer: String): Quelle.Ergebnis {
        val art = sammlung.nummer.name; val nr = sammlung.nummerLesen(nummer) ?: return Quelle.Ergebnis(tr("„{0}“ ist keine gültige {1}.", nummer, art))
        bestand.alle.firstOrNull { sammlung.nummer(it) == nr }?.let { return Quelle.Ergebnis(tr("Diese {0} hat schon: {1}", art, it.titel.ifEmpty { nr }), it.id, doppelt = true) }
        val b = bestand.alle.firstOrNull { it.id == id } ?: return Quelle.Ergebnis(tr("{0} nicht gefunden", sammlung.einzahl)); val neu = Eintrag(sammlung.kennung(nr), b.werte + (sammlung.nummer to nr) - Feld.GESUCHT)
        sicher { speicher.umziehen(neu, id); bestand = speicher.bestand() }?.let { return Quelle.Ergebnis(tr("Nicht gespeichert: {0}", it)) }
        return Quelle.Ergebnis("", neu.id)
    }
    override fun zusammenfuehren(bleibt: String, weg: String): String? { val a = bestand.alle.firstOrNull { it.id == bleibt }; val b = bestand.alle.firstOrNull { it.id == weg }
        if (a == null || b == null || a.id == b.id) return tr("{0} nicht gefunden", sammlung.einzahl)
        return sicher { speicher.umziehen(sammlung.zusammengefuehrt(a, b), b.id); bestand = speicher.bestand() } }

    override suspend fun nachschlagen(nummer: String) = withContext(Dispatchers.IO) { daten?.suchen(nummer, mitBild = false, mitText = false)?.eintrag?.takeIf { it.titel.isNotEmpty() } }

    override suspend fun ausgaben(titel: String, person: String) = withContext(Dispatchers.IO) { daten?.ausgaben(titel, person) ?: Datenquelle.Ausgaben(emptyList()) }.let { a -> Datenquelle.Ausgaben(a.treffer.map { Liste.reiheAngleichen(bestand.alle, it) }, a.fehler) }

    private class Ergaenzt(val felder: Set<Feld> = emptySet(), val fehler: String? = null, val gedrosselt: Boolean = false)

    /** Sucht nur, was fehlt. [angaben] = false: die Nationalbibliothek nicht fragen (gedrosselt), nur ein Cover holen. */
    private suspend fun einesErgaenzen(b: Eintrag, angaben: Boolean = true): Ergaenzt = if (daten == null) Ergaenzt() else try {
        val f = withContext(Dispatchers.IO) { daten.suchen(sammlung.nummer(b), mitBild = b.cover.isEmpty(), mitAngaben = angaben && sammlung.angabenFehlen(b), mitText = b.beschreibung.isEmpty()) }
        // Stand von jetzt, nicht von vor dem Laden: inzwischen Eingegebenes bleibt
        val alt = bestand.alle.firstOrNull { it.id == b.id }
        if (alt == null) Ergaenzt() else {
            val bild = f.bild?.takeIf { alt.cover.isEmpty() }?.let { withContext(Dispatchers.IO) { bildSpeichern(b.id, it) } }
            val fund = Liste.reiheAngleichen(bestand.alle, f.eintrag); val neu = sammlung.ergaenzt(alt, if (bild != null) fund.mit(Feld.COVER, bild) else fund)
            // Nur eine vollständige, störungsfreie Suche zählt als „gesucht“; sonst bleibt der Eintrag für das nächste Mal vorgemerkt
            val fertig = angaben && f.fehler.isEmpty() && sammlung.fehlt(neu).isNotEmpty()
            val werte = sammlung.felder.filter { neu[it] != alt[it] }.associateWith { neu[it] } + if (fertig && alt.gesucht != heute()) mapOf(Feld.GESUCHT to heute()) else emptyMap()
            val fehler = if (werte.isEmpty()) null else setzen(b.id, werte)?.let { tr("nicht gespeichert: {0}", it) }
            Ergaenzt(if (fehler == null) werte.keys else emptySet(), fehler ?: f.fehler.firstOrNull(), f.gedrosselt)
        }
    } catch (e: java.io.IOException) { e.printStackTrace(); Ergaenzt(fehler = e.message ?: e.toString()) }

    override suspend fun ergaenzen(ids: List<String>, fortschritt: (Int, Int) -> Unit): Quelle.Ergebnis = coroutineScope {
        val fertig = AtomicInteger(); val grenze = Semaphore(2); val gedrosselt = java.util.concurrent.atomic.AtomicBoolean()
        val offen = bestand.alle.filter { it.id in ids && sammlung.ergaenzbar(it) }
        if (offen.isEmpty()) return@coroutineScope Quelle.Ergebnis(tr("Es fehlt nichts."))
        fortschritt(0, offen.size)
        val funde = offen.map { b -> async { grenze.withPermit {
            // nach der ersten Absage nicht weiter anklopfen, sonst dauert die Sperre länger
            val e = if (gedrosselt.get() && sammlung.angabenFehlen(b)) einesErgaenzen(b, false).let { Ergaenzt(it.felder, it.fehler ?: "gedrosselt", true) } else einesErgaenzen(b)
            if (e.gedrosselt) gedrosselt.set(true)
            fortschritt(fertig.incrementAndGet(), offen.size); e } } }.awaitAll()
        fun zahl(f: Feld) = funde.count { f in it.felder }
        val fehler = funde.mapNotNull { it.fehler }.sortedBy { it == "gedrosselt" }
        Quelle.Ergebnis(tr("{0} Beschreibungen, {1} Cover und {2} Genres ergänzt ({3} {4} geprüft).", zahl(Feld.BESCHREIBUNG), zahl(Feld.COVER), zahl(Feld.GENRES), offen.size, sammlung.mehrzahl) +
            if (fehler.isEmpty()) "" else " " + tr("Bei {0} gab es Fehler ({1}).", fehler.size, tr(fehler.first())))
    }
}
