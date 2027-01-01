package de.gu471.yashelf

/** Ein gekoppeltes Gerät: [abdruck] = SHA-256 seines Zertifikats, [adresse] = wo es zuletzt erreichbar war (nur am Rechner). */
data class Kopplung(val abdruck: String, val name: String, val adresse: String = "")
