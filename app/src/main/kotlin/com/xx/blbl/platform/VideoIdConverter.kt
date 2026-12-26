package com.xx.blbl.platform

import com.xx.blbl.model.video.VideoModel

private const val ALPHABET = "FcwAPNKTMug3GV5Lj7EJnHpWsx4tb8haYeviqBz6rkCy12mUSDQX9RdoZf"
private const val MASK = 23442827791579L
private const val TOP = 1L shl 51

/** Converts between the two numbers of a video, such as av170001 and BV17x411w7KC. */
object VideoIdConverter {
    @JvmStatic
    fun toBvid(aid: Long): String {
        val id = "BV1000000000".toCharArray()
        var rest = (TOP or aid) xor MASK
        var at = id.lastIndex
        while (rest > 0) {
            id[at--] = ALPHABET[(rest % 58).toInt()]
            rest /= 58
        }
        return String(id.swapped())
    }

    /** Never null; the type keeps the number an object for the recovered Java. */
    @JvmStatic
    fun toAid(bvid: String): Long? {
        val digits = bvid.toCharArray().swapped().drop(3)
        val number = digits.fold(0L) { sum, digit -> sum * 58 + ALPHABET.indexOf(digit) }
        return number and (TOP - 1) xor MASK
    }

    /** Bilibili swaps two pairs of characters; doing it again undoes it. */
    private fun CharArray.swapped() = apply {
        this[3] = this[9].also { this[9] = this[3] }
        this[4] = this[7].also { this[7] = this[4] }
    }
}

/** Lists send either number of a video; the requests want both. */
internal fun VideoModel.fillIds() {
    val known = bvid.orEmpty()
    if (aid == 0L && known.isNotEmpty()) {
        aid = VideoIdConverter.toAid(known) ?: 0
    } else if (aid != 0L && known.isEmpty()) {
        bvid = VideoIdConverter.toBvid(aid)
    }
}
