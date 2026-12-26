package com.xx.blbl

import android.app.Application
import com.xx.blbl.network.NetworkManager
import com.xx.blbl.platform.AndroidNetworkEnvironment
import com.xx.blbl.state.AppState

/** Holds what the whole app shares. */
class AppController : Application() {
    private lateinit var environment: AndroidNetworkEnvironment
    private lateinit var network: NetworkManager
    private lateinit var state: AppState

    override fun onCreate() {
        super.onCreate()
        current = this
        environment = AndroidNetworkEnvironment(this)
        state = AppState()
        network = NetworkManager(environment)
    }

    companion object {
        @Volatile private var current: AppController? = null

        @JvmStatic
        fun instance() = checkNotNull(current) { "Application has not started" }

        @JvmStatic
        fun network() = instance().network

        @JvmStatic
        fun state() = instance().state

        @JvmStatic
        fun clearCookies() = instance().environment.clearCookies()
    }
}
