package com.xx.blbl.ui.playback

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.appcompat.app.AlertDialog
import androidx.core.net.toUri
import com.xx.blbl.R

/** Sends the viewer to Bilibili's own page when it wants to know that a person is watching. */
internal class VerificationPrompt(private val page: PlaybackFragment) {
    var required = false
    private var dialog: AlertDialog? = null

    fun clear() {
        if (!required) return
        required = false
        dismiss()
        page.showError(null)
    }

    fun dismiss() {
        val shown = dialog
        dialog = null
        shown?.dismiss()
    }

    fun present() {
        if (!required || dialog != null || !page.isPlaybackActive || !page.isResumed) return
        val builder = AlertDialog.Builder(page.requireContext())
            .setTitle(R.string.playback_verification_title)
            .setMessage(R.string.playback_verification_message)
            .setNegativeButton(R.string.playback_back_to_list) { _, _ -> leave() }
            .setNeutralButton(R.string.playback_try_again) { _, _ ->
                clear()
                page.player?.play()
                page.coordinator.loadCurrentMedia()
            }
            .setOnCancelListener { leave() }
        officialPage()?.let { address ->
            builder.setPositiveButton(R.string.playback_open_bilibili) { _, _ -> open(address) }
        }
        val shown = builder.create()
        dialog = shown
        shown.setOnDismissListener { if (dialog === shown) dialog = null }
        shown.show()
    }

    private fun open(address: Uri) = try {
        page.startActivity(Intent(Intent.ACTION_VIEW, address))
    } catch (_: ActivityNotFoundException) {
        page.toast(page.getString(R.string.playback_no_browser))
        page.playbackHandler.post(::present)
        Unit
    }

    private fun leave() {
        required = false
        page.leave()
    }

    private fun officialPage(): Uri? {
        val video = page.coordinator.video ?: return null
        val id = video.bvid?.takeIf(BVID::matches)
            ?: "av${video.aid}".takeIf { video.aid > 0 }
            ?: return null
        val part = video.pages?.find { it?.cid == video.cid && it.page > 1 }
        val query = part?.let { "?p=${it.page}" }.orEmpty()
        return "https://www.bilibili.com/video/$id$query".toUri()
    }

    private companion object {
        val BVID = Regex("BV[A-Za-z0-9]{10}")
    }
}
