package de.gu471.yashelf

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import de.gu471.yashelf.oberflaeche.*
import java.io.File

/** Fragt Android nach, wandert die Frage hierher; beantworten lässt sie sich nur, solange die App zu sehen ist. */
internal object Installation { var zeigen: ((Intent) -> Unit)? = null; var offen: Intent? = null; var fehler: ((String) -> Unit)? = null }

class Installationsmeldung : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { val s = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        when (s) { PackageInstaller.STATUS_SUCCESS -> Log.i("yashelf", "Update installiert")
            PackageInstaller.STATUS_PENDING_USER_ACTION -> { @Suppress("DEPRECATION") val frage = i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT); if (frage != null) Installation.zeigen?.invoke(frage) ?: run { Installation.offen = frage } }
            else -> { val t = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "$s"; Log.w("yashelf", "Update nicht installiert: $t"); Installation.fehler?.invoke(t) } } }
}

class UpdateAmHandy(private val c: Context, einstellungen: Einstellungen) : Aktualisierung(einstellungen, File(c.filesDir, "lokal/update-gefunden"), "apk", File(c.cacheDir, "update")) {
    override val kannInstallieren = true
    private val installierer = c.packageManager.packageInstaller; private var sitzung: Int? = null
    init { installierer.mySessions.forEach { runCatching { installierer.abandonSession(it.sessionId) } }   // Reste eines abgebrochenen Updates
        Installation.fehler = { sitzung = null; stand = Updatestand.Fehler(tr("Update nicht installiert: {0}", it)) } }

    override fun vorbereiten(datei: File, version: String): Updatestand.Bereit {
        val p = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply { setAppPackageName(c.packageName); setSize(datei.length()); if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED) }
        val nr = installierer.createSession(p)
        try { installierer.openSession(nr).use { s -> s.openWrite("yashelf.apk", 0, datei.length()).use { aus -> datei.inputStream().use { it.copyTo(aus) }; s.fsync(aus) } } } catch (e: Exception) { installierer.abandonSession(nr); throw java.io.IOException(e.message, e) }
        sitzung = nr; datei.delete(); return Updatestand.Bereit(version, if (installieren) tr("Installiert wird, sobald du die App verlässt.") else "", true)
    }
    override fun einspielen() { val nr = sitzung ?: return; sitzung = null
        try { val melden = PendingIntent.getBroadcast(c, nr, Intent(c, Installationsmeldung::class.java), PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            installierer.openSession(nr).use { it.commit(melden.intentSender) }; stand = Updatestand.Ruhe } catch (e: Exception) { Log.e("yashelf", "Update", e); stand = Updatestand.Fehler(tr("Update nicht installiert: {0}", e.message)) } }
    /** Beim Verlassen: Android beendet die App zum Austauschen, mitten in einer Eingabe wäre das ärgerlich. */
    fun beimVerlassen() { if (installieren && stand is Updatestand.Bereit) einspielen() }

    companion object {
        /** Selbst gebaute Apps haben eine andere Signatur, unsere Updates ließen sich darüber nicht installieren. */
        fun moeglich(c: Context) = runCatching { val soll = Update.zertifikat(UPDATE_ZERTIFIKAT).encoded
            c.packageManager.getPackageInfo(c.packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo?.apkContentsSigners.orEmpty().any { it.toByteArray().contentEquals(soll) } }.getOrDefault(false)
    }
}
