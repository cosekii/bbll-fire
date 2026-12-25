package com.xx.blbl.cast;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.Log;
import android.util.Xml;

import com.xx.blbl.AppController;

import org.xmlpull.v1.XmlPullParser;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.MulticastSocket;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.FutureTask;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * A DLNA media renderer for the cast button of the Bilibili phone app. The phone finds it with
 * SSDP and controls it with SOAP; the TV plays the video itself, with its own login.
 *
 * shortcut: no pairing, so anyone on the same Wi-Fi can control the player; add a code shown on
 * the TV before using this on networks shared with strangers.
 */
public final class CastReceiver {
    /** All methods run on the main thread. */
    public interface Player {
        void castPlay(CastRequest request);

        void castUnsupported();

        /** Text typed on a phone: goes to the focused field, or starts a search. */
        void phoneText(String text);

        void castPause(boolean pause);

        void castSeek(long positionMs);

        void castStop();

        Status castStatus();

        /** The video waits for the back key of the remote control. */
        boolean inScreensaver();

        /** Plays after the current video, or now when nothing plays. */
        void queue(CastRequest request);

        /** A button of the phone page; throws NumberFormatException for a bad value. */
        void remote(String command, String value);

        /** What the phone page shows, as JSON. */
        org.json.JSONObject remoteState();
    }

    public static final class Status {
        public final String state;
        public final long positionMs, durationMs;

        public Status(String state, long positionMs, long durationMs) {
            this.state = state;
            this.positionMs = Math.max(0, positionMs);
            this.durationMs = Math.max(0, durationMs);
        }
    }

    public static final String ENABLED = "castEnabled", NAME = "castName";
    private static final String TAG = "BBLLCast", UUID_KEY = "castUuid";
    private static final String GROUP = "239.255.255.250";
    private static final int SSDP_PORT = 1900, HTTP_PORT = 38589, MAX_BODY = 512 * 1024;
    private static final String DEVICE = "urn:schemas-upnp-org:device:MediaRenderer:1";
    private static final String SERVICE = "urn:schemas-upnp-org:service:";
    private static final String[] SERVICES = {
        "AVTransport", "RenderingControl", "ConnectionManager"
    };

    private final Context context;
    private final Player player;
    private static final String SCREENSAVER = "电视在屏保，2 分钟内按遥控器的返回键就开始播放";
    private final String uuid, name;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService clients =
            new ThreadPoolExecutor(0, 8, 30, TimeUnit.SECONDS, new SynchronousQueue<>());
    private final ServerSocket server = new ServerSocket();
    private MulticastSocket ssdp;
    private WifiManager.MulticastLock lock;
    private volatile boolean closed;
    private volatile String uri = "", metadata = "";

    /** Starts the receiver, or returns null when it cannot listen. */
    public static CastReceiver start(Context context, Player player) {
        try {
            return new CastReceiver(context.getApplicationContext(), player);
        } catch (IOException failure) {
            Log.w(TAG, "Cannot start", failure);
            return null;
        }
    }

    private static SharedPreferences preferences() {
        return AppController.instance().getSharedPreferences("BLBL", 0);
    }

    public static String deviceName(Context context) {
        String name = preferences().getString(NAME, "");
        if (!TextUtils.isEmpty(name)) return name;
        name = Build.VERSION.SDK_INT < 25 ? null
                : Settings.Global.getString(context.getContentResolver(), "device_name");
        return "火幕 · " + (TextUtils.isEmpty(name) ? Build.MODEL : name);
    }

    private CastReceiver(Context context, Player player) throws IOException {
        this.context = context;
        this.player = player;
        this.name = deviceName(context);
        String id = preferences().getString(UUID_KEY, "");
        if (id.isEmpty()) {
            id = UUID.randomUUID().toString();
            preferences().edit().putString(UUID_KEY, id).apply();
        }
        this.uuid = id;
        server.setReuseAddress(true);
        try {
            // Fixed, so that a saved phone shortcut keeps working.
            server.bind(new InetSocketAddress(HTTP_PORT));
        } catch (java.net.BindException taken) {
            server.bind(new InetSocketAddress(0));
        }
        new Thread(this::accept, "cast-http").start();
        if (preferences().getBoolean(ENABLED, true)) new Thread(this::discover, "cast-ssdp").start();
    }

    /** Address of the page for phones, or null without a network. */
    public String address() {
        try {
            for (NetworkInterface link : Collections.list(NetworkInterface.getNetworkInterfaces()))
                if (link.isUp() && !link.isLoopback() && !link.isPointToPoint())
                    for (InetAddress address : Collections.list(link.getInetAddresses()))
                        if (address.isSiteLocalAddress() && address instanceof java.net.Inet4Address)
                            return "http://" + address.getHostAddress() + ":" + server.getLocalPort();
        } catch (IOException failure) {
            Log.w(TAG, "No address", failure);
        }
        return null;
    }

    public void close() {
        closed = true;
        closeQuietly(server);
        clients.shutdown();
        // Leaving the group sends packets, which the main thread may not do.
        new Thread(() -> {
            synchronized (this) {
                if (ssdp != null) {
                    announce("ssdp:byebye");
                    ssdp.close();
                }
                if (lock != null && lock.isHeld()) lock.release();
            }
        }, "cast-close").start();
    }

    private static void closeQuietly(java.io.Closeable resource) {
        try {
            resource.close();
        } catch (IOException ignored) {
        }
    }

    // Discovery

    private void discover() {
        try {
            synchronized (this) {
                if (closed) return;
                WifiManager wifi = (WifiManager) context.getSystemService(Context.WIFI_SERVICE);
                if (wifi != null) {
                    lock = wifi.createMulticastLock(TAG);
                    lock.setReferenceCounted(false);
                    lock.acquire();
                }
                ssdp = new MulticastSocket(null);
                ssdp.setReuseAddress(true);
                ssdp.bind(new InetSocketAddress(SSDP_PORT));
                InetSocketAddress group = new InetSocketAddress(GROUP, SSDP_PORT);
                for (NetworkInterface link : Collections.list(NetworkInterface.getNetworkInterfaces()))
                    if (link.isUp() && !link.isLoopback() && link.supportsMulticast())
                        try {
                            ssdp.joinGroup(group, link);
                        } catch (IOException unusable) {
                            Log.d(TAG, "No multicast on " + link.getName());
                        }
                announce("ssdp:alive");
            }
            Log.i(TAG, "Listening as \"" + name + "\" on port " + server.getLocalPort());
            ssdp.setSoTimeout(30_000);
            byte[] buffer = new byte[4096];
            while (!closed) {
                DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                try {
                    ssdp.receive(packet);
                } catch (java.net.SocketTimeoutException quiet) {
                    announce("ssdp:alive");
                    continue;
                }
                String text = new String(packet.getData(), 0, packet.getLength(), "UTF-8");
                if (text.startsWith("M-SEARCH"))
                    answerSearch(header(text, "ST"), packet.getAddress(), packet.getPort());
            }
        } catch (Exception failure) {
            if (!closed) Log.w(TAG, "Discovery stopped", failure);
        }
    }

    private String[] targets() {
        String[] all = new String[SERVICES.length + 3];
        all[0] = "upnp:rootdevice";
        all[1] = "uuid:" + uuid;
        all[2] = DEVICE;
        for (int i = 0; i < SERVICES.length; i++) all[i + 3] = SERVICE + SERVICES[i] + ":1";
        return all;
    }

    private String identity(String target, String address) {
        String self = "uuid:" + uuid;
        return "USN: " + (target.equals(self) ? self : self + "::" + target)
                + "\r\nLOCATION: http://" + address + ":" + server.getLocalPort()
                + "/description.xml\r\nCACHE-CONTROL: max-age=1800\r\n"
                + "SERVER: Android UPnP/1.0 BBLLFire/1.0\r\n";
    }

    private void answerSearch(String wanted, InetAddress phone, int port) {
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.connect(phone, port);
            String address = socket.getLocalAddress().getHostAddress();
            boolean known = false;
            for (String target : targets())
                if (wanted.equals("ssdp:all") || wanted.equalsIgnoreCase(target)) {
                    known = true;
                    byte[] data = ("HTTP/1.1 200 OK\r\nEXT:\r\nST: " + target + "\r\n"
                            + identity(target, address) + "\r\n").getBytes("UTF-8");
                    socket.send(new DatagramPacket(data, data.length));
                }
            if (known) Log.i(TAG, "Found by " + phone.getHostAddress());
        } catch (IOException failure) {
            Log.d(TAG, "Search not answered", failure);
        }
    }

    private void announce(String event) {
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.connect(InetAddress.getByName(GROUP), SSDP_PORT);
            String address = socket.getLocalAddress().getHostAddress();
            for (String target : targets()) {
                byte[] data = ("NOTIFY * HTTP/1.1\r\nHOST: " + GROUP + ":" + SSDP_PORT + "\r\nNT: "
                        + target + "\r\nNTS: " + event + "\r\n" + identity(target, address)
                        + "\r\n").getBytes("UTF-8");
                socket.send(new DatagramPacket(data, data.length));
            }
        } catch (IOException failure) {
            Log.d(TAG, "Not announced", failure);
        }
    }

    // Control

    private void accept() {
        while (!closed) {
            Socket socket;
            try {
                socket = server.accept();
            } catch (IOException stopped) {
                return;
            }
            try {
                clients.execute(() -> serve(socket));
            } catch (java.util.concurrent.RejectedExecutionException busy) {
                closeQuietly(socket);
            }
        }
    }

    private void serve(Socket socket) {
        try (Socket client = socket) {
            client.setSoTimeout(10_000);
            InputStream in = new BufferedInputStream(client.getInputStream());
            String head = readHead(in);
            String[] request = head.split("\r\n", 2)[0].split(" ");
            if (request.length < 2) return;
            String length = header(head, "Content-Length");
            int size = length.isEmpty() ? 0 : Integer.parseInt(length);
            if (size < 0 || size > MAX_BODY) throw new IOException("Body of " + size + " bytes");
            if (header(head, "Expect").equalsIgnoreCase("100-continue"))
                client.getOutputStream().write("HTTP/1.1 100 Continue\r\n\r\n".getBytes("UTF-8"));
            byte[] body = new byte[size];
            new DataInputStream(in).readFully(body);
            String status = "200 OK", extra = "", answer = "", type = "text/xml";
            switch (request[0]) {
                case "GET":
                    if (request[1].equals("/")) type = "text/html";
                    if (request[1].equals("/state")) {
                        type = "application/json";
                        answer = onMain(player::remoteState).put("volume", volume(-1))
                                .put("name", name).toString();
                        break;
                    }
                    answer = document(request[1]);
                    if (answer == null) {
                        status = "404 Not Found";
                        answer = "";
                    }
                    break;
                case "POST":
                    if (request[1].equals("/share") || request[1].equals("/type")
                            || request[1].equals("/queue") || request[1].equals("/remote")) {
                        type = "text/plain";
                        // Other web sites open on the phone must not control the TV.
                        String origin = header(head, "Origin");
                        if (!origin.isEmpty() && !origin.equals("http://"
                                + client.getLocalAddress().getHostAddress() + ":"
                                + client.getLocalPort())) {
                            status = "403 Forbidden";
                            break;
                        }
                        answer = fromPhone(request[1], new String(body, "UTF-8"));
                        if (answer == null) {
                            status = "400 Bad Request";
                            answer = request[1].equals("/remote") ? "电视不认识这个操作"
                                    : "没有找到 B 站视频，请复制视频的分享链接再试";
                        }
                        break;
                    }
                    String action = header(head, "SOAPAction").replace("\"", "");
                    String service = action.substring(0, Math.max(0, action.indexOf('#')));
                    action = action.substring(action.indexOf('#') + 1);
                    Log.i(TAG, "Action " + action);
                    String result = perform(action, fields(new String(body, "UTF-8")));
                    if (result == null) status = "500 Internal Server Error";
                    answer = envelope(result == null
                            ? "<s:Fault><faultcode>s:Client</faultcode><faultstring>UPnPError"
                                    + "</faultstring><detail><UPnPError xmlns=\"urn:schemas-upnp-org"
                                    + ":control-1-0\"><errorCode>716</errorCode><errorDescription>"
                                    + "Resource not found</errorDescription></UPnPError></detail>"
                                    + "</s:Fault>"
                            : "<u:" + escape(action) + "Response xmlns:u=\"" + escape(service)
                                    + "\">" + result + "</u:" + escape(action) + "Response>");
                    break;
                case "SUBSCRIBE":
                    // shortcut: no state events are sent, add them if a phone does not poll.
                    extra = "SID: uuid:" + UUID.randomUUID() + "\r\nTIMEOUT: Second-1800\r\n";
                    break;
                default:
                    break;
            }
            byte[] data = answer.getBytes("UTF-8");
            client.getOutputStream().write(("HTTP/1.1 " + status
                    + "\r\nContent-Type: " + type + "; charset=\"utf-8\"\r\nContent-Length: "
                    + data.length + "\r\nConnection: close\r\n" + extra + "\r\n").getBytes("UTF-8"));
            client.getOutputStream().write(data);
        } catch (Exception failure) {
            Log.w(TAG, "Request failed: " + failure);
        }
    }

    private static final java.util.List<String> KEYS = java.util.Arrays.asList(
            "DPAD_UP", "DPAD_DOWN", "DPAD_LEFT", "DPAD_RIGHT", "DPAD_CENTER", "BACK", "MENU");

    /** Returns what to tell the phone, or null when the text makes no sense. */
    private String fromPhone(String path, String text) throws Exception {
        if (path.equals("/remote")) {
            String[] parts = (text.trim() + " ").split(" ", 2);
            String command = parts[0], value = parts[1].trim();
            try {
                if (command.equals("volume")) volume(Math.max(0, Math.min(100, Integer.parseInt(value))));
                else if (command.equals("key")) {
                    if (!KEYS.contains(value)) return null;
                    // Reaches dialogs too, and only ever this app's own windows.
                    new android.app.Instrumentation().sendKeyDownUpSync(
                            android.view.KeyEvent.keyCodeFromString("KEYCODE_" + value));
                } else
                    onMain(() -> {
                        player.remote(command, value);
                        return null;
                    });
            } catch (java.util.concurrent.ExecutionException | IllegalArgumentException
                    | SecurityException refused) {
                Log.w(TAG, "Remote " + command + " refused: " + refused);
                return null;
            }
            return "";
        }
        if (path.equals("/type")) {
            String typed = text.trim();
            main.post(() -> player.phoneText(typed));
            return "已发到电视";
        }
        CastRequest request = shared(text);
        if (request == null) return null;
        if (path.equals("/queue")) {
            main.post(() -> player.queue(request));
            return player.inScreensaver() ? SCREENSAVER : "已加入电视的播放队列";
        }
        main.post(() -> player.castPlay(request));
        return player.inScreensaver() ? SCREENSAVER : "正在电视上播放";
    }

    /** Finds the video in what a phone sent; asks the network for short links. */
    public static CastRequest shared(String text) {
        // Shortcuts may send plain text, a form or JSON.
        text = text.replace("\\/", "/");
        if (text.contains("%2F") || text.contains("%2f"))
            try {
                text = java.net.URLDecoder.decode(text, "UTF-8");
            } catch (IllegalArgumentException | java.io.UnsupportedEncodingException notEncoded) {
                Log.d(TAG, "Not URL encoded");
            }
        CastRequest request = CastRequest.fromShare(text);
        Log.i(TAG, "Shared " + request);
        // The phone app shares "【title-哔哩哔哩】 https://b23.tv/…".
        java.util.regex.Matcher title =
                java.util.regex.Pattern.compile("【(.{1,200}?)(?:-哔哩哔哩)?】").matcher(text);
        if (request != null && title.find()) request.title = title.group(1);
        return request;
    }

    private static String readHead(InputStream in) throws IOException {
        ByteArrayOutputStream head = new ByteArrayOutputStream();
        for (int end = 0; end < 4; ) {
            int next = in.read();
            if (next < 0 || head.size() > 16 * 1024) throw new IOException("Bad request head");
            head.write(next);
            end = next == (end % 2 == 0 ? '\r' : '\n') ? end + 1 : next == '\r' ? 1 : 0;
        }
        return head.toString("UTF-8");
    }

    static String header(String head, String name) {
        for (String line : head.split("\r?\n"))
            if (line.regionMatches(true, 0, name + ":", 0, name.length() + 1))
                return line.substring(name.length() + 1).trim();
        return "";
    }

    /** Text of every element by local name; the parser also undoes the escaping. */
    static Map<String, String> fields(String xml) {
        Map<String, String> values = new HashMap<>();
        try {
            XmlPullParser parser = Xml.newPullParser();
            parser.setInput(new StringReader(xml));
            String tag = "";
            for (int event; (event = parser.next()) != XmlPullParser.END_DOCUMENT; ) {
                if (event == XmlPullParser.START_TAG) {
                    String full = parser.getName();
                    tag = full.substring(full.indexOf(':') + 1);
                } else if (event == XmlPullParser.TEXT && !tag.isEmpty())
                    values.put(tag, (values.containsKey(tag) ? values.get(tag) : "") + parser.getText());
                else if (event == XmlPullParser.END_TAG) tag = "";
            }
        } catch (Exception malformed) {
            Log.d(TAG, "Malformed XML: " + malformed.getClass().getSimpleName());
        }
        return values;
    }

    private static String field(Map<String, String> values, String name) {
        String value = values.get(name);
        return value == null ? "" : value.trim();
    }

    /** Returns the response arguments, or null when the phone sent something we cannot play. */
    private String perform(String action, Map<String, String> arguments) throws Exception {
        switch (action) {
            case "SetAVTransportURI":
                String address = field(arguments, "CurrentURI");
                String details = field(arguments, "CurrentURIMetaData");
                Map<String, String> item = fields(details);
                String title = field(item, "title");
                CastRequest request = CastRequest.parse(field(item, "longDescription"), title);
                if (request == null && address.contains("_nva_ext_="))
                    request = CastRequest.parse(address, title);
                if (request == null) {
                    Log.w(TAG, "No video id, metadata fields " + item.keySet());
                    main.post(player::castUnsupported);
                    return null;
                }
                uri = address;
                metadata = details;
                Log.i(TAG, "Play " + request);
                CastRequest play = request;
                main.post(() -> player.castPlay(play));
                return "";
            case "Play":
                main.post(() -> player.castPause(false));
                return "";
            case "Pause":
                main.post(() -> player.castPause(true));
                return "";
            case "Stop":
                main.post(player::castStop);
                return "";
            case "Seek":
                long target = parseTime(field(arguments, "Target"));
                if (target >= 0) main.post(() -> player.castSeek(target));
                return "";
            case "GetTransportInfo":
                return "<CurrentTransportState>" + status().state + "</CurrentTransportState>"
                        + "<CurrentTransportStatus>OK</CurrentTransportStatus>"
                        + "<CurrentSpeed>1</CurrentSpeed>";
            case "GetPositionInfo":
                Status now = status();
                String position = time(now.positionMs);
                return "<Track>1</Track><TrackDuration>" + time(now.durationMs)
                        + "</TrackDuration><TrackMetaData>" + escape(metadata)
                        + "</TrackMetaData><TrackURI>" + escape(uri) + "</TrackURI><RelTime>"
                        + position + "</RelTime><AbsTime>" + position + "</AbsTime>"
                        + "<RelCount>2147483647</RelCount><AbsCount>2147483647</AbsCount>";
            case "GetMediaInfo":
                return "<NrTracks>1</NrTracks><MediaDuration>" + time(status().durationMs)
                        + "</MediaDuration><CurrentURI>" + escape(uri)
                        + "</CurrentURI><CurrentURIMetaData>" + escape(metadata)
                        + "</CurrentURIMetaData><NextURI></NextURI><NextURIMetaData>"
                        + "</NextURIMetaData><PlayMedium>NETWORK</PlayMedium>"
                        + "<RecordMedium>NOT_IMPLEMENTED</RecordMedium>"
                        + "<WriteStatus>NOT_IMPLEMENTED</WriteStatus>";
            case "GetVolume":
                return "<CurrentVolume>" + volume(-1) + "</CurrentVolume>";
            case "SetVolume":
                volume(Math.max(0, Math.min(100,
                        Integer.parseInt(field(arguments, "DesiredVolume")))));
                return "";
            case "GetMute":
                return "<CurrentMute>0</CurrentMute>";
            case "GetProtocolInfo":
                return "<Source></Source><Sink>http-get:*:video/mp4:*</Sink>";
            case "GetTransportSettings":
                return "<PlayMode>NORMAL</PlayMode>"
                        + "<RecQualityMode>NOT_IMPLEMENTED</RecQualityMode>";
            case "GetCurrentTransportActions":
                return "<Actions>Play,Pause,Stop,Seek</Actions>";
            case "GetCurrentConnectionIDs":
                return "<ConnectionIDs>0</ConnectionIDs>";
            default:
                return "";
        }
    }

    private Status status() throws Exception {
        return onMain(player::castStatus);
    }

    private <T> T onMain(java.util.concurrent.Callable<T> work) throws Exception {
        FutureTask<T> task = new FutureTask<>(work);
        main.post(task);
        return task.get(3, TimeUnit.SECONDS);
    }

    private int volume(int percent) {
        android.media.AudioManager audio =
                (android.media.AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        int stream = android.media.AudioManager.STREAM_MUSIC;
        int max = Math.max(1, audio.getStreamMaxVolume(stream));
        if (percent >= 0) audio.setStreamVolume(stream, Math.round(percent * max / 100f), 0);
        return Math.round(audio.getStreamVolume(stream) * 100f / max);
    }

    static String time(long ms) {
        long seconds = ms / 1000;
        return String.format(Locale.US, "%02d:%02d:%02d",
                seconds / 3600, seconds / 60 % 60, seconds % 60);
    }

    static long parseTime(String text) {
        double seconds = 0;
        try {
            for (String part : text.split(":")) seconds = seconds * 60 + Double.parseDouble(part);
        } catch (NumberFormatException malformed) {
            return -1;
        }
        return (long) (seconds * 1000);
    }

    // Descriptions

    private static String escape(String text) {
        return TextUtils.htmlEncode(text);
    }

    private static String envelope(String body) {
        return "<?xml version=\"1.0\" encoding=\"utf-8\"?><s:Envelope xmlns:s=\"http://schemas"
                + ".xmlsoap.org/soap/envelope/\" s:encodingStyle=\"http://schemas.xmlsoap.org/soap"
                + "/encoding/\"><s:Body>" + body + "</s:Body></s:Envelope>";
    }

    private String document(String path) throws IOException {
        if (path.equals("/"))
            try (InputStream page = context.getAssets().open("phone.html")) {
                byte[] data = new byte[page.available()];
                new DataInputStream(page).readFully(data);
                return new String(data, "UTF-8");
            }
        if (path.equals("/description.xml")) {
            StringBuilder services = new StringBuilder();
            for (String service : SERVICES)
                services.append("<service><serviceType>").append(SERVICE).append(service)
                        .append(":1</serviceType><serviceId>urn:upnp-org:serviceId:")
                        .append(service).append("</serviceId><SCPDURL>/").append(service)
                        .append(".xml</SCPDURL><controlURL>/").append(service)
                        .append("/control</controlURL><eventSubURL>/").append(service)
                        .append("/event</eventSubURL></service>");
            return "<?xml version=\"1.0\" encoding=\"utf-8\"?><root xmlns=\"urn:schemas-upnp-org"
                    + ":device-1-0\"><specVersion><major>1</major><minor>0</minor></specVersion>"
                    + "<device><deviceType>" + DEVICE + "</deviceType><friendlyName>"
                    + escape(name) + "</friendlyName><manufacturer>cosekii</manufacturer>"
                    + "<modelName>BBLL Fire</modelName><UDN>uuid:" + uuid + "</UDN>"
                    + "<dlna:X_DLNADOC xmlns:dlna=\"urn:schemas-dlna-org:device-1-0\">DMR-1.50"
                    + "</dlna:X_DLNADOC><serviceList>" + services + "</serviceList></device></root>";
        }
        for (String service : SERVICES)
            if (path.equals("/" + service + ".xml")) return Scpd.of(service);
        return null;
    }
}
