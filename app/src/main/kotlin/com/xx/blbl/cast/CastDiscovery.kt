package com.xx.blbl.cast

import android.content.Context
import android.net.wifi.WifiManager
import android.util.Log
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.net.SocketTimeoutException

private const val GROUP = "239.255.255.250"
private const val SSDP_PORT = 1900

/** Lets phones find the receiver at [port] with SSDP. */
internal class CastDiscovery(
    private val context: Context,
    private val uuid: String,
    private val port: Int
) {
    private val targets =
        listOf("upnp:rootdevice", uuid, DEVICE) + SERVICES.keys.map { "$SERVICE$it:1" }
    private var socket: MulticastSocket? = null
    private var lock: WifiManager.MulticastLock? = null

    @Volatile private var closed = false

    fun start() = Thread(::run, "cast-ssdp").start()

    fun close() {
        closed = true
        // Leaving the group sends packets, which the main thread may not do.
        Thread(::leave, "cast-close").start()
    }

    @Synchronized
    private fun leave() {
        socket?.let {
            announce("ssdp:byebye")
            it.close()
        }
        lock?.release()
    }

    private fun run() {
        try {
            join()?.let(::listen)
        } catch (failure: Exception) {
            if (!closed) Log.w(TAG, "Discovery stopped", failure)
        }
    }

    @Synchronized
    private fun join(): MulticastSocket? {
        if (closed) return null
        // Fails on Android 5 and 6 without a Wi-Fi service, so not before run() can catch it.
        val wifi =
            context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager?
        lock = wifi?.createMulticastLock(TAG)?.apply {
            setReferenceCounted(false)
            acquire()
        }
        val joined = MulticastSocket(null).also { socket = it }
        joined.reuseAddress = true
        joined.bind(InetSocketAddress(SSDP_PORT))
        for (link in NetworkInterface.getNetworkInterfaces()) {
            if (!link.isUp || link.isLoopback || !link.supportsMulticast()) continue
            try {
                joined.joinGroup(InetSocketAddress(GROUP, SSDP_PORT), link)
            } catch (unusable: IOException) {
                Log.d(TAG, "No multicast on ${link.name}")
            }
        }
        announce("ssdp:alive")
        return joined
    }

    private fun listen(socket: MulticastSocket) {
        Log.i(TAG, "Listening on port $port")
        socket.soTimeout = 30_000
        val buffer = ByteArray(4096)
        while (!closed) {
            val packet = DatagramPacket(buffer, buffer.size)
            try {
                socket.receive(packet)
            } catch (quiet: SocketTimeoutException) {
                announce("ssdp:alive")
                continue
            }
            val text = String(buffer, 0, packet.length)
            if (text.startsWith("M-SEARCH")) answer(header(text, "ST"), packet)
        }
    }

    private fun answer(wanted: String, search: DatagramPacket) {
        val found =
            targets.filter { wanted == "ssdp:all" || wanted.equals(it, ignoreCase = true) }
        if (found.isEmpty()) return
        send(search.address, search.port, found) { "HTTP/1.1 200 OK\r\nEXT:\r\nST: $it\r\n" }
        Log.i(TAG, "Found by ${search.address.hostAddress}")
    }

    private fun announce(event: String) = send(InetAddress.getByName(GROUP), SSDP_PORT, targets) {
        "NOTIFY * HTTP/1.1\r\nHOST: $GROUP:$SSDP_PORT\r\nNT: $it\r\nNTS: $event\r\n"
    }

    private fun send(to: InetAddress, port: Int, about: List<String>, head: (String) -> String) {
        try {
            DatagramSocket().use { socket ->
                socket.connect(to, port)
                for (target in about) {
                    val name = if (target == uuid) uuid else "$uuid::$target"
                    val text = head(target) + "USN: $name\r\nLOCATION: http://" +
                        "${socket.localAddress.hostAddress}:${this.port}/description.xml\r\n" +
                        "CACHE-CONTROL: max-age=1800\r\n" +
                        "SERVER: Android UPnP/1.0 BBLLFire/1.0\r\n\r\n"
                    socket.send(DatagramPacket(text.toByteArray(), text.length))
                }
            }
        } catch (failure: IOException) {
            Log.d(TAG, "Not sent to $to", failure)
        }
    }
}
