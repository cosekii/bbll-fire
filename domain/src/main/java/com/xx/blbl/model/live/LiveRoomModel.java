package com.xx.blbl.model.live;

import com.google.gson.annotations.SerializedName;

import java.io.Serializable;

public final class LiveRoomModel implements Serializable {
    /** 1 on air; 0 off air; 2 repeats old videos, which have no live address. */
    @SerializedName("live_status")
    public int status;

    @SerializedName("title")
    public String title;
}
