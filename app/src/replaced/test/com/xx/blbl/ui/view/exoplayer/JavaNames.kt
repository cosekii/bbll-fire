package com.xx.blbl.ui.view.exoplayer

internal var MyPlayerControlView.relatedShortcut: Boolean
    get() = error("write only")
    set(value) = setDisableRelatedKey(!value)
