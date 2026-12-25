package com.xx.blbl.cast;

/** UPnP service descriptions, built from "Action:in,in>out,out" lines. */
final class Scpd {
    private static final String[] TRANSPORT = {
        "SetAVTransportURI:InstanceID,CurrentURI,CurrentURIMetaData>",
        "Play:InstanceID,Speed>",
        "Pause:InstanceID>",
        "Stop:InstanceID>",
        "Seek:InstanceID,Unit,Target>",
        "GetTransportInfo:InstanceID>CurrentTransportState,CurrentTransportStatus,CurrentSpeed",
        "GetPositionInfo:InstanceID>Track,TrackDuration,TrackMetaData,TrackURI,RelTime,AbsTime,"
                + "RelCount,AbsCount",
        "GetMediaInfo:InstanceID>NrTracks,MediaDuration,CurrentURI,CurrentURIMetaData,NextURI,"
                + "NextURIMetaData,PlayMedium,RecordMedium,WriteStatus",
        "GetTransportSettings:InstanceID>PlayMode,RecQualityMode",
        "GetCurrentTransportActions:InstanceID>Actions"
    };
    private static final String[] RENDERING = {
        "GetVolume:InstanceID,Channel>CurrentVolume",
        "SetVolume:InstanceID,Channel,DesiredVolume>",
        "GetMute:InstanceID,Channel>CurrentMute"
    };
    private static final String[] CONNECTION = {
        "GetProtocolInfo:>Source,Sink", "GetCurrentConnectionIDs:>ConnectionIDs"
    };

    private Scpd() {}

    static String of(String service) {
        String[] actions = service.equals("AVTransport") ? TRANSPORT
                : service.equals("RenderingControl") ? RENDERING : CONNECTION;
        StringBuilder list = new StringBuilder();
        java.util.TreeSet<String> variables = new java.util.TreeSet<>();
        for (String line : actions) {
            int colon = line.indexOf(':'), arrow = line.indexOf('>');
            list.append("<action><name>").append(line, 0, colon).append("</name><argumentList>");
            arguments(list, variables, line.substring(colon + 1, arrow), "in");
            arguments(list, variables, line.substring(arrow + 1), "out");
            list.append("</argumentList></action>");
        }
        StringBuilder table = new StringBuilder();
        for (String name : variables) {
            String type = name.equals("InstanceID") || name.equals("Track") || name.equals("NrTracks")
                    ? "ui4" : name.endsWith("Volume") ? "ui2" : name.endsWith("Count") ? "i4"
                    : name.endsWith("Mute") ? "boolean" : "string";
            table.append("<stateVariable sendEvents=\"no\"><name>A_ARG_TYPE_").append(name)
                    .append("</name><dataType>").append(type).append("</dataType>");
            if (name.endsWith("Volume"))
                table.append("<allowedValueRange><minimum>0</minimum><maximum>100</maximum>"
                        + "<step>1</step></allowedValueRange>");
            table.append("</stateVariable>");
        }
        return "<?xml version=\"1.0\" encoding=\"utf-8\"?><scpd xmlns=\"urn:schemas-upnp-org"
                + ":service-1-0\"><specVersion><major>1</major><minor>0</minor></specVersion>"
                + "<actionList>" + list + "</actionList><serviceStateTable>" + table
                + "</serviceStateTable></scpd>";
    }

    private static void arguments(
            StringBuilder list, java.util.Set<String> variables, String names, String direction) {
        if (names.isEmpty()) return;
        for (String name : names.split(",")) {
            variables.add(name);
            list.append("<argument><name>").append(name).append("</name><direction>")
                    .append(direction).append("</direction><relatedStateVariable>A_ARG_TYPE_")
                    .append(name).append("</relatedStateVariable></argument>");
        }
    }
}
