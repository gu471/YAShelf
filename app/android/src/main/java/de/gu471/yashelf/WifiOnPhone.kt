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
import de.gu471.yashelf.ui.WifiSync
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.concurrent.Executors

/** Accepts syncs while the app is visible ([visible]) and there is someone it is paired or pairing with. */
class WifiOnPhone(c: Context, localDir: File, private val folder: Map<String, File>, private val before: () -> Unit, private val after: (String, Int, Int) -> Unit,
                  override val camera: @Composable (Modifier, (String) -> Unit) -> Unit) : WifiSync {
    override var pairings by mutableStateOf(emptyList<Pairing>()); private set
    private val paired = Pairings(File(localDir, "wlan-kopplungen.tsv")) { pairings = it }.also { pairings = it.all }
    private val identity by lazy { Identity.load(File(localDir, "wlan-ausweis.p12")) }
    private val nsd = c.getSystemService(NsdManager::class.java); private val worker = Executors.newSingleThreadExecutor()
    private var service: WifiServer? = null; private var announcement: NsdManager.RegistrationListener? = null   // only on the thread
    private var waiting: Pair<PairingCode, CompletableDeferred<String>>? = null; private var opened = false

    fun visible(enabled: Boolean) = onWorker { opened = enabled; updateService() }
    private fun onWorker(what: () -> Unit) { worker.execute { try { what() } catch (e: Exception) { Log.e("yashelf", "WLAN", e) } } }
    private fun updateService() {
        val expected = opened && (waiting != null || paired.all.isNotEmpty())
        if (!expected) { announcement?.let { runCatching { nsd.unregisterService(it) } }; announcement = null; service?.close(); service = null }
        else if (service == null) { service = WifiServer(identity, paired, folder, Build.MODEL, before = before, after = after, errorText = { Log.w("yashelf", "WLAN-Anruf: $it") })
            announcement = object : NsdManager.RegistrationListener {
                override fun onServiceRegistered(i: NsdServiceInfo) { Log.i("yashelf", "WLAN bereit") }
                override fun onRegistrationFailed(i: NsdServiceInfo, f: Int) { Log.e("yashelf", "WLAN-Ansage fehlgeschlagen: $f") }
                override fun onServiceUnregistered(i: NsdServiceInfo) {}
                override fun onUnregistrationFailed(i: NsdServiceInfo, f: Int) {}
            }.also { nsd.registerService(NsdServiceInfo().apply { serviceName = "YAShelf"; serviceType = Wifi.SERVICE; port = Wifi.PORT }, NsdManager.PROTOCOL_DNS_SD, it) } }
        service?.code = waiting?.first; waiting?.second?.let { w -> service?.paired = { w.complete(it) } }
    }

    override val address get() = runCatching { NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && it.name.startsWith("wlan") }.flatMap { it.inetAddresses.toList() }.firstOrNull { it is Inet4Address }?.hostAddress }.getOrNull()
    override fun isCode(text: String) = PairingCode.read(text) != null
    override suspend fun pair(input: () -> String): String? { val c = PairingCode.read(input()) ?: return null; val w = CompletableDeferred<String>()
        onWorker { waiting = c to w; updateService() }
        try { return withTimeoutOrNull(180_000) { w.await() } } finally { onWorker { if (waiting?.second === w) waiting = null; updateService() } } }
    override fun revoke(fingerprint: String) { paired.unpair(fingerprint); onWorker { updateService() } }
}
