package com.xx.blbl.ui

import android.content.Intent
import android.content.pm.PackageInstaller
import android.view.View
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.xx.blbl.FakeWeb
import com.xx.blbl.R
import com.xx.blbl.ui.settings.Release
import com.xx.blbl.ui.settings.SettingsFragment
import com.xx.blbl.ui.settings.Update
import java.io.IOException
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.util.concurrent.CountDownLatch
import javax.net.ssl.SSLHandshakeException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.doAnswer
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.robolectric.Shadows.shadowOf

/** Looks for a new version, downloads it and hands it to the system. */
class UpdateTest : ListTest() {
    private lateinit var page: SettingsFragment
    private val list get() = page.requireView().findViewById<RecyclerView>(R.id.recyclerViewSetting)

    private fun open() {
        page = show(SettingsFragment())
        page.requireView().findViewById<View>(R.id.button_setting_common).performClick()
        idle()
    }

    private fun views() = checkNotNull(dialog()?.window).decorView.all()

    private fun words() = views().filterIsInstance<TextView>().map { it.text.toString() }.toList()

    private fun options() = views().filterIsInstance<RecyclerView>().single()

    private fun checkForUpdates(answer: String?): String {
        val url = "https://api.github.com/repos/cosekii/bbll-fire/releases/latest"
        if (answer == null) {
            FakeWeb.serve()
        } else {
            FakeWeb.serve(url to FakeWeb.Page(answer.toByteArray()))
        }
        list.row(6).performClick()
        waitFor("the answer") { dialog() != null }
        val said = words().joinToString("\n")
        checkNotNull(dialog()).dismiss()
        idle()
        return said
    }

    @Test
    fun looksForUpdates() {
        open()
        val newer = checkForUpdates("""{"tag_name":"v99.0"}""")
        assertEquals("正在检查新版本", lastToast())
        assertTrue(newer, "有新版本 99.0，下载地址：" in newer)
        assertTrue("已是最新版本" in checkForUpdates("""{"tag_name":"v0.0.1"}"""))
        assertTrue("没有连上 GitHub" in checkForUpdates(null))
        assertTrue("没有连上 GitHub" in checkForUpdates("{}"))
    }

    private val installer get() = app.packageManager.packageInstaller

    private fun sessions() = synchronized(installer) { installer.mySessions }

    private val apk = ByteArray(200_000) { (it % 251).toByte() }

    /** Finds a new release on GitHub and presses "download and install". */
    private fun update(body: ByteArray?, hold: () -> Unit = {}) {
        val file = "https://github.com/cosekii/bbll-fire/releases/download/v99.0/huomu.apk"
        val answer = """{"tag_name":"v99.0","assets":[
            {"name":"LICENSE","size":1,"browser_download_url":"https://github.com/LICENSE"},
            {"name":"huomu.apk","size":${apk.size},"digest":"sha256:${sha256(apk)}",
             "browser_download_url":"$file"}]}"""
        val latest = "https://api.github.com/repos/cosekii/bbll-fire/releases/latest"
        val pages = listOf(latest to FakeWeb.Page(answer.toByteArray())) +
            listOfNotNull(body?.let { file to FakeWeb.Page(it, hold = hold) })
        FakeWeb.serve(*pages.toTypedArray())
        list.row(6).performClick()
        waitFor("the offer") { dialog() != null }
        assertTrue(words().any { "新版本 99.0" in it })
        assertEquals(listOf("下载并安装"), listOf(options().row(0).label(R.id.text_view_primary)))
        options().row(0).performClick()
    }

    private fun sha256(bytes: ByteArray) =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun says(text: String) =
        waitFor(text) { dialog() != null && words().any { text in it } }

    /** What the system tells about the install session. */
    private fun answer(status: Int, more: Intent.() -> Unit = {}) {
        val answer = Intent("${app.packageName}.UPDATE").setPackage(app.packageName)
        app.sendBroadcast(answer.putExtra(PackageInstaller.EXTRA_STATUS, status).apply(more))
        idle()
    }

    @Test
    fun handsADownloadedUpdateToTheSystem() {
        open()
        update(apk)
        says("请在系统弹窗里确认安装")
        assertEquals(app.packageName, sessions().single().appPackageName)
        assertTrue(FakeWeb.requests.all { it.closed && it.requestProperties["Cookie"] == null })
        answer(PackageInstaller.STATUS_PENDING_USER_ACTION) {
            putExtra(Intent.EXTRA_INTENT, Intent("confirm"))
        }
        assertEquals("confirm", shadowOf(app).nextStartedActivity.action)
        answer(PackageInstaller.STATUS_FAILURE_ABORTED)
        says("没有安装新版本")
    }

    @Test
    fun saysWhyAnUpdateFailed() {
        open()
        val reasons = mapOf(
            PackageInstaller.STATUS_FAILURE_STORAGE to "存储空间不足",
            PackageInstaller.STATUS_FAILURE_CONFLICT to "签名和当前版本不同",
            PackageInstaller.STATUS_FAILURE_INVALID to "安装失败：broken"
        )
        for ((status, reason) in reasons) {
            update(apk)
            says("请在系统弹窗里确认安装")
            answer(status) { putExtra(PackageInstaller.EXTRA_STATUS_MESSAGE, "broken") }
            says(reason)
            checkNotNull(dialog()).dismiss()
        }
        update(apk)
        says("请在系统弹窗里确认安装")
        checkNotNull(dialog()).dismiss()
        answer(PackageInstaller.STATUS_FAILURE_ABORTED)
        assertEquals("没有安装新版本", lastToast())
        assertNull(dialog())
    }

    private fun certFailure(): Nothing {
        val cause = CertificateException("Trust anchor for certification path not found.")
        throw SSLHandshakeException(cause.message).apply { initCause(cause) }
    }

    @Test
    fun explainsCertificateFailureInsteadOfBlamingNetwork() {
        open()
        val latest = "https://api.github.com/repos/cosekii/bbll-fire/releases/latest"
        FakeWeb.serve(latest to FakeWeb.Page(hold = { certFailure() }))
        list.row(6).performClick()
        says("不认 GitHub 现在的安全证书")
        val said = words().joinToString("\n")
        assertFalse(said, "没有连上 GitHub" in said)
        assertTrue(said, "github.com/cosekii/bbll-fire/releases" in said)
        assertTrue(said, "覆盖安装" in said)
        assertTrue(said, "设置和登录会保留" in said)
        val close = checkNotNull(dialog()?.window).decorView
            .findViewById<View>(R.id.button_close)
        assertTrue(close.isFocusable && close.isClickable)
        close.performClick()
        idle()
        assertNull(dialog())
    }

    @Test
    fun explainsCertificateFailureWhileDownloading() {
        open()
        update(apk) { certFailure() }
        says("不认 GitHub 现在的安全证书")
        assertTrue(words().none { "存储空间" in it })
        assertEquals(0, sessions().size)
    }

    @Test
    fun installsNothingFromABadDownload() {
        open()
        val downloads = mapOf(
            "offline" to null,
            "cut off" to apk.copyOf(1000),
            "changed" to apk.copyOf().also { it[7] = 0 }
        )
        for ((what, body) in downloads) {
            update(body)
            says("下载没有完成")
            assertEquals(what, 0, sessions().size)
            checkNotNull(dialog()).dismiss()
        }
    }

    @Test
    fun stopsADownloadThatTheUserCancels() {
        open()
        val cancelled = CountDownLatch(1)
        update(apk) { cancelled.await() }
        waitFor("the session") { sessions().size == 1 }
        assertTrue("取消" in words())
        checkNotNull(dialog()).dismiss()
        // The dialog tells of its end through the main thread.
        idle()
        cancelled.countDown()
        waitFor("no session") { sessions().isEmpty() }
        assertNull(dialog())
    }

    @Test
    fun touchesSessionsUnderTheInstallerLock() {
        val mock = mock(PackageInstaller::class.java)
        `when`(mock.mySessions).thenAnswer {
            assertTrue(Thread.holdsLock(mock))
            emptyList<PackageInstaller.SessionInfo>()
        }
        `when`(mock.createSession(any())).thenAnswer {
            assertTrue(Thread.holdsLock(mock))
            1
        }
        `when`(mock.openSession(1)).thenAnswer {
            assertTrue(Thread.holdsLock(mock))
            throw IOException("stop")
        }
        doAnswer {
            assertTrue(Thread.holdsLock(mock))
            null
        }.`when`(mock).abandonSession(1)
        val release = Release("99.0", "https://example.invalid/a.apk", 1, "00")
        val update = Update(app, release, mock) {}
        val failure = assertThrows(IOException::class.java) { update.install {} }
        assertEquals("stop", failure.message)
    }
}
