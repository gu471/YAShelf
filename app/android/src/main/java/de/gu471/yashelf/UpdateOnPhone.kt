package de.gu471.yashelf

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import de.gu471.yashelf.ui.*
import java.io.File

/** If Android asks for confirmation, the question goes here; it can only be answered while the app is visible. */
internal object Installation { var reveal: ((Intent) -> Unit)? = null; var opened: Intent? = null; var errorText: ((String) -> Unit)? = null }

class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { val s = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        when (s) { PackageInstaller.STATUS_SUCCESS -> Log.i("yashelf", "Update installiert")
            PackageInstaller.STATUS_PENDING_USER_ACTION -> { @Suppress("DEPRECATION") val question = i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT); if (question != null) Installation.reveal?.invoke(question) ?: run { Installation.opened = question } }
            else -> { val t = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "$s"; Log.w("yashelf", "Update nicht installiert: $t"); Installation.errorText?.invoke(t) } } }
}

class UpdateOnPhone(private val c: Context, settings: Settings) : Updater(settings, File(c.filesDir, "lokal/update-gefunden"), "apk", File(c.cacheDir, "update")) {
    override val canInstall = true
    private val installerService = c.packageManager.packageInstaller; private var installSession: Int? = null
    init { installerService.mySessions.forEach { runCatching { installerService.abandonSession(it.sessionId) } }   // Leftovers of an aborted update
        Installation.errorText = { installSession = null; state = UpdateState.Failure(tr("Update nicht installiert: {0}", it)) } }

    override fun prepare(file: File, version: String): UpdateState.Ready {
        val p = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply { setAppPackageName(c.packageName); setSize(file.length()); if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED) }
        val nr = installerService.createSession(p)
        try { installerService.openSession(nr).use { s -> s.openWrite("yashelf.apk", 0, file.length()).use { output -> file.inputStream().use { it.copyTo(output) }; s.fsync(output) } } } catch (e: Exception) { installerService.abandonSession(nr); throw java.io.IOException(e.message, e) }
        installSession = nr; file.delete(); return UpdateState.Ready(version, if (autoInstall) tr("Installiert wird, sobald du die App verlässt.") else "", true)
    }
    override fun install() { val nr = installSession ?: return; installSession = null
        try { val report = PendingIntent.getBroadcast(c, nr, Intent(c, InstallReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            installerService.openSession(nr).use { it.commit(report.intentSender) }; state = UpdateState.Idle } catch (e: Exception) { Log.e("yashelf", "Update", e); state = UpdateState.Failure(tr("Update nicht installiert: {0}", e.message)) } }
    /** When leaving: Android kills the app to replace it, which would be annoying in the middle of typing something. */
    fun onLeave() { if (autoInstall && state is UpdateState.Ready) install() }

    companion object {
        /** Self-built apps have a different signature, so our updates could not be installed over them. */
        fun possible(c: Context) = runCatching { val expected = Update.certificate(UPDATE_CERTIFICATE).encoded
            c.packageManager.getPackageInfo(c.packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo?.apkContentsSigners.orEmpty().any { it.toByteArray().contentEquals(expected) } }.getOrDefault(false)
    }
}
