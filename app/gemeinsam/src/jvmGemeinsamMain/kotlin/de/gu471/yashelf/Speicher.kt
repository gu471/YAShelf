package de.gu471.yashelf

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import java.io.File
import java.io.IOException

/**
 * Speicher eines Geräts (TECHNIK.md), ohne Verschlüsselung:
 * - Tagebuch `lokal/tagebuch-<gerät>.jsonl` (nicht synchronisiert): jede Eingabe landet sofort hier.
 * - Pakete `pakete/<gerät>-<von>-<bis>.jsonl` (gleicht ein beliebiges Programm ab): beim Schließen aus dem Tagebuch, danach unveränderlich.
 *   Jede Datei schreibt genau ein Gerät genau einmal → keine Konfliktkopien.
 */
class Speicher(lokal: File, private val pakete: File, val geraet: String, private val uhr: () -> Long = System::currentTimeMillis) {
    /** Welche Sammlung [laden], [setzen] und [bestand] zurückgeben; gespeichert werden alle in denselben Dateien. */
    var sammlung: Sammlung = SAMMLUNGEN.first()
    init {
        require(Regex("[a-z0-9]+").matches(geraet)) { "Gerätename „$geraet“: nur a–z und 0–9" }
        for (o in listOf(lokal, pakete)) if (!o.isDirectory && !o.mkdirs()) throw IOException(tr("Ordner {0} nicht anlegbar", o))
    }
    private val tagebuch = File(lokal, "tagebuch-$geraet.jsonl")
    private var alle: List<Aenderung> = emptyList()
    private var naechste = 1L
    /** Dateien, die beim letzten [laden] nicht lesbar waren (Name: Grund). */
    var probleme: List<String> = emptyList(); private set
    /** Eine Datei stammt von einer neueren App-Fassung → nichts speichern, bis die App aktualisiert ist. */
    var gesperrt = false; private set

    @Synchronized fun laden(): Bestand {
        val p = mutableListOf<String>(); val a = mutableListOf<Aenderung>(); gesperrt = false
        for (d in pakete.listFiles { f -> f.name.endsWith(".jsonl") && !f.name.startsWith(".") }.orEmpty().sortedBy { it.name }) {
            val m = PAKET.matchEntire(d.name)
            if (m == null) { p += tr("{0}: Name passt nicht (Konfliktkopie?)", d.name); continue }
            if (m.groupValues[1] == geraet) naechste = maxOf(naechste, m.groupValues[3].toLong() + 1)
            try { a += zeilen(d.readLines(), d.name) }
            catch (e: NeuereFassung) { gesperrt = true; p += "${d.name}: ${e.message}" }
            catch (e: Exception) { p += tr("{0}: nicht lesbar ({1})", d.name, e.message?.lineSequence()?.first()) }
        }
        a += tagebuchLesen()
        alle = a.distinctBy { it.geraet to it.nummer }   // Absturz zwischen Paket und Leeren des Tagebuchs
        naechste = maxOf(naechste, (alle.filter { it.geraet == geraet }.maxOfOrNull { it.nummer } ?: 0) + 1)
        probleme = p
        return Bestand.aus(alle, sammlung)
    }

    private fun merker(name: String) = File(tagebuch.parentFile, "gelesen-$name")
    /** Weggeklickte Hinweise merkt sich jedes Gerät für sich. */
    fun gelesen(name: String) = merker(name).exists()
    /** In der App gewählte Sprache, nur für dieses Gerät; null = wie das Gerät. */
    var sprache: String? get() = File(tagebuch.parentFile, "sprache").takeIf { it.isFile }?.readText()?.trim()?.ifEmpty { null }
        set(s) = File(tagebuch.parentFile, "sprache").writeText(s.orEmpty())
    fun gelesenSetzen(name: String) { merker(name).createNewFile() }

    /** Werte setzen: (Kennung, Feld, Wert). Steht sicher auf der Platte, wenn die Funktion zurückkehrt; wirft sonst. */
    @Synchronized fun setzen(eingaben: List<Triple<String, String, String>>): Bestand {
        check(!gesperrt) { tr("Daten einer neueren Fassung – erst die App aktualisieren") }
        val neu = eingaben.mapIndexed { i, (id, feld, wert) -> Aenderung(id, feld, wert, uhr(), geraet, naechste + i) }
        if (neu.isEmpty()) return Bestand.aus(alle, sammlung)
        val anfang = !tagebuch.exists()
        java.io.FileOutputStream(tagebuch, true).use { o ->
            if (anfang) o.write((KOPF + "\n").encodeToByteArray())
            o.write(neu.joinToString("") { zeile(it) + "\n" }.encodeToByteArray()); o.fd.sync()
        }
        naechste += neu.size; alle = alle + neu
        return Bestand.aus(alle, sammlung)
    }

    @Synchronized fun bestand(): Bestand = Bestand.aus(alle, sammlung)

    /** Neue Einträge speichern; schon vorhandene Kennungen werden übersprungen. Gibt die angelegten zurück. */
    fun anlegen(eintraege: List<Eintrag>): List<Eintrag> = einspielen(eintraege, emptyList())

    /** Wie [anlegen], dazu Änderungen an vorhandenen; alles in einem Zug, also ganz oder gar nicht. */
    @Synchronized fun einspielen(eintraege: List<Eintrag>, aenderungen: List<Pair<Eintrag, Map<Feld, String>>>, genreListe: Map<String, Boolean> = emptyMap(), merken: (Int) -> Letzte? = { null }): List<Eintrag> {
        val da = Bestand.aus(alle, sammlung).alle.map { it.id }.toSet()
        val neu = eintraege.filter { it.id !in da }.distinctBy { it.id }
        val bekannt = alle.map { it.id }.toSet()   // früher gelöscht: auch leere Werte schreiben, sonst scheint Altes durch
        val von = naechste
        setzen(neu.flatMap { b -> listOf(Triple(b.id, GELOESCHT, "")) + (if (sammlung == SAMMLUNGEN.first()) emptyList() else listOf(Triple(b.id, SAMMLUNG, sammlung.schluessel))) +
            sammlung.felder.map { it to b[it] }.filter { it.second.isNotEmpty() || b.id in bekannt }.map { Triple(b.id, it.first.schluessel, it.second) } } + aenderungen.flatMap { (e, w) -> w.map { Triple(e.id, it.key.schluessel, it.value) } } + genreListe.map { (g, da) -> Triple(sammlung.genreListe, g, if (da) "ja" else "") })
        merken(neu.size)?.let { l -> if (naechste > von) letzteDatei.writeText(listOf(von, naechste - 1, l.art, l.tag, l.neu, l.geaendert).joinToString("\t")) }
        return neu
    }

    /** Merkzettel nur für dieses Gerät: Nummern der letzten großen Änderung. Die alten Werte selbst stehen in den Paketen. */
    private val letzteDatei get() = File(tagebuch.parentFile, "letzte-aenderung.tsv")
    private fun letzteGelesen() = letzteDatei.takeIf { it.isFile }?.readText()?.trim()?.split('\t')?.takeIf { it.size == 6 && listOf(0, 1, 4, 5).all { i -> it[i].toLongOrNull() != null } }
    val letzte: Letzte? @Synchronized get() = letzteGelesen()?.let { Letzte(it[2], it[3], it[4].toInt(), it[5].toInt()) }

    /** Was [zuruecknehmen] täte, zum Ansehen vorher. */
    @Synchronized fun ruecknahmen(): List<Ruecknahme> { val z = letzteGelesen() ?: return emptyList(); val nummern = z[0].toLong()..z[1].toLong()
        val (meine, andere) = alle.partition { it.geraet == geraet && it.nummer in nummern }; val jetzt = Bestand.geltende(alle)
        // nur, was älter ist: Spätere Eingaben sind nicht „vorher“
        val je = meine.associateBy { it.id to it.feld }; val vorher = Bestand.geltende(andere.filter { a -> je[a.id to a.feld]?.let { Bestand.JUENGER.compare(a, it) < 0 } == true })
        val angelegt = meine.filter { it.feld == GELOESCHT }.map { it.id }.toSet()
        return angelegt.map { Ruecknahme(it, GELOESCHT, "", "", jetzt[it]?.get(GELOESCHT)?.wert == "ja") } + meine.filter { it.id !in angelegt }.map { Ruecknahme(it.id, it.feld,
            vorher[it.id]?.get(it.feld)?.wert ?: if (it.id == sammlung.genreListe && it.feld in sammlung.genres) "ja" else "", it.wert, jetzt[it.id]?.get(it.feld) !== it) } }   // vorgegebene Genres gibt es auch ohne Eingabe

    /** Die letzte große Änderung zurücknehmen: alte Werte neu schreiben, neu Angelegtes löschen. Was inzwischen jemand anders gesetzt hat, auch auf einem anderen Gerät, bleibt. */
    @Synchronized fun zuruecknehmen() { if (letzteGelesen() == null) return
        setzen(ruecknahmen().filter { !it.bleibt }.map { Triple(it.id, it.feld, if (it.feld == GELOESCHT) "ja" else it.vorher) })
        letzteDatei.delete() }

    /** [ziel] schreiben und [weg] löschen, in einem Zug. Ein schon vorhandenes Ziel bekommt nur, was sich ändert: Sonst überschriebe es neuere Eingaben anderer Geräte. */
    @Synchronized fun umziehen(ziel: Eintrag, weg: String) {
        val da = Bestand.aus(alle, sammlung).eintrag(ziel.id); val frueher = alle.any { it.id == ziel.id }
        val kopf = if (da != null) emptyList() else listOf(Triple(ziel.id, GELOESCHT, "")) + (if (sammlung == SAMMLUNGEN.first()) emptyList() else listOf(Triple(ziel.id, SAMMLUNG, sammlung.schluessel)))
        setzen(kopf + sammlung.felder.filter { if (da != null) da[it] != ziel[it] else frueher || ziel[it].isNotEmpty() }.map { Triple(ziel.id, it.schluessel, ziel[it]) } + Triple(weg, GELOESCHT, "ja"))
    }

    /** Beim Schließen: Tagebuch als Paket ablegen. Gibt den Dateinamen zurück, null = nichts Neues. */
    @Synchronized fun veroeffentlichen(): String? {
        val liste = tagebuchLesen(); if (liste.isEmpty()) return null
        val ziel = File(pakete, "$geraet-${liste.minOf { it.nummer }}-${liste.maxOf { it.nummer }}.jsonl")
        if (!ziel.exists()) {
            val tmp = File(pakete, ".${ziel.name}.tmp")
            tmp.outputStream().use { it.write((listOf(KOPF) + liste.map(::zeile)).joinToString("\n", postfix = "\n").encodeToByteArray()); it.fd.sync() }
            if (!tmp.renameTo(ziel)) { tmp.delete(); throw IOException(tr("Umbenennen nach {0} fehlgeschlagen", ziel)) }
        }
        if (!tagebuch.delete()) throw IOException(tr("{0} nicht löschbar", tagebuch))
        return ziel.name
    }

    /** Eine abgeschnittene letzte Zeile (Absturz mitten im Schreiben) wird entfernt, alles andere muss lesbar sein. */
    private fun tagebuchLesen(): List<Aenderung> {
        if (!tagebuch.exists()) return emptyList()
        val text = tagebuch.readText()
        if (text.isNotEmpty() && !text.endsWith("\n")) {
            System.err.println("[speicher] unvollständige letzte Zeile im Tagebuch entfernt")
            java.io.RandomAccessFile(tagebuch, "rw").use { it.setLength(text.substringBeforeLast('\n', "").let { s -> if (s.isEmpty()) 0 else s.encodeToByteArray().size + 1 }.toLong()) }
        }
        val z = tagebuch.readLines()
        if (z.isEmpty()) { tagebuch.delete(); return emptyList() }
        return zeilen(z, tagebuch.name)
    }

    class NeuereFassung(text: String) : Exception(text)

    companion object {
        const val FORMAT = 1
        private const val KOPF = """{"format":$FORMAT,"hinweis":"YAShelf: je Zeile eine Eingabe (Buch, Feld, Wert, Zeit in ms, Gerät, laufende Nummer)"}"""
        private val PAKET = Regex("([a-z0-9]+)-([0-9]+)-([0-9]+)\\.jsonl")

        private fun zeile(a: Aenderung) = buildJsonObject {
            put("id", a.id); put("feld", a.feld); put("wert", a.wert); put("zeit", a.zeit); put("geraet", a.geraet); put("nummer", a.nummer)
        }.toString()

        private fun zeilen(z: List<String>, name: String): List<Aenderung> {
            val f = z.firstOrNull()?.let { Json.parseToJsonElement(it).jsonObject["format"]?.jsonPrimitive?.long } ?: throw IOException(tr("Kopfzeile fehlt in {0}", name))
            if (f > FORMAT) throw NeuereFassung(tr("Format {0}, diese App kennt {1}", f, FORMAT))
            return z.drop(1).filter { it.isNotBlank() }.map { Json.parseToJsonElement(it).jsonObject }.map { o: JsonObject ->
                fun t(k: String) = o.getValue(k).jsonPrimitive
                Aenderung(t("id").content, t("feld").content, t("wert").content, t("zeit").long, t("geraet").content, t("nummer").long)
            }
        }

        /** Kurzer Name für Dateinamen: nur Kleinbuchstaben und Ziffern. Später nicht ändern, daran hängen die laufenden Nummern. */
        fun geraetename(name: String): String =
            name.trim().lowercase().filter { it in 'a'..'z' || it in '0'..'9' }
    }
}
