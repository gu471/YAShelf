package de.gu471.yashelf.oberflaeche

import de.gu471.yashelf.*

/** Zugriff der Oberfläche auf Daten und Netz. Funktionen mit Text als Ergebnis: Fehlermeldung, null = gespeichert. */
interface Quelle {
    /** Die gerade gezeigte Sammlung. */
    val sammlung: Sammlung get() = bestand.sammlung
    val bestand: Bestand
    /** Dauerhafter Hinweis (unlesbare Dateien, gesperrt). */
    val meldung: String?
    /** Ist der Hinweis zu Inhalten aus dem Netz noch nicht weggeklickt? */
    val netzHinweisOffen: Boolean get() = false
    fun netzHinweisGelesen() {}
    /** Gewählte Sprache der Oberfläche als Kürzel; null = wie das Gerät. */
    val sprache: String? get() = null
    fun spracheSetzen(kuerzel: String?): String? = null
    /** Heutiger Tag, JJJJ-MM-TT. */
    val datumHeute: String
    fun setzen(id: String, werte: Map<Feld, String>): String?
    fun genreAnlegen(name: String): String?
    fun loeschen(id: String): String?
    /** Eigenes Bild als Cover (null = Cover entfernen; „Fehlendes laden“ holt dann wieder das aus dem Netz). */
    suspend fun coverSetzen(id: String, bild: ByteArray?): String?
    /** Foto der Beschreibung für die Texterkennung am Rechner ablegen. */
    suspend fun textfotoSetzen(id: String, bild: ByteArray): String?
    /** Dateien neu einlesen, z. B. nach dem Abgleich. */
    fun neuLaden()
    suspend fun bild(datei: String): ByteArray?
    /** Neuen Eintrag zur Nummer (ISBN …) anlegen, Angaben und Cover aus dem Netz. */
    suspend fun anlegen(nummer: String, wunsch: Boolean = false): Ergebnis
    /** Wunsch ist jetzt da: wandert von der Wunschliste zum Bestand. Passiert nur auf Knopfdruck, nie beim Scannen. */
    fun erhalten(id: String): String? = setzen(id, mapOf(Feld.WUNSCH to ""))
    /** Nur nachsehen, nichts speichern; null = nicht gefunden oder kein Netz. */
    suspend fun nachschlagen(nummer: String): Eintrag?
    /** Nach Titel und Person suchen, wenn keine Quelle die Nummer kennt; speichert nichts. */
    suspend fun ausgaben(titel: String, person: String): Datenquelle.Ausgaben = Datenquelle.Ausgaben(emptyList())
    /** Leere Felder und fehlende Cover aus dem Netz füllen; [fortschritt] bekommt (fertig, gesamt). */
    suspend fun ergaenzen(ids: List<String>, fortschritt: (Int, Int) -> Unit): Ergebnis
    /** Eintrag ohne Nummer anlegen. Gibt es Titel und Person schon, passiert nichts ([Ergebnis.doppelt]), außer mit [trotzdem]. */
    suspend fun anlegenOhneNummer(eintrag: Eintrag, trotzdem: Boolean = false): Ergebnis = Ergebnis("")
    /** Eintrag ohne Nummer bekommt eine, zieht dafür auf deren Kennung um ([Ergebnis.id]). Aus dem Netz holt das noch nichts. Hat schon ein anderer diese Nummer: [Ergebnis.doppelt] mit dessen Kennung, nichts geändert. */
    suspend fun nummerNachtragen(id: String, nummer: String): Ergebnis = Ergebnis("")
    /** Viele Einträge auf einmal speichern, ganz oder gar nicht. [art] wie in [Letzte]; es ist danach die [letzte]. */
    suspend fun einspielen(plan: Importplan, art: String = "import"): String? = null
    /** Was sich mit [zuruecknehmen] zurücknehmen lässt. */
    val letzte: Letzte? get() = null
    fun ruecknahmen(): List<Ruecknahme> = emptyList()
    suspend fun zuruecknehmen(): String? = null
    /** Gelöschtes wieder zeigen, siehe [Bestand.geloescht]. */
    fun zurueckholen(id: String): String? = null
    /** Siehe [zusammengefuehrt]; [weg] wird gelöscht. */
    fun zusammenfuehren(bleibt: String, weg: String): String? = null
    /** [doppelt]: dasselbe Stück steht schon da, mit anderer oder ohne Nummer. */
    data class Ergebnis(val meldung: String, val id: String? = null, val doppelt: Boolean = false)
}
