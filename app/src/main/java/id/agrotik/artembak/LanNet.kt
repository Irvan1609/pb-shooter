package id.agrotik.artembak

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.util.concurrent.Executors

/**
 * Jaringan WiFi lokal tanpa server: setiap HP mengirim pesan JSON lewat UDP broadcast ke semua HP lain
 * di WiFi/hotspot yang sama. Tidak butuh internet.
 */
class LanNet(context: Context, private val onMessage: (JSONObject) -> Unit) {
    companion object {
        const val PORT = 47800
        const val GAME = "artembak1"
    }

    /** Penanda unik per sesi, untuk mengabaikan pesan dari diri sendiri. */
    val uid: String = java.util.UUID.randomUUID().toString().take(8)

    private val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private val lock = wifi.createMulticastLock("artembak").apply { setReferenceCounted(false) }
    private val sender = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var socket: DatagramSocket? = null
    @Volatile private var running = false

    fun start() {
        if (running) return
        running = true
        lock.acquire()
        Thread({
            try {
                val s = DatagramSocket(null).apply {
                    reuseAddress = true
                    broadcast = true
                    bind(InetSocketAddress(PORT))
                }
                socket = s
                val buf = ByteArray(2048)
                while (running) {
                    val p = DatagramPacket(buf, buf.size)
                    s.receive(p)
                    val msg = try { JSONObject(String(p.data, 0, p.length, Charsets.UTF_8)) } catch (e: Exception) { null }
                    if (msg != null && msg.optString("g") == GAME && msg.optString("u") != uid) {
                        main.post { onMessage(msg) }
                    }
                }
            } catch (e: Exception) {
                // Socket ditutup saat stop(); abaikan.
            }
        }, "artembak-rx").start()
    }

    fun send(msg: JSONObject, repeat: Int = 1) {
        msg.put("g", GAME).put("u", uid)
        val data = msg.toString().toByteArray(Charsets.UTF_8)
        sender.execute {
            val s = socket ?: return@execute
            val targets = broadcastAddresses()
            repeat(repeat) {
                for (a in targets) {
                    try { s.send(DatagramPacket(data, data.size, a, PORT)) } catch (e: Exception) { }
                }
                if (repeat > 1) Thread.sleep(40)
            }
        }
    }

    fun stop() {
        running = false
        socket?.close()
        socket = null
        if (lock.isHeld) lock.release()
    }

    /** 255.255.255.255 + alamat broadcast tiap antarmuka aktif (WiFi biasa maupun hotspot). */
    private fun broadcastAddresses(): List<InetAddress> {
        val list = mutableListOf<InetAddress>(InetAddress.getByName("255.255.255.255"))
        try {
            for (ni in NetworkInterface.getNetworkInterfaces()) {
                if (!ni.isUp || ni.isLoopback) continue
                for (ia in ni.interfaceAddresses) ia.broadcast?.let { if (it !in list) list.add(it) }
            }
        } catch (e: Exception) { }
        return list
    }

    /** Alamat IPv4 HP ini di jaringan lokal, untuk ditampilkan. */
    fun localIp(): String? = try {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { it is java.net.Inet4Address }?.hostAddress
    } catch (e: Exception) { null }
}
