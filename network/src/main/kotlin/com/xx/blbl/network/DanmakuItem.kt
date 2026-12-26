package com.xx.blbl.network

import java.io.StringReader
import kotlin.math.roundToLong
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

/** One line of danmaku. */
class DanmakuItem(
    val id: Long,
    val positionMillis: Long,
    val content: String,
    val mode: Int,
    val textSize: Int,
    val color: Int,
    val weight: Int = 0,
    val colorful: Boolean = false
)

/** Reads lines like `<d p="seconds,mode,size,color,and,five,more,values,…">text</d>`. */
internal fun readDanmaku(xml: String?): List<DanmakuItem> {
    val parser = XmlPullParserFactory.newInstance().newPullParser()
    parser.setInput(StringReader(xml.orEmpty()))
    val lines = mutableListOf<DanmakuItem>()
    while (parser.next() != XmlPullParser.END_DOCUMENT) {
        if (parser.eventType != XmlPullParser.START_TAG || parser.name != "d") continue
        val values = parser.getAttributeValue(null, "p").split(",")
        val text = parser.nextText()
        if (values.size <= 8 || isCode(values[1].toInt())) continue
        lines += DanmakuItem(
            lines.size + 1L,
            (values[0].toDouble() * 1000).roundToLong(),
            text,
            shownMode(values[1].toInt()),
            values[2].toInt(),
            values[3].toInt()
        )
    }
    return lines
}

/** Positioned (7), scripted (8) and BAS (9) danmaku hold code instead of text. */
internal fun isCode(mode: Int) = mode in 7..9

/** Lines at the bottom (4) and at the top (5) stay where they are. Everything else scrolls. */
fun shownMode(mode: Int) = if (mode == 4 || mode == 5) mode else 1
