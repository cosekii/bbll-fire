package com.xx.blbl.model.player

/** A codec, with the start of its name in a stream. */
enum class VideoCodecEnum(val code: Int, val showName: String, val value: String) {
    AVC(0, "AVC", "avc"),
    HEVC(1, "HEVC", "hev"),
    AV1(2, "AV1", "av01"),
    HVC1(3, "HEVC", "hvc"),
    HEVCDolbyVision(4, "杜比视界", "dvh"),
    VP9(5, "VP9", "vp")
}
