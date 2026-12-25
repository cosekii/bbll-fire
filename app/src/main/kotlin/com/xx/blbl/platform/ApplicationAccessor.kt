package com.xx.blbl.platform

import com.xx.blbl.AppController

/** The application, for the recovered Java. */
class ApplicationAccessor {
    fun application(): AppController = AppController.instance()
}
