package com.xx.blbl.model.video.quality

enum class VideoQuality(val code: Int, val showName: String) {
    Q240P(6, "240P"),
    Q360P(16, "360P"),
    Q480P(32, "480P"),
    Q720P(64, "720P"),
    Q720P60(74, "720P60"),
    Q1080P(80, "1080P"),
    Repaired(100, "智能修复"),
    Q1080PLUS(112, "1080P+"),
    Q1080P60(116, "1080P60"),
    Q4K(120, "4K"),
    HDR(125, "HDR"),
    Dolby(126, "Dolby Vision"),
    Q8K(127, "8K")
}

enum class AudioQuality(val code: Int, val showName: String) {
    Q64K(30216, "64Kbps"),
    Q132K(30232, "132Kbps"),
    Q192K(30280, "192Kbps"),
    DolbyAtoms(30250, "Dolby Atmos"),
    Lossless(30251, "Hi-Res")
}
