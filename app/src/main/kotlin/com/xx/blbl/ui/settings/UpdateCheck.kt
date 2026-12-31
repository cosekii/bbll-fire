package com.xx.blbl.ui.settings

import android.util.Log
import com.xx.blbl.R
import com.xx.blbl.platform.PublicHttp
import com.xx.blbl.platform.UiSupport
import java.io.IOException
import java.security.cert.CertificateException
import kotlin.concurrent.thread
import org.json.JSONException
import org.json.JSONObject

private const val PAGE = "github.com/cosekii/bbll-fire/releases"
private const val LATEST = "https://api.github.com/repos/cosekii/bbll-fire/releases/latest"
private const val UNREACHABLE = "没有连上 GitHub，请到这里查看新版本：\n$PAGE"
private const val CERT = "这台设备的系统不认 GitHub 现在的安全证书，不能在这里直接更新。\n" +
    "请用手机或电脑打开 $PAGE 下载安装包，覆盖安装即可，设置和登录会保留。"
private const val CONFIRM = "下载完成，请在系统弹窗里确认安装。装好后火幕会关闭，请重新打开。\n" +
    "如果关掉了弹窗，再检查一次更新即可。"
private const val BY_HAND = "也可以自己下载：$PAGE"

/** Compares this build with the latest GitHub release and offers to install it. */
internal object UpdateCheck {
    fun run(page: SettingsFragment, current: String) {
        UiSupport.toast(page.requireContext(), "正在检查新版本")
        thread(name = "update-check") {
            var release: Release? = null
            val result = try {
                val latest = JSONObject(PublicHttp.get(LATEST))
                val tag = latest.getString("tag_name")
                if (newer(tag, current)) {
                    release = apk(latest)
                    "有新版本 ${tag.removePrefix("v")}，下载地址：\n$PAGE"
                } else {
                    "已是最新版本"
                }
            } catch (failure: IOException) {
                Log.w("BBLL", "Update check failed", failure)
                if (isCert(failure)) CERT else UNREACHABLE
            } catch (_: JSONException) {
                UNREACHABLE
            } catch (_: NumberFormatException) {
                UNREACHABLE
            }
            page.runOnMain {
                val found = release
                when {
                    !page.isResumed -> Unit
                    found == null -> dialog(page).say("当前版本：$current\n$result")
                    else -> offer(page, found, current)
                }
            }
        }
    }

    private fun dialog(page: SettingsFragment) =
        TvSettingsDialog(page.requireContext(), page.getString(R.string.check_version))

    private fun offer(page: SettingsFragment, release: Release, current: String) {
        val megabytes = release.size / 1048576
        val tip = "当前版本 $current，新版本 ${release.version}，$megabytes MB"
        dialog(page).choose(listOf("下载并安装"), -1, tip) { install(page, release) }
    }

    private fun install(page: SettingsFragment, release: Release) {
        val dialog = dialog(page)
        val app = page.requireContext().applicationContext
        val update = Update(app, release) {
            if (dialog.isShowing) dialog.say("$it\n$BY_HAND") else UiSupport.toast(app, it)
        }
        dialog.setOnDismissListener { update.cancelled = true }
        dialog.say("正在连接", "取消")
        thread(name = "update-download") {
            fun tell(text: String, button: String? = null) = page.runOnMain {
                if (dialog.isShowing) dialog.say(text, button)
            }
            try {
                update.install { tell("正在下载 $it%", "取消") }
                tell(CONFIRM)
            } catch (failure: IOException) {
                Log.w("BBLL", "Update failed", failure)
                val reason = if (isCert(failure)) {
                    CERT
                } else {
                    "下载没有完成，请检查网络和存储空间后重试\n$BY_HAND"
                }
                tell(reason)
            } catch (failure: SecurityException) {
                Log.w("BBLL", "Update refused", failure)
                tell("$REFUSED\n$BY_HAND")
            }
        }
    }

    /** The APK of a release, or null when GitHub gives no checksum for it. */
    fun apk(release: JSONObject): Release? {
        val assets = release.optJSONArray("assets") ?: return null
        val file = (0 until assets.length()).map { assets.getJSONObject(it) }
            .firstOrNull { it.getString("name").endsWith(".apk") } ?: return null
        val sha256 = file.optString("digest").substringAfter("sha256:", "")
        val url = file.getString("browser_download_url")
        val size = file.getLong("size")
        if (sha256.isEmpty() || size <= 0 || !url.startsWith("https://")) return null
        return Release(release.getString("tag_name").removePrefix("v"), url, size, sha256)
    }

    /** "v0.3.10" is newer than "0.3.9 (12)". */
    fun newer(tag: String, current: String): Boolean {
        val theirs = numbers(tag.removePrefix("v"))
        val ours = numbers(current.substringBefore(' '))
        val at = (0 until maxOf(theirs.size, ours.size))
            .firstOrNull { theirs.at(it) != ours.at(it) } ?: return false
        return theirs.at(at) > ours.at(at)
    }

    private fun numbers(version: String) = version.split('.').map { it.toInt() }

    private fun isCert(failure: Throwable): Boolean {
        var cause: Throwable? = failure
        while (cause != null) {
            if (cause is CertificateException) return true
            cause = cause.cause
        }
        return false
    }

    private fun List<Int>.at(part: Int) = getOrElse(part) { 0 }
}
