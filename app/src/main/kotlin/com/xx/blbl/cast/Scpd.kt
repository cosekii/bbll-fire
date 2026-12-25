package com.xx.blbl.cast

import android.text.TextUtils

internal const val DEVICE = "urn:schemas-upnp-org:device:MediaRenderer:1"
internal const val SERVICE = "urn:schemas-upnp-org:service:"
private const val XML = "<?xml version=\"1.0\" encoding=\"utf-8\"?>"
private const val VERSION = "<specVersion><major>1</major><minor>0</minor></specVersion>"
private const val PERCENT =
    "<allowedValueRange><minimum>0</minimum><maximum>100</maximum><step>1</step></allowedValueRange>"

/** The actions of each service, as "Action:in,in>out,out". */
internal val SERVICES = mapOf(
    "AVTransport" to listOf(
        "SetAVTransportURI:InstanceID,CurrentURI,CurrentURIMetaData>",
        "Play:InstanceID,Speed>",
        "Pause:InstanceID>",
        "Stop:InstanceID>",
        "Seek:InstanceID,Unit,Target>",
        "GetTransportInfo:InstanceID>CurrentTransportState,CurrentTransportStatus,CurrentSpeed",
        "GetPositionInfo:InstanceID>Track,TrackDuration,TrackMetaData,TrackURI,RelTime,AbsTime," +
            "RelCount,AbsCount",
        "GetMediaInfo:InstanceID>NrTracks,MediaDuration,CurrentURI,CurrentURIMetaData,NextURI," +
            "NextURIMetaData,PlayMedium,RecordMedium,WriteStatus",
        "GetTransportSettings:InstanceID>PlayMode,RecQualityMode",
        "GetCurrentTransportActions:InstanceID>Actions"
    ),
    "RenderingControl" to listOf(
        "GetVolume:InstanceID,Channel>CurrentVolume",
        "SetVolume:InstanceID,Channel,DesiredVolume>",
        "GetMute:InstanceID,Channel>CurrentMute"
    ),
    "ConnectionManager" to listOf(
        "GetProtocolInfo:>Source,Sink",
        "GetCurrentConnectionIDs:>ConnectionIDs"
    )
)

internal fun escape(text: String): String = TextUtils.htmlEncode(text)

/** The UPnP descriptions of the TV and its services. */
internal object Scpd {
    fun device(name: String, uuid: String): String {
        val services = SERVICES.keys.joinToString("") {
            "<service><serviceType>$SERVICE$it:1</serviceType>" +
                "<serviceId>urn:upnp-org:serviceId:$it</serviceId><SCPDURL>/$it.xml</SCPDURL>" +
                "<controlURL>/$it/control</controlURL><eventSubURL>/$it/event</eventSubURL>" +
                "</service>"
        }
        return "$XML<root xmlns=\"urn:schemas-upnp-org:device-1-0\">$VERSION<device>" +
            "<deviceType>$DEVICE</deviceType><friendlyName>${escape(name)}</friendlyName>" +
            "<manufacturer>cosekii</manufacturer><modelName>BBLL Fire</modelName>" +
            "<UDN>uuid:$uuid</UDN><dlna:X_DLNADOC xmlns:dlna=\"urn:schemas-dlna-org:device-1-0\">" +
            "DMR-1.50</dlna:X_DLNADOC><serviceList>$services</serviceList></device></root>"
    }

    fun service(actions: List<String>): String {
        val variables = sortedSetOf<String>()

        fun arguments(names: String, direction: String) =
            names.split(',').filter { it.isNotEmpty() }.joinToString("") {
                variables += it
                "<argument><name>$it</name><direction>$direction</direction>" +
                    "<relatedStateVariable>A_ARG_TYPE_$it</relatedStateVariable></argument>"
            }
        val list = actions.joinToString("") {
            val (name, given, returned) = it.split(':', '>')
            "<action><name>$name</name><argumentList>" + arguments(given, "in") +
                arguments(returned, "out") + "</argumentList></action>"
        }
        return "$XML<scpd xmlns=\"urn:schemas-upnp-org:service-1-0\">$VERSION" +
            "<actionList>$list</actionList><serviceStateTable>" +
            variables.joinToString("", transform = ::variable) + "</serviceStateTable></scpd>"
    }

    private fun variable(name: String): String {
        val type = when {
            name in listOf("InstanceID", "Track", "NrTracks") -> "ui4"
            name.endsWith("Volume") -> "ui2"
            name.endsWith("Count") -> "i4"
            name.endsWith("Mute") -> "boolean"
            else -> "string"
        }
        return "<stateVariable sendEvents=\"no\"><name>A_ARG_TYPE_$name</name>" +
            "<dataType>$type</dataType>${if (type == "ui2") PERCENT else ""}</stateVariable>"
    }
}
