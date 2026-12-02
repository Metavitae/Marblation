package com.metavitae.marblation

import android.content.Context
import android.net.wifi.WifiManager
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

/**
 * The 8T and the fan's phone talk over the bar's wifi (no internet, no account): short text messages by UDP broadcast.
 *  8T -> all:  "MB|HELLO|<state>"   every 2 s (building / racing)
 *  8T -> all:  "MB|RACE|<seed>|<route>|<picks>"  when a race starts, then "MB|CLOCK|<seed>|<t>" twice a second
 *  fan -> 8T:  "MB|PICK|<marble>|<name>"
 *  TV view -> 8T:  "MB|WANT"  (opened mid-race) -> the 8T sends that phone the RACE and a CLOCK
 *  RACE's last field is Nightlife's match id (or "mb-<seed>" when no Nightlife is on the wifi)
 */
class Link(ctx: Context) {
    companion object { const val PORT = 47711 }
    private val wifi = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    private var lock: WifiManager.MulticastLock? = null
    private var sock: DatagramSocket? = null
    @Volatile private var running = false
    @Volatile var peer: InetAddress? = null
    var onMessage: ((List<String>, InetAddress) -> Unit)? = null

    fun open() {
        if (running) return
        running = true
        lock = wifi.createMulticastLock("marblation").apply { setReferenceCounted(false); acquire() }
        Thread {
            try {
                val s = DatagramSocket(null).apply { reuseAddress = true; broadcast = true; bind(java.net.InetSocketAddress(PORT)) }
                sock = s
                val buf = ByteArray(8192)
                while (running) {
                    val p = DatagramPacket(buf, buf.size)
                    s.receive(p)
                    val msg = String(p.data, 0, p.length, Charsets.UTF_8)
                    if (!msg.startsWith("MB|")) continue
                    if (isMine(p.address)) continue
                    peer = p.address
                    onMessage?.invoke(msg.split('|'), p.address)
                }
            } catch (e: Exception) { }
        }.apply { isDaemon = true; start() }
    }

    private fun isMine(a: InetAddress): Boolean = try {
        val ip = wifi.connectionInfo.ipAddress
        val mine = byteArrayOf((ip and 0xff).toByte(), (ip shr 8 and 0xff).toByte(), (ip shr 16 and 0xff).toByte(), (ip shr 24 and 0xff).toByte())
        a.address.contentEquals(mine)
    } catch (e: Exception) { false }

    /** To everyone on this wifi. */
    fun broadcast(vararg parts: String) = send(InetAddress.getByName("255.255.255.255"), *parts)
    /** To the phone that last spoke to us (the 8T, from the fan's phone). */
    fun reply(vararg parts: String) { peer?.let { send(it, *parts) } ?: broadcast(*parts) }

    /** To one phone. */
    fun to(a: InetAddress, vararg parts: String) = send(a, *parts)

    private fun send(to: InetAddress, vararg parts: String) {
        val data = (listOf("MB") + parts.toList()).joinToString("|").toByteArray(Charsets.UTF_8)
        Thread { try { (sock ?: DatagramSocket().apply { broadcast = true }).send(DatagramPacket(data, data.size, to, PORT)) } catch (e: Exception) { } }.start()
    }

    fun close() { running = false; try { sock?.close() } catch (e: Exception) { }; sock = null; try { lock?.release() } catch (e: Exception) { } }
}
