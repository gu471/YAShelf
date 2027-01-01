package de.gu471.yashelf

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import de.gu471.yashelf.oberflaeche.WlanAbgleich
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.concurrent.Executors

/** Nimmt Abgleiche an, solange die App zu sehen ist ([sichtbar]) und es jemanden gibt, mit dem sie gekoppelt ist oder wird. */
class WlanAmHandy(c: Context, lokal: File, private val ordner: Map<String, File>, private val vorher: () -> Unit, private val nachher: (String, Int, Int) -> Unit,
                  override val kamera: @Composable (Modifier, (String) -> Unit) -> Unit) : WlanAbgleich {
    override var kopplungen by mutableStateOf(emptyList<Kopplung>()); private set
    private val gekoppelt = Kopplungen(File(lokal, "wlan-kopplungen.tsv")) { kopplungen = it }.also { kopplungen = it.alle }
    private val ausweis by lazy { Ausweis.laden(File(lokal, "wlan-ausweis.p12")) }
    private val nsd = c.getSystemService(NsdManager::class.java); private val faden = Executors.newSingleThreadExecutor()
    private var dienst: WlanHandy? = null; private var ansage: NsdManager.RegistrationListener? = null   // nur im Faden
    private var wartet: Pair<Koppelcode, CompletableDeferred<String>>? = null; private var offen = false

    fun sichtbar(an: Boolean) = imFaden { offen = an; stellen() }
    private fun imFaden(was: () -> Unit) { faden.execute { try { was() } catch (e: Exception) { Log.e("yashelf", "WLAN", e) } } }
    private fun stellen() {
        val soll = offen && (wartet != null || gekoppelt.alle.isNotEmpty())
        if (!soll) { ansage?.let { runCatching { nsd.unregisterService(it) } }; ansage = null; dienst?.close(); dienst = null }
        else if (dienst == null) { dienst = WlanHandy(ausweis, gekoppelt, ordner, Build.MODEL, vorher = vorher, nachher = nachher, fehler = { Log.w("yashelf", "WLAN-Anruf: $it") })
            ansage = object : NsdManager.RegistrationListener {
                override fun onServiceRegistered(i: NsdServiceInfo) { Log.i("yashelf", "WLAN bereit") }
                override fun onRegistrationFailed(i: NsdServiceInfo, f: Int) { Log.e("yashelf", "WLAN-Ansage fehlgeschlagen: $f") }
                override fun onServiceUnregistered(i: NsdServiceInfo) {}
                override fun onUnregistrationFailed(i: NsdServiceInfo, f: Int) {}
            }.also { nsd.registerService(NsdServiceInfo().apply { serviceName = "YAShelf"; serviceType = Wlan.DIENST; port = Wlan.PORT }, NsdManager.PROTOCOL_DNS_SD, it) } }
        dienst?.code = wartet?.first; wartet?.second?.let { w -> dienst?.gekoppelt = { w.complete(it) } }
    }

    override val adresse get() = runCatching { NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && it.name.startsWith("wlan") }.flatMap { it.inetAddresses.toList() }.firstOrNull { it is Inet4Address }?.hostAddress }.getOrNull()
    override fun istCode(text: String) = Koppelcode.lesen(text) != null
    override suspend fun koppeln(eingabe: () -> String): String? { val c = Koppelcode.lesen(eingabe()) ?: return null; val w = CompletableDeferred<String>()
        imFaden { wartet = c to w; stellen() }
        try { return withTimeoutOrNull(180_000) { w.await() } } finally { imFaden { if (wartet?.second === w) wartet = null; stellen() } } }
    override fun aufheben(abdruck: String) { gekoppelt.entfernen(abdruck); imFaden { stellen() } }
}
