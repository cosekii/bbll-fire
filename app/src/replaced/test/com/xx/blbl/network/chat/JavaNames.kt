package com.xx.blbl.network.chat

/* See the file of the same name in com.xx.blbl.playback. */

internal var WebSocketEcho.onDmListener: WebSocketEcho.DmListener?
    get() = error("write only")
    set(value) = setOnDmListener(value)

internal var WebSocketEcho.onLost: Runnable?
    get() = error("write only")
    set(value) = setOnLost(value)
