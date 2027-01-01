package com.xx.blbl.ui.settings

import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.content.pm.PackageInstaller.SessionParams
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

internal const val REFUSED = "这台设备不允许应用安装新版本"

/** The APK of a GitHub release. */
internal class Release(val version: String, val url: String, val size: Long, val sha256: String)

/**
 * Downloads a release into an install session. The system asks the user, and refuses another
 * package, another signature or an older version. [failed] gets the reason on the main thread.
 * [app] is the application, because an answer can come after the page is gone.
 */
internal class Update(
    private val app: Context,
    private val release: Release,
    private val installer: PackageInstaller = app.packageManager.packageInstaller,
    private val failed: (String) -> Unit
) {
    private val action = "${app.packageName}.UPDATE"

    @Volatile
    var cancelled = false

    /** Blocks on the network. A failed or cancelled download leaves no session behind. */
    @Throws(IOException::class)
    fun install(progress: (Int) -> Unit) {
        // Sessions are also read and abandoned from other threads; share one lock for every table access.
        val id = synchronized(installer) {
            // Left over when the app was killed while the system asked for the permission.
            installer.mySessions.forEach { installer.abandonSession(it.sessionId) }
            val params = SessionParams(SessionParams.MODE_FULL_INSTALL)
            params.setAppPackageName(app.packageName)
            params.setSize(release.size)
            installer.createSession(params)
        }
        var ready = false
        try {
            synchronized(installer) { installer.openSession(id) }.use {
                download(it, progress)
                val answer = answers(id)
                synchronized(installer) { it.commit(answer) }
            }
            ready = true
        } finally {
            if (!ready) synchronized(installer) { installer.abandonSession(id) }
        }
    }

    private fun download(session: PackageInstaller.Session, progress: (Int) -> Unit) {
        val connection = URL(release.url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15000
        connection.readTimeout = 15000
        val digest = MessageDigest.getInstance("SHA-256")
        try {
            session.openWrite("update", 0, release.size).use { out ->
                val buffer = ByteArray(65536)
                var done = 0L
                val body = connection.inputStream
                while (true) {
                    val count = body.read(buffer)
                    if (cancelled) throw IOException("cancelled")
                    if (count < 0) break
                    out.write(buffer, 0, count)
                    digest.update(buffer, 0, count)
                    val before = done * 100 / release.size
                    done += count
                    if (done * 100 / release.size !=
                        before
                    ) {
                        progress((done * 100 / release.size).toInt())
                    }
                }
                session.fsync(out)
            }
        } finally {
            connection.disconnect()
        }
        val sha256 = digest.digest().joinToString("") { "%02x".format(it) }
        if (sha256 != release.sha256) throw IOException("The APK has another checksum")
    }

    private fun answers(session: Int) = Intent(action).setPackage(app.packageName).let {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, answer: Intent) {
                if (!onAnswer(answer)) app.unregisterReceiver(this)
            }
        }
        val exported = ContextCompat.RECEIVER_NOT_EXPORTED
        ContextCompat.registerReceiver(app, receiver, IntentFilter(action), exported)
        // The installer adds its answer to the intent.
        val mutable = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or mutable
        PendingIntent.getBroadcast(app, session, it, flags).intentSender
    }

    /** Whether more answers follow. */
    private fun onAnswer(answer: Intent): Boolean {
        val status = answer.getIntExtra(PackageInstaller.EXTRA_STATUS, 0)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val question =
                IntentCompat.getParcelableExtra(answer, Intent.EXTRA_INTENT, Intent::class.java)
            try {
                app.startActivity(checkNotNull(question).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return true
            } catch (_: ActivityNotFoundException) {
                failed(REFUSED)
                return false
            }
        }
        val reason = when (status) {
            PackageInstaller.STATUS_SUCCESS -> return true // The system replaces the app now.
            PackageInstaller.STATUS_FAILURE_ABORTED -> "没有安装新版本"
            PackageInstaller.STATUS_FAILURE_STORAGE -> "存储空间不足"
            PackageInstaller.STATUS_FAILURE_CONFLICT -> "安装包签名和当前版本不同，不能覆盖安装"
            else -> "安装失败：${answer.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}"
        }
        failed(reason)
        return false
    }
}
