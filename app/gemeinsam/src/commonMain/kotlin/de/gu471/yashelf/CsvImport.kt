package de.gu471.yashelf

import de.gu471.yashelf.sprachen.SPALTEN
import de.gu471.yashelf.sprachen.Woerter

/** Kennung eines Eintrags im eigenen Export. Ohne sie würde aus einem in der Tabelle korrigierten Titel ohne Nummer ein zweites Stück. */
val KENNUNG = Feld("kennung", "YAShelf-ID")
/** Spalten fremder Apps, die kein Feld sind, aber etwas über eines sagen: „to-read“, „Owned?“, „deleted“. */
val LESESTATUS = Feld("lesestatus", "Lesestatus"); private val BESITZ = Feld("besitz", "Besitz"); private val ENTFERNT = Feld("entfernt", "Gelöscht")

/** [zeilen]: Nummer wie in der Tabellenkalkulation (Kopf = 1) und Zellen. */
class Tabelle(val kopf: List<String>, val zeilen: List<Pair<Int, List<String>>>)

/** Was ein Import tun würde; gespeichert wird erst mit `Quelle.einspielen`. [aenderungen]: vorhandener Eintrag und seine neuen Werte. */
class Importplan(val neu: List<Eintrag>, val aenderungen: List<Pair<Eintrag, Map<Feld, String>>>, val unveraendert: Int, /** Zeilen, die wegbleiben, mit Grund. */ val ausgelassen: List<String>, /** Einzelne Werte, die wegbleiben. */ val hinweise: List<String>,
                 /** Genre-Liste: Name und ob es ihn geben soll. */ val genreListe: Map<String, Boolean> = emptyMap()) {
    val leer get() = neu.isEmpty() && aenderungen.isEmpty()
    /** Ohne das Verworfene: (Kennung, Feld) für eine Angabe, (Kennung, null) für einen neuen Eintrag. */
    fun ohne(verworfen: Set<Pair<String, Feld?>>) = Importplan(neu.filter { (it.id to null) !in verworfen }, aenderungen.map { (e, w) -> e to w.filterKeys { (e.id to it) !in verworfen } }.filter { it.second.isNotEmpty() }, unveraendert, ausgelassen, hinweise)
}

/** Liest Tabellen anderer Programme und den eigenen Export ([alsCsv]). Ändert selbst nichts. */
object CsvImport {
    class Fehler(text: String) : Exception(text)
    private const val CP1252 = "€\u0081‚ƒ„…†‡ˆ‰Š‹Œ\u008DŽ\u008F\u0090‘’“”•–—˜™š›œ\u009DžŸ"

    /** UTF-8, UTF-16 mit Kennzeichen, sonst Windows-1252 (so speichert Excel). */
    fun text(d: ByteArray): String { fun b(i: Int) = d.getOrElse(i) { 0 }.toInt() and 0xff
        if (b(0) == 0x50 && b(1) == 0x4b || b(0) == 0xd0 && b(1) == 0xcf) throw Fehler(tr("Das ist keine CSV-Datei, sondern eine Tabelle von Excel oder LibreOffice. Dort bitte als CSV speichern."))
        if (b(0) == 0xff && b(1) == 0xfe || b(0) == 0xfe && b(1) == 0xff) { val g = b(0) == 0xfe; return buildString { for (i in 2 until d.size - 1 step 2) append((if (g) b(i) * 256 + b(i + 1) else b(i + 1) * 256 + b(i)).toChar()) } }
        if (d.any { it == 0.toByte() }) throw Fehler(tr("Das ist keine Textdatei."))
        return try { d.decodeToString(throwOnInvalidSequence = true).removePrefix("\uFEFF") } catch (e: CharacterCodingException) { buildString { for (x in d) { val c = x.toInt() and 0xff; append(if (c in 0x80..0x9f) CP1252[c - 0x80] else c.toChar()) } } } }

    /** Trennzeichen ist, was im Kopf am häufigsten vorkommt. Anführungszeichen mitten im Feld, die manche App nicht maskiert, bleiben Text. */
    fun tabelle(text: String): Tabelle {
        var t = text; var vorgabe: Char? = null
        if (t.startsWith("sep=", ignoreCase = true)) { vorgabe = t.getOrNull(4); t = t.substringAfter('\n', "") }
        var zitat = false; val anzahl = HashMap<Char, Int>()
        for (c in t) { if (c == '"') zitat = !zitat else if (!zitat) { if (c == '\n') break; if (c in ";\t,|") anzahl[c] = (anzahl[c] ?: 0) + 1 } }
        val trenner = vorgabe ?: ";\t,|".maxByOrNull { anzahl[it] ?: 0 }!!
        val zeilen = ArrayList<List<String>>(); var zeile = ArrayList<String>(); val z = StringBuilder(); var i = 0; zitat = false; var anfang = true
        fun feldEnde() { zeile.add(z.toString()); z.clear(); anfang = true }
        while (i < t.length) { val c = t[i]
            if (zitat) { if (c != '"') z.append(c) else { val n = t.getOrNull(i + 1)
                if (n == '"') { z.append('"'); i++ } else if (n == null || n == trenner || n == '\n' || n == '\r') zitat = false else z.append('"') } }
            else if (c == '"' && anfang) { zitat = true; anfang = false }
            else if (c == trenner) feldEnde()
            else if (c == '\n' || c == '\r') { if (c == '\r' && t.getOrNull(i + 1) == '\n') i++; feldEnde(); zeilen.add(zeile); zeile = ArrayList() }
            else { z.append(c); anfang = false }
            i++ }
        if (zitat) throw Fehler(tr("Die Tabelle ist beschädigt: Ein Anführungszeichen endet nicht."))
        if (z.isNotEmpty() || zeile.isNotEmpty()) { feldEnde(); zeilen.add(zeile) }
        val k = zeilen.indexOfFirst { r -> r.any { it.isNotBlank() } }; if (k < 0) throw Fehler(tr("Die Tabelle ist leer."))
        val kopf = zeilen[k].map { it.trim() }.dropLastWhile { it.isEmpty() }
        return Tabelle(kopf, zeilen.withIndex().drop(k + 1).filter { (_, r) -> r.any { it.isNotBlank() } }.map { it.index + 1 to it.value })
    }

    /** Felder, unter denen man für eine Spalte wählen kann. */
    fun ziele(s: Sammlung) = s.felder.filter { it !in INTERN } + listOfNotNull(LESESTATUS.takeIf { s.zustand != null })

    private fun namen(s: Sammlung): Map<String, Map<String, Feld>> { val alle = ziele(s) + LESESTATUS + BESITZ + ENTFERNT + KENNUNG
        val m = LinkedHashMap<String, HashMap<String, Feld>>()
        for (f in alle) for ((sprache, n) in f.namen) m.getOrPut(sprache) { HashMap() }[sortierForm(n)] = f
        for ((sprache, t) in SPALTEN) for (x in t.split(';', '\n')) { val (k, n) = x.trim().ifEmpty { null }?.split('=') ?: continue; val f = alle.firstOrNull { it.schluessel == k } ?: continue
            for (w in n.split('|')) m.getOrPut(sprache) { HashMap() }.getOrPut(sortierForm(w)) { f } }
        return m }

    /** Je Spalte das Feld, null = nicht erkannt. Die Sprache mit den meisten Treffern entscheidet bei mehrdeutigen Namen. */
    fun zuordnen(t: Tabelle, s: Sammlung): List<Feld?> { val kopf = t.kopf.map(::sortierForm); val n = namen(s).values.sortedByDescending { m -> kopf.count { it in m } }
        return kopf.map { k -> if (k.isEmpty()) null else n.firstNotNullOfOrNull { it[k] } } }

    private val WISSENSCHAFTLICH = Regex("""\d(?:[.,]\d+)?E\+?\d+""", RegexOption.IGNORE_CASE); private val NUMMER = Regex("""[\dXx][\dXx –-]{7,20}[\dXx]""")
    private val DREITEILIG = Regex("""(\d\d?)[/.-](\d\d?)[/.-](\d{4})(?:\D.*)?"""); private val JAHR = Regex("""(?<!\d)(?:1[4-9]|20)\d\d(?!\d)"""); private val ISO = Regex("""(\d{4})[-/.](\d\d?)[-/.](\d\d?)(?:\D.*)?""")

    /** Steht in der Spalte der Monat vorn? Entscheidet sich an Tagen über 12; null = nicht zu erkennen. Mit Punkten steht immer der Tag vorn. */
    private fun monatVorn(werte: List<String>): Boolean? { val p = werte.filter { '.' !in it }.mapNotNull { DREITEILIG.matchEntire(it) }
        val a = p.any { it.groupValues[1].toInt() > 12 }; val b = p.any { it.groupValues[2].toInt() > 12 }; return if (a == b) null else b }
    private fun tag(w: String, monatVorn: Boolean?): String? { ISO.matchEntire(w)?.let { m -> return datumLesen(m.groupValues.drop(1).joinToString("-")) }
        val (a, b, j) = (DREITEILIG.matchEntire(w) ?: return null).destructured; val punkt = '.' in w; if (!punkt && monatVorn == null && a.toInt() != b.toInt()) return null
        return datumLesen(if (!punkt && monatVorn == true) "$j-$a-$b" else "$j-$b-$a") }

    /** „Adam, Eva“, „von Berg, Anna“: vor dem Komma genau ein Nachname, dahinter ein Rest. */
    private fun umgedreht(n: String): String? { val t = n.split(',').map { it.trim() }; if (t.size != 2 || t.any { it.isEmpty() }) return null; val v = t[0].split(' ')
        return if (v.dropLast(1).all { it[0].isLowerCase() }) "${t[1]} ${t[0]}" else null }

    /** [tabelleGilt]: auch gefüllte Felder überschreiben; sonst nur Lücken füllen. Leere Zellen löschen nie etwas, und ob ein vorhandener Eintrag ein Wunsch ist, ändert der Import nicht. */
    fun planen(t: Tabelle, spalten: List<Feld?>, bestand: Bestand, tabelleGilt: Boolean, heute: String): Importplan {
        val s = bestand.sammlung; val eigene = KENNUNG in spalten; val neu = ArrayList<Eintrag>(); val aenderungen = ArrayList<Pair<Eintrag, Map<Feld, String>>>(); var gleich = 0; val aus = ArrayList<String>(); val hinweise = ArrayList<String>()
        fun spalte(i: Int) = t.zeilen.mapNotNull { (_, z) -> z.getOrNull(i)?.trim()?.ifEmpty { null } }
        val monat = spalten.indices.filter { spalten[it]?.art == Art.DATUM }.associateWith { monatVorn(spalte(it)) }
        // „Adam, Eva“ ist nur dann eine Person und nicht zwei, wenn fast die ganze Spalte so aussieht
        val nachnameVorn = if (eigene) emptySet() else spalten.indices.filter { spalten[it] != null && spalten[it] == s.personen && spalte(it).let { w -> w.isNotEmpty() && w.count { x -> umgedreht(x) != null } * 10 >= w.size * 8 } }.toSet()
        val genres = s.genres.flatMap { g -> (UEBERSETZUNGEN.values.mapNotNull { it[g] } + g).map { sortierForm(it) to g } }.toMap() + s.genreWoerter
        val nachId = bestand.alle.associateBy { it.id }; val nachNummer = bestand.alle.filter { s.nummer(it).isNotEmpty() }.associateBy { s.nummer(it) }
        fun formen(e: Eintrag) = setOf(sortierForm(e.titel), sortierForm(e.titel + " " + e.untertitel)) - ""
        fun verzeichnis(l: List<Eintrag>) = HashMap<String, MutableList<Eintrag>>().apply { l.forEach { e -> formen(e).forEach { getOrPut(it) { ArrayList() }.add(e) } } }
        val titelDa = verzeichnis(bestand.alle); val titelNeu = verzeichnis(emptyList()); val benutzt = HashSet<String>()
        fun gleicher(v: Map<String, List<Eintrag>>, e: Eintrag) = Liste.andereAusgabe(formen(e).flatMap { v[it].orEmpty() }.distinct().filter { (s.nummer(e).isEmpty() || s.nummer(it).isEmpty()) && (e.band.isEmpty() || it.band.isEmpty() || e.band == it.band) }, e, s)

        zeilen@ for ((nr, z) in t.zeilen) {
            fun weg(grund: String) { aus.add(tr("Zeile {0}: {1}", nr, grund)) }
            if (z.drop(t.kopf.size).any { it.isNotBlank() }) { weg(tr("mehr Zellen als Spalten")); continue }
            val w = LinkedHashMap<Feld, String>(); val roh = HashMap<Feld, String>(); val status = HashSet<String>(); var besitz = false; var kennung = ""; var nummer = ""; var unlesbar: String? = null; var nummerUnklar: String? = null
            for ((i, f) in spalten.withIndex()) { val r = z.getOrNull(i)?.trim()?.ifEmpty { null } ?: continue; if (f == null) continue
                val x = if (HOCHKOMMA.containsMatchIn(r)) r.drop(1) else r; val form = sortierForm(x).ifEmpty { x }
                fun text() = tr("Zeile {0}: {1} „{2}“ nicht verstanden, bleibt leer", nr, f.name, x.take(40))
                fun unklar() { hinweise.add(text()) }
                when {
                    f == KENNUNG -> kennung = x
                    f == LESESTATUS -> status += x.split(',', ';', '|').map(::sortierForm)
                    f == BESITZ -> if (form in Woerter.JA || (x.toIntOrNull() ?: 0) > 0) besitz = true
                    f == ENTFERNT -> if (form in Woerter.JA) { weg(tr("in der anderen App gelöscht")); continue@zeilen }
                    f == s.nummer -> if (nummer.isEmpty()) { val n = x.trim('=', '"', ' ')
                        nummer = s.nummerLesen(n) ?: NUMMER.findAll(n).firstNotNullOfOrNull { s.nummerLesen(it.value) } ?: (if (n.length == 9) s.nummerLesen("0$n") else null).orEmpty()   // Tabellen streichen führende Nullen
                        if (nummer.isEmpty() && WISSENSCHAFTLICH.matches(n)) unlesbar = tr("{0} ist zerstört ({1}). Die Spalte in der Tabelle als Text formatieren.", f.name, n)
                        else if (nummer.isEmpty() && n.count { it.isDigit() } >= 8 && n.none { it.isLetter() && it !in "xX" }) nummerUnklar = text() }
                    f.art == Art.LISTE -> { val teile = when { x.any { it in "|;\n" } -> x.split('|', ';', '\n').map { if (f == s.personen) umgedreht(it) ?: it else it }; i in nachnameVorn -> listOf(umgedreht(x) ?: x); else -> x.split(',') }
                        val sauber = teile.map { it.trim().replace(Regex("""\s+"""), " ") }.filter { it.isNotEmpty() && (f != Feld.TAGS || eigene || sortierForm(it) !in Woerter.KEIN_TAG) }.map { if (f == Feld.GENRES) genres[sortierForm(it)] ?: it else it }
                        if (f !in w) roh[f] = x else roh.remove(f); w[f] = (w[f].orEmpty().alsListe() + sauber).distinct().alsText() }
                    f.art == Art.MEHRZEILIG -> { val sauber = if ('<' in x) x.replace(Regex("""<br\s*/?>|</p>""", RegexOption.IGNORE_CASE), "\n").replace(Regex("""</?(?:b|i|u|p|em|strong|span|div|a|blockquote)(?:\s[^>]*)?>""", RegexOption.IGNORE_CASE), "").trim() else x
                        w[f] = if (f == Feld.ANMERKUNG && f in w) w[f] + "\n\n" + sauber else w[f] ?: sauber.replace("\r\n", "\n") }
                    f.art == Art.JA_NEIN -> if (form in Woerter.JA || f == s.zustand?.feld && form in Woerter.GELESEN) w[f] = "ja" else if (form in Woerter.NEIN) w.getOrPut(f) { "" } else unklar()
                    f.art == Art.DATUM -> if (w[f].isNullOrEmpty()) (if (f == Feld.ERSCHIENEN && Regex("""\d{4}""").matches(x)) x else tag(x, monat[i]) ?: if (f == Feld.ERSCHIENEN) JAHR.findAll(x).singleOrNull()?.value else null)?.let { w[f] = it } ?: unklar()
                    f.art == Art.BEWERTUNG -> x.replace(',', '.').toDoubleOrNull().let { n -> if (n == null || n !in 0.0..5.0) unklar() else if (n > 0) w[f] = n.toString() }
                    f.art == Art.ZAHL -> (Regex("""\d[\d.,]*""").find(x)?.value?.replace(Regex("""[.,]\d{1,2}$"""), "")?.filter { it.isDigit() }?.toIntOrNull()?.takeIf { it > 0 })?.let { w[f] = it.toString() } ?: if (x != "0") unklar() else Unit
                    f !in w -> w[f] = x.replace(Regex("""\s+"""), " ")
                } }
            // Manche Tabellen haben mehrere Spalten dafür (ISBN, ISBN13): Eine gültige genügt
            if (nummer.isEmpty()) { unlesbar?.let { weg(it) }; if (unlesbar != null) continue; nummerUnklar?.let { hinweise.add(it) } }
            if (status.any { it in Woerter.GELESEN }) s.zustand?.let { w[it.feld] = "ja" }
            if (status.any { it in Woerter.BESITZ }) besitz = true
            if (Feld.REIHE !in w) w[Feld.TITEL]?.let { titel -> w += s.titelZerlegen(titel) }
            val e = Eintrag("", w.filterKeys { it in s.felder } + (s.nummer to nummer)); val titel = s.name(e)
            val alt = nachId[kennung] ?: nachNummer[nummer] ?: (if (nummer.isEmpty()) null else nachId[s.kennung(nummer)]) ?: gleicher(titelDa, e)
            if (alt != null) {
                if (!benutzt.add(alt.id)) { weg(tr("„{0}“ steht schon weiter oben", s.name(alt))); continue }
                if (nummer.isNotEmpty() && s.nummer(alt) != nummer) hinweise.add(if (s.nummer(alt).isEmpty()) tr("Zeile {0}: „{1}“ steht ohne {2} in der App. Dort „{2} nachtragen“ antippen.", nr, s.name(alt), s.nummer.name) else tr("Zeile {0}: andere {1} als in der App, bleibt wie dort", nr, s.nummer.name))
                fun anders(f: Feld, v: String) = f.ordnen(v) != alt[f] && f.ordnen(v).trim() != alt[f].trim() && !(f.art == Art.LISTE && roh[f] == alt.liste(f).joinToString(", "))
                val a = w.filter { (f, v) -> f in s.felder && f != s.nummer && f !in BESONDERE && (if (tabelleGilt) anders(f, v) else v.isNotEmpty() && alt[f].isEmpty()) }.mapValues { it.key.ordnen(it.value) }.toMutableMap()
                // Name und Tag gehören zusammen. Beim Lückenfüllen nicht: Eine alte Tabelle würde Zurückgegebenes wieder verleihen
                val name = w[Feld.VERLIEHEN_AN].orEmpty(); if (tabelleGilt && name.isNotEmpty() && !alt.wunsch) { val am = w[Feld.VERLIEHEN_AM] ?: alt.verliehenAm.ifEmpty { heute }
                    if (name != alt.verliehenAn || am != alt.verliehenAm) { a[Feld.VERLIEHEN_AN] = name; a[Feld.VERLIEHEN_AM] = am } }
                if (a.isEmpty()) gleich++ else aenderungen.add(alt to a); continue
            }
            if (e.titel.isEmpty() && nummer.isEmpty()) { weg(tr("weder Titel noch {0}", s.nummer.name)); continue }
            val vergeben = { id: String -> id in nachId || id in benutzt }
            val id = if (nummer.isNotEmpty()) s.kennung(nummer) else if (kennung.startsWith("${s.schluessel}-ohne-") && !vergeben(kennung)) kennung else s.kennungOhneNummer(e.titel, s.personen(e).joinToString(", ")).let { k -> if (!vergeben(k)) k else generateSequence(2) { it + 1 }.map { "$k-$it" }.first { !vergeben(it) } }
            if (id in benutzt || gleicher(titelNeu, e) != null) { weg(tr("„{0}“ steht schon weiter oben", titel)); continue }
            benutzt.add(id)
            val wunsch = w[Feld.WUNSCH] == "ja" || status.any { it in Woerter.WUNSCH } || !besitz && w[s.zustand?.feld] != "ja" && status.any { it in Woerter.VORGEMERKT }
            val verliehen = !wunsch && !w[Feld.VERLIEHEN_AN].isNullOrEmpty()
            val fertig = Eintrag(id, e.werte.mapValues { it.key.ordnen(it.value) } + mapOf(Feld.HINZUGEFUEGT to (w[Feld.HINZUGEFUEGT] ?: heute), Feld.WUNSCH to if (wunsch) "ja" else "",
                Feld.VERLIEHEN_AN to if (verliehen) w.getValue(Feld.VERLIEHEN_AN) else "", Feld.VERLIEHEN_AM to if (verliehen) w[Feld.VERLIEHEN_AM] ?: heute else ""))
            neu.add(fertig); formen(fertig).forEach { titelNeu.getOrPut(it) { ArrayList() }.add(fertig) }
        }
        return Importplan(neu, aenderungen, gleich, aus, hinweise)
    }
    private val BESONDERE = setOf(Feld.WUNSCH, Feld.VERLIEHEN_AN, Feld.VERLIEHEN_AM)
}
