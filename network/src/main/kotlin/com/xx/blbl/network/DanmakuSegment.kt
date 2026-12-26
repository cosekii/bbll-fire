package com.xx.blbl.network

import com.google.protobuf.CodedInputStream
import java.lang.reflect.Type
import okhttp3.ResponseBody
import retrofit2.Converter
import retrofit2.Retrofit

private const val VIP_GRADUAL_COLOR = 60001

/** Six minutes of danmaku. */
class DanmakuSegment(val lines: List<DanmakuItem>) {
    /** Reads it off the main thread, because a segment can hold thousands of lines. */
    internal object Reader : Converter.Factory() {
        override fun responseBodyConverter(
            type: Type,
            annotations: Array<out Annotation>,
            retrofit: Retrofit
        ) = Converter<ResponseBody, DanmakuSegment> { DanmakuSegment(readLines(it.bytes())) }
            .takeIf { type == DanmakuSegment::class.java }
    }
}

/** Protobuf puts the number of a field and how it is stored into one tag. */
private fun number(field: Int) = field shl 3

private fun bytes(field: Int) = field shl 3 or 2

/** Reads Bilibili's `DmSegMobileReply`, whose field 1 is one `DanmakuElem` for each line. */
private fun readLines(reply: ByteArray): List<DanmakuItem> {
    val input = CodedInputStream.newInstance(reply)
    val lines = mutableListOf<DanmakuItem>()
    while (true) {
        val tag = input.readTag()
        when (tag) {
            0 -> return lines
            bytes(1) -> readLine(input.readByteArray())?.let(lines::add)
            else -> input.skipField(tag)
        }
    }
}

/** Null for a line made of code. */
private fun readLine(line: ByteArray): DanmakuItem? {
    val input = CodedInputStream.newInstance(line)
    var id = 0L
    var position = 0
    var mode = 0
    var size = 0
    var color = 0
    var text = ""
    var weight = 0
    var colorful = false
    while (true) {
        val tag = input.readTag()
        when (tag) {
            0 -> break
            number(1) -> id = input.readInt64()
            number(2) -> position = input.readInt32()
            number(3) -> mode = input.readInt32()
            number(4) -> size = input.readInt32()
            number(5) -> color = input.readUInt32()
            bytes(7) -> text = input.readStringRequireUtf8()
            number(9) -> weight = input.readInt32()
            number(24) -> colorful = input.readEnum() == VIP_GRADUAL_COLOR
            else -> input.skipField(tag)
        }
    }
    if (isCode(mode)) return null
    return DanmakuItem(id, position.toLong(), text, shownMode(mode), size, color, weight, colorful)
}
