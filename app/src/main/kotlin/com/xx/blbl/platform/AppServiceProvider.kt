package com.xx.blbl.platform

import com.xx.blbl.AppController

/** Finds a shared service for the recovered Java, which names it by number. */
class AppServiceProvider(@Suppress("unused") owner: Any?, private val selector: Int) : () -> Any {
    override fun invoke(): Any =
        if (selector == 18 || selector == 20) AppController.network() else AppController.state()
}
