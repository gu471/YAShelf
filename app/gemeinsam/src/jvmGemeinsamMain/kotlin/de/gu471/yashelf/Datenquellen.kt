package de.gu471.yashelf

import de.gu471.yashelf.sammlung.buecher.Buchdaten

/** Datenquelle je Sammlung; ohne Eintrag gibt man die Angaben von Hand ein. */
fun datenquelle(s: Sammlung): Datenquelle? = when (s.schluessel) {
    "buecher" -> Buchdaten()
    else -> null
}
