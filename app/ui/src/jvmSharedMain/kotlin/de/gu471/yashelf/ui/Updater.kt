package de.gu471.yashelf.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.gu471.yashelf.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Base64

/** Shared procedure for phone and computer; how to install is up to the device. [kind]: key of the file in `aktuell.txt` (apk, tar, deb). */
abstract class Updater(private val settings: Settings, private val marker: File, private val kind: String, private val dropFolder: File, private val source: UpdateSource = UpdateSource(),
                              private val certificate: String = UPDATE_CERTIFICATE, private val version: String = VERSION, private val today: () -> String = { java.time.LocalDate.now().toString() }) : Updates {
    final override var searchFor by mutableStateOf(settings["updates-check"]?.let { it == "yes" }); private set
    final override var autoInstall by mutableStateOf(settings["updates-install"] == "yes"); private set
    override var state by mutableStateOf<UpdateState>(UpdateState.Idle); protected set
    private var foundMap: Update? = null

    override fun configureUpdates(searchFor: Boolean, autoInstall: Boolean): String? = try { val i = searchFor && autoInstall && canInstall
        settings.assign("updates-check" to if (searchFor) "yes" else "no", "updates-install" to if (i) "yes" else "no"); this.searchFor = searchFor; this.autoInstall = i; null } catch (e: java.io.IOException) { e.message ?: e.toString() }

    override suspend fun checkNow(manual: Boolean) {
        if (!manual && searchFor != true || state == UpdateState.Checking || state is UpdateState.Downloading || state is UpdateState.Ready) return
        try {
            // show the last find between two searches, otherwise it would be gone after the first start of the day
            if (!manual && settings["updates-checked"] == today()) reveal(withContext(Dispatchers.IO) { remembered() }, false)
            else { state = UpdateState.Checking; val n = withContext(Dispatchers.IO) { source.latest() }; val u = n?.let { Update.read(it.first, it.second, certificate) }
                withContext(Dispatchers.IO) { if (n != null) remember(n) }; settings.assign("updates-checked" to today()); reveal(u, true) }
        } catch (e: java.io.IOException) { System.err.println("[update] $e"); state = if (manual) UpdateState.Failure(tr("Could not look for updates: {0}", e.message)) else UpdateState.Idle; return }
        if (foundMap != null && !manual && autoInstall) load()
    }
    private fun reveal(u: Update?, searched: Boolean) { foundMap = u?.takeIf { Update.isNewer(it.version, version) && kind in it.files }
        state = foundMap?.let { UpdateState.New(it.version, it.releaseNotes()) } ?: if (searched) UpdateState.UpToDate else UpdateState.Idle }
    private fun remember(n: Pair<ByteArray, ByteArray>) { marker.parentFile.mkdirs(); marker.writeText(Base64.getEncoder().encodeToString(n.first) + "\n" + Base64.getEncoder().encodeToString(n.second)) }
    private fun remembered(): Update? = marker.takeIf { it.isFile }?.readLines()?.takeIf { it.size == 2 }?.let { z -> runCatching { Update.read(Base64.getDecoder().decode(z[0]), Base64.getDecoder().decode(z[1]), certificate) }.getOrNull() }

    override suspend fun load() { val u = foundMap ?: return; if (state is UpdateState.Downloading) return; val d = u.files.getValue(kind); val target = File(dropFolder, d.name)
        state = UpdateState.Downloading(u.version, 0)
        state = try { withContext(Dispatchers.IO) { source.load(u, d, target) { p -> if ((state as? UpdateState.Downloading)?.percent != p) state = UpdateState.Downloading(u.version, p) }; prepare(target, u.version) } }
            catch (e: java.io.IOException) { e.printStackTrace(); UpdateState.Failure(tr("Update not downloaded: {0}", e.message)) } }

    /** Make the verified file ready for installing. */
    protected abstract fun prepare(file: File, version: String): UpdateState.Ready
}
