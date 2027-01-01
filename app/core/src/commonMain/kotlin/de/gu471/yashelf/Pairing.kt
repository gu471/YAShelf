package de.gu471.yashelf

/** A paired device: [fingerprint] = SHA-256 of its certificate, [address] = where it was last reachable (on the computer only). */
data class Pairing(val fingerprint: String, val name: String, val address: String = "")
