package com.xx.blbl.ui.auth

import android.graphics.Bitmap
import android.graphics.Color
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.isVisible
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.WriterException
import com.google.zxing.qrcode.QRCodeWriter
import com.xx.blbl.AppController
import com.xx.blbl.R
import com.xx.blbl.model.user.ScanQrModel
import com.xx.blbl.model.user.SignInResultModel
import com.xx.blbl.network.response.BaseResponse
import com.xx.blbl.platform.RequestMessages
import com.xx.blbl.platform.answer
import com.xx.blbl.ui.screen.BaseScreenFragment
import com.xx.blbl.ui.screen.ScreenEvents

private const val POLL_MS = 1500L
private const val SIZE = 500
private const val SIGNED_IN = 0
private const val EXPIRED = 86038

internal fun qrCode(text: String): Bitmap {
    val hints = mapOf(EncodeHintType.CHARACTER_SET to "UTF-8")
    val code = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, SIZE, SIZE, hints)
    val pixels = IntArray(SIZE * SIZE) {
        if (code[it % SIZE, it / SIZE]) Color.BLACK else Color.WHITE
    }
    return Bitmap.createBitmap(pixels, SIZE, SIZE, Bitmap.Config.ARGB_8888)
}

/** Shows a code for the phone app and asks until the phone has agreed. */
class QrLoginFragment : BaseScreenFragment() {
    private val picture get() = screenView?.findViewById<ImageView>(R.id.imageView)
    private val message get() = screenView?.findViewById<TextView>(R.id.text_result)
    private val progress get() = screenView?.findViewById<View>(R.id.progressBar)

    private var key: String? = null

    /** Counts the codes, as an answer about an older one means nothing. */
    private var generation = 0
    private val poll = Runnable { check(false) }

    override fun layoutResource() = R.layout.fragment_sign_in

    override fun hasToolbar() = true

    override fun bindScreen(view: View) {
        setScreenTitle(getString(R.string.sign_in))
        view.findViewById<View>(R.id.button_check_result).run {
            setOnClickListener { check(true) }
            // Not the back button.
            post { if (this@QrLoginFragment.isVisible) requestFocusFromTouch() }
        }
        view.findViewById<View>(R.id.button_other_way_login).setOnClickListener {
            hostActivity()?.run {
                goBack()
                showScreen(BrowserLoginFragment(), "otherWayLogin")
            }
        }
        askForCode()
    }

    override fun reloadContent() = askForCode()

    private fun ifCurrent(token: Int, action: () -> Unit) = runOnMain {
        if (token == generation && isAdded) action()
    }

    private fun <T> answerNow(failed: () -> Unit, shown: (BaseResponse<T>?) -> Unit) =
        generation.let { token ->
            answer<BaseResponse<T>>({ error ->
                ifCurrent(token) {
                    message?.text = RequestMessages.error(requireContext(), error)
                    failed()
                }
            }) { response -> ifCurrent(token) { shown(response) } }
        }

    private fun askForCode() {
        mainHandler.removeCallbacks(poll)
        generation++
        key = null
        message?.text = null
        progress?.isVisible = true
        val answer = answerNow<ScanQrModel>({ progress?.isVisible = false }) { response ->
            val code = response?.data
            if (code == null) {
                progress?.isVisible = false
                message?.text = RequestMessages.text(requireContext(), response?.message)
            } else {
                key = code.qrcode_key
                code.url?.takeIf { it.isNotEmpty() }?.let(::draw)
                pollLater()
            }
        }
        AppController.network().getQRLoginInfo(answer)
    }

    private fun draw(url: String) {
        val token = generation
        runIo {
            val drawn = try {
                qrCode(url)
            } catch (failure: WriterException) {
                failure
            }
            ifCurrent(token) {
                if (drawn is Bitmap) picture?.setImageBitmap(drawn)
                if (drawn is WriterException) message?.text = drawn.message
                progress?.isVisible = false
            }
        }
    }

    private fun pollLater() {
        mainHandler.removeCallbacks(poll)
        if (!key.isNullOrEmpty()) mainHandler.postDelayed(poll, POLL_MS)
    }

    private fun check(byHand: Boolean) {
        val key = key
        if (key.isNullOrEmpty()) {
            // No code to check: the request for one failed.
            if (byHand) askForCode()
            return
        }
        val answer = answerNow<SignInResultModel>(::pollLater) { response ->
            val result = response?.data
            when (result?.code) {
                SIGNED_IN -> {
                    mainHandler.removeCallbacks(poll)
                    ScreenEvents.post("signIn")
                    hostActivity()?.goBack()
                }

                EXPIRED -> askForCode()

                else -> if (!byHand) pollLater()
            }
            if (byHand) message?.text = result?.message
        }
        AppController.network().checkSignInResult(key, answer)
    }

    override fun releaseScreenView() {
        generation++
        mainHandler.removeCallbacks(poll)
        super.releaseScreenView()
    }
}
