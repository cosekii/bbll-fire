package com.xx.blbl.cast

import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.Xml
import androidx.core.text.htmlEncode
import java.util.Locale
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt
import org.xmlpull.v1.XmlPullParser

private const val REFUSED =
    "<s:Fault><faultcode>s:Client</faultcode><faultstring>UPnPError</faultstring><detail>" +
        "<UPnPError xmlns=\"urn:schemas-upnp-org:control-1-0\"><errorCode>716</errorCode>" +
        "<errorDescription>Resource not found</errorDescription></UPnPError></detail></s:Fault>"

/** Does what the cast controls of the phone app ask for with SOAP. */
internal class CastControl(context: Context, private val player: CastReceiver.Player) {
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val main = Handler(Looper.getMainLooper())

    @Volatile private var uri = ""

    @Volatile private var metadata = ""

    fun post(work: () -> Unit) {
        main.post(work)
    }

    /** Runs [work] on the main thread and waits for its result. */
    fun <T> onMain(work: () -> T): T {
        val task = FutureTask(work)
        main.post(task)
        return task.get(3, TimeUnit.SECONDS)
    }

    /** The volume in percent. */
    var volume: Int
        get() = (audio.getStreamVolume(AudioManager.STREAM_MUSIC) * 100f / maxVolume()).roundToInt()
        set(percent) {
            val level = (percent.coerceIn(0, 100) * maxVolume() / 100f).roundToInt()
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, level, 0)
        }

    private fun maxVolume() = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)

    /** Answers a request whose SOAPAction header is "[service]#[name]". */
    fun answer(service: String, name: String, body: String): Answer {
        Log.i(TAG, "Action $name")
        val result = perform(name, fields(body))
        val action = name.htmlEncode()
        val content = if (result == null) {
            REFUSED
        } else {
            "<u:${action}Response xmlns:u=\"${service.htmlEncode()}\">$result</u:${action}Response>"
        }
        val text = "<?xml version=\"1.0\" encoding=\"utf-8\"?>" +
            "<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\"" +
            " s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\">" +
            "<s:Body>$content</s:Body></s:Envelope>"
        return Answer(text, status = if (result == null) "500 Internal Server Error" else OK)
    }

    /** The response arguments, or null when the phone sent something the TV cannot play. */
    private fun perform(action: String, arguments: Map<String, String>): String? {
        when (action) {
            "SetAVTransportURI" -> return if (play(arguments)) "" else null

            "Play" -> post { player.castPause(false) }

            "Pause" -> post { player.castPause(true) }

            "Stop" -> post(player::castStop)

            "Seek" -> {
                val target = parseTime(arguments.text("Target"))
                if (target >= 0) post { player.castSeek(target) }
            }

            "SetVolume" -> volume = arguments.text("DesiredVolume").toInt()
        }
        return report(action)
    }

    /** What a question asks for; empty for a command or an unknown action. */
    private fun report(action: String) = when (action) {
        "GetTransportInfo" ->
            "<CurrentTransportState>${status().state}</CurrentTransportState>" +
                "<CurrentTransportStatus>OK</CurrentTransportStatus>" +
                "<CurrentSpeed>1</CurrentSpeed>"

        "GetPositionInfo" -> {
            val status = status()
            val position = time(status.positionMs)
            "<Track>1</Track><TrackDuration>${time(status.durationMs)}</TrackDuration>" +
                "<TrackMetaData>${metadata.htmlEncode()}</TrackMetaData>" +
                "<TrackURI>${uri.htmlEncode()}</TrackURI>" +
                "<RelTime>$position</RelTime><AbsTime>$position</AbsTime>" +
                "<RelCount>2147483647</RelCount><AbsCount>2147483647</AbsCount>"
        }

        "GetMediaInfo" ->
            "<NrTracks>1</NrTracks>" +
                "<MediaDuration>${time(status().durationMs)}</MediaDuration>" +
                "<CurrentURI>${uri.htmlEncode()}</CurrentURI>" +
                "<CurrentURIMetaData>${metadata.htmlEncode()}</CurrentURIMetaData>" +
                "<NextURI></NextURI><NextURIMetaData></NextURIMetaData>" +
                "<PlayMedium>NETWORK</PlayMedium><RecordMedium>NOT_IMPLEMENTED</RecordMedium>" +
                "<WriteStatus>NOT_IMPLEMENTED</WriteStatus>"

        "GetVolume" -> "<CurrentVolume>$volume</CurrentVolume>"

        "GetMute" -> "<CurrentMute>0</CurrentMute>"

        "GetProtocolInfo" -> "<Source></Source><Sink>http-get:*:video/mp4:*</Sink>"

        "GetTransportSettings" ->
            "<PlayMode>NORMAL</PlayMode><RecQualityMode>NOT_IMPLEMENTED</RecQualityMode>"

        "GetCurrentTransportActions" -> "<Actions>Play,Pause,Stop,Seek</Actions>"

        "GetCurrentConnectionIDs" -> "<ConnectionIDs>0</ConnectionIDs>"

        else -> ""
    }

    private fun play(arguments: Map<String, String>): Boolean {
        val address = arguments.text("CurrentURI")
        val details = arguments.text("CurrentURIMetaData")
        val item = fields(details)
        val title = item.text("title")
        val request = CastRequest.parse(item.text("longDescription"), title)
            ?: address.takeIf { "_nva_ext_=" in it }?.let { CastRequest.parse(it, title) }
        if (request == null) {
            Log.w(TAG, "No video id, metadata fields ${item.keys}")
            post(player::castUnsupported)
            return false
        }
        uri = address
        metadata = details
        Log.i(TAG, "Play $request")
        post { player.castPlay(request) }
        return true
    }

    private fun status() = onMain(player::castStatus)

    /** Text of every element by local name; the parser also undoes the escaping. */
    private fun fields(xml: String): Map<String, String> {
        val values = HashMap<String, String>()
        try {
            val parser = Xml.newPullParser()
            parser.setInput(xml.reader())
            var tag = ""
            while (parser.next() != XmlPullParser.END_DOCUMENT) {
                when (parser.eventType) {
                    XmlPullParser.START_TAG -> tag = parser.name.substringAfter(':')
                    XmlPullParser.END_TAG -> tag = ""
                    else -> if (tag.isNotEmpty()) values[tag] = values[tag].orEmpty() + parser.text
                }
            }
        } catch (malformed: Exception) {
            Log.d(TAG, "Malformed XML: ${malformed.javaClass.simpleName}")
        }
        return values
    }

    private fun Map<String, String>.text(name: String) = this[name].orEmpty().trim()

    private fun time(ms: Long): String {
        val seconds = ms / 1000
        return "%02d:%02d:%02d"
            .format(Locale.US, seconds / 3600, seconds / 60 % 60, seconds % 60)
    }

    private fun parseTime(text: String): Long {
        val seconds = text.split(':').fold(0.0) { sum, part ->
            sum * 60 + (part.toDoubleOrNull() ?: return -1)
        }
        return (seconds * 1000).toLong()
    }
}
