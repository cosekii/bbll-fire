package com.xx.blbl.ui.screen

import android.os.Handler
import android.os.Looper
import java.lang.ref.WeakReference
import java.util.concurrent.CopyOnWriteArrayList

/** What one page tells the others, as a word. */
object ScreenEvents {
    fun interface Listener {
        fun onMessageEvent(event: String)
    }

    private val main = Handler(Looper.getMainLooper())

    /** Listeners may come and go while an event is delivered. */
    private val listeners = CopyOnWriteArrayList<WeakReference<Listener>>()

    @JvmStatic
    fun register(listener: Listener) {
        if (listeners.none { it.get() === listener }) listeners += WeakReference(listener)
    }

    @JvmStatic
    fun unregister(listener: Listener) {
        listeners.removeAll { it.get().let { old -> old == null || old === listener } }
    }

    @JvmStatic
    fun post(event: String) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            listeners.forEach { it.get()?.onMessageEvent(event) }
        } else {
            main.post { post(event) }
        }
    }
}
