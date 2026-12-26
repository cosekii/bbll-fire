package com.xx.blbl.ui.view

/* See the file of the same name in com.xx.blbl.playback. */

internal fun TabBarView.select(position: Int) = a(position)

internal fun TabBarView.setAccount(signedIn: Boolean, avatar: String?) =
    setAccount(signedIn, avatar, null)
