package com.xx.blbl.ui.settings

import com.xx.blbl.R
import com.xx.blbl.platform.PublicHttp
import com.xx.blbl.platform.UiSupport
import java.io.IOException
import kotlin.concurrent.thread
import org.json.JSONException
import org.json.JSONObject

private const val PAGE = "github.com/cosekii/bbll-fire/releases"
private const val LATEST = "https://api.github.com/repos/cosekii/bbll-fire/releases/latest"

/** Compares this build with the latest GitHub release. It downloads nothing. */
internal object UpdateCheck {
    fun run(page: SettingsFragment, current: String) {
        UiSupport.toast(page.requireContext(), "正在检查新版本")
        thread(name = "update-check") {
            val result = answer(current)
            page.runOnMain {
                if (page.isResumed) {
                    TvSettingsDialog(page.requireContext(), page.getString(R.string.check_version))
                        .say("当前版本：$current\n$result")
                }
            }
        }
    }

    private fun answer(current: String): String {
        val unreachable = "没有连上 GitHub，请到这里查看新版本：\n$PAGE"
        return try {
            val latest = JSONObject(PublicHttp.get(LATEST)).getString("tag_name")
            if (newer(latest, current)) {
                "有新版本 ${latest.replace("v", "")}，下载地址：\n$PAGE"
            } else {
                "已是最新版本"
            }
        } catch (_: IOException) {
            unreachable
        } catch (_: JSONException) {
            unreachable
        } catch (_: NumberFormatException) {
            unreachable
        }
    }

    /** "v0.3.10" is newer than "0.3.9 (12)". */
    @JvmStatic
    fun newer(tag: String, current: String): Boolean {
        val theirs = numbers(tag.removePrefix("v"))
        val ours = numbers(current.substringBefore(' '))
        val at = (0 until maxOf(theirs.size, ours.size))
            .firstOrNull { theirs.at(it) != ours.at(it) } ?: return false
        return theirs.at(at) > ours.at(at)
    }

    private fun numbers(version: String) = version.split('.').map { it.toInt() }

    private fun List<Int>.at(part: Int) = getOrElse(part) { 0 }
}
