package com.focusguard.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.LruCache
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ExecutorService
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class DnsVpnService : VpnService() {

    companion object {
        const val ACTION_STOP = "com.focusguard.app.STOP_VPN"
        const val ACTION_MASTER_PAUSE = "com.focusguard.app.MASTER_PAUSE_VPN"
        private const val CHANNEL_ID = "focusguard_vpn_channel"
        private const val NOTIF_ID = 101
        private const val UPSTREAM_DNS_PRIMARY = "1.1.1.1"
        private const val UPSTREAM_DNS_SECONDARY = "9.9.9.9"
        private const val TUNNEL_DNS_V4 = "10.0.0.1"
        private const val TUNNEL_DNS_V6 = "fd00:1:fd00::1"
        private const val DNS_BUFFER_BYTES = 4096
        private const val CACHE_TTL_MS = 60_000L

        @Volatile
        var isTunnelActive: Boolean = false
            private set

        private val sessionBlockedDnsCount = AtomicInteger(0)
        fun getSessionBlockedCount(): Int = sessionBlockedDnsCount.get()

        internal fun patchDnsTransactionId(cachedResponse: ByteArray, queryPacket: ByteArray, dnsOffset: Int): ByteArray {
            val out = cachedResponse.copyOf()
            if (out.size >= 2 && dnsOffset + 1 < queryPacket.size) {
                out[0] = queryPacket[dnsOffset]
                out[1] = queryPacket[dnsOffset + 1]
            }
            return out
        }

        internal fun extractQuestionKey(packet: ByteArray, dnsOffset: Int, packetLen: Int, domain: String): String {
            var pos = dnsOffset + 12
            while (pos < packetLen) {
                val len = packet[pos].toInt() and 0xFF
                if (len == 0) {
                    pos++
                    break
                }
                if ((len and 0xC0) != 0) {
                    pos += 2
                    break
                }
                pos += 1 + len
            }
            val qtype = if (pos + 1 < packetLen) {
                ((packet[pos].toInt() and 0xFF) shl 8) or (packet[pos + 1].toInt() and 0xFF)
            } else {
                1
            }
            return "$domain:$qtype"
        }

        internal fun resolveUpstreamCandidates(
            primary: InetAddress?,
            fallback: List<InetAddress>,
            secondary: InetAddress?
        ): List<InetAddress> = buildList {
            primary?.let(::add)
            fallback.forEach { if (it !in this) add(it) }
            secondary?.let { if (it !in this) add(it) }
        }
    }

    private data class CachedDnsEntry(
        val response: ByteArray,
        val expiresAtElapsedMs: Long
    )

    private val lifecycleLock = Any()
    private var vpnInterface: ParcelFileDescriptor? = null
    private var workerThread: Thread? = null
    private var pool: ExecutorService? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    @Volatile
    private var fallbackDnsServers: List<InetAddress> = emptyList()

    private val primaryUpstreamAddress: InetAddress? by lazy {
        runCatching { InetAddress.getByName(UPSTREAM_DNS_PRIMARY) }.getOrNull()
    }
    private val secondaryUpstreamAddress: InetAddress? by lazy {
        runCatching { InetAddress.getByName(UPSTREAM_DNS_SECONDARY) }.getOrNull()
    }

    private val dnsResponseCache = LruCache<String, CachedDnsEntry>(256)

    @Volatile
    private var running = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopVpn(userRequested = true)
                return START_NOT_STICKY
            }
            ACTION_MASTER_PAUSE -> {
                stopVpn(userRequested = false)
                return START_NOT_STICKY
            }
        }
        val authorizationGranted = runCatching { VpnService.prepare(this) == null }.getOrDefault(false)
        if (!VpnStartupPolicy.shouldStart(
                masterActive = FocusPrefs.isMasterActive(this),
                vpnConfigured = FocusPrefs.isVpnEnabled(this),
                authorizationGranted = authorizationGranted
            )
        ) {
            stopVpn(userRequested = false)
            return START_NOT_STICKY
        }
        startVpn()
        return START_STICKY
    }

    private fun startVpn() {
        synchronized(lifecycleLock) {
            if (running) return
            startForegroundNotification()
            DomainBlocklist.ensureLoaded(this)
            registerUnderlyingNetworkCallback()

            val builder = Builder()
                .setSession("FocusGuard DNS Shield")
                // Capture IPv4 DNS
                .addAddress("10.0.0.2", 32)
                .addDnsServer(TUNNEL_DNS_V4)
                .addRoute(TUNNEL_DNS_V4, 32)
                // Capture IPv6 DNS (prevents carrier IPv6 DNS leaks on 4G/5G/Wi-Fi)
                .addAddress("fd00:1:fd00::2", 128)
                .addDnsServer(TUNNEL_DNS_V6)
                .addRoute(TUNNEL_DNS_V6, 128)
                // Blackhole hardcoded DoH/DoT resolver IPs so browsers fall back to local DNS
                .addRoute("8.8.8.8", 32)
                .addRoute("8.8.4.4", 32)
                .addRoute("1.0.0.1", 32)
                .addRoute("149.112.112.112", 32)
                .addRoute("208.67.222.222", 32)
                .addRoute("208.67.220.220", 32)
                .addRoute("94.140.14.14", 32)
                .addRoute("94.140.15.15", 32)
                .addRoute("2001:4860:4860::8888", 128)
                .addRoute("2001:4860:4860::8844", 128)
                .addRoute("2606:4700:4700::1001", 128)
                .addRoute("2620:fe::fe", 128)
                .addRoute("2620:fe::9", 128)
                .setMtu(1280)
                .setBlocking(true)

            runCatching { builder.addDisallowedApplication(packageName) }

            val established = runCatching { builder.establish() }.getOrNull()
            finishStartWithInterface(established)
        }
    }

    internal fun finishStartWithInterface(established: ParcelFileDescriptor?) {
        synchronized(lifecycleLock) {
            if (established == null) {
                isTunnelActive = false
                running = false
                unregisterUnderlyingNetworkCallback()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return
            }
            vpnInterface = established
            FocusPrefs.setVpnEnabled(this, true)
            running = true
            isTunnelActive = true
            pool = ThreadPoolExecutor(
                4,
                8,
                30L,
                TimeUnit.SECONDS,
                ArrayBlockingQueue(64),
                ThreadPoolExecutor.DiscardOldestPolicy()
            )

            workerThread = Thread {
                runPacketLoop()
            }.apply {
                name = "FocusGuardDnsLoop"
                start()
            }
        }
    }

    private fun registerUnderlyingNetworkCallback() {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        if (networkCallback != null) return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                updateFallbackDnsFromNetwork(cm, network)
            }

            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                refreshFallbackDns(linkProperties)
            }

            override fun onLost(network: Network) {
                val active = cm.activeNetwork
                if (active != null) {
                    updateFallbackDnsFromNetwork(cm, active)
                } else {
                    fallbackDnsServers = emptyList()
                }
            }
        }
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .build()
        runCatching {
            cm.registerNetworkCallback(request, callback)
            networkCallback = callback
            cm.activeNetwork?.let { updateFallbackDnsFromNetwork(cm, it) }
        }
    }

    private fun unregisterUnderlyingNetworkCallback() {
        val callback = networkCallback ?: return
        networkCallback = null
        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        runCatching { cm.unregisterNetworkCallback(callback) }
    }

    private fun updateFallbackDnsFromNetwork(cm: ConnectivityManager, network: Network) {
        val caps = runCatching { cm.getNetworkCapabilities(network) }.getOrNull() ?: return
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)) return
        val lp = runCatching { cm.getLinkProperties(network) }.getOrNull() ?: return
        refreshFallbackDns(lp)
    }

    private fun refreshFallbackDns(linkProperties: LinkProperties) {
        val filtered = linkProperties.dnsServers
            .filter { addr ->
                !addr.isLoopbackAddress &&
                    addr.hostAddress != TUNNEL_DNS_V4 &&
                    addr.hostAddress != TUNNEL_DNS_V6
            }
            .sortedByDescending { it is Inet4Address }
        fallbackDnsServers = filtered
    }

    private fun runPacketLoop() {
        val pfd = vpnInterface ?: return
        val input = FileInputStream(pfd.fileDescriptor)
        val output = FileOutputStream(pfd.fileDescriptor)
        val buffer = ByteArray(DNS_BUFFER_BYTES)

        while (running) {
            val length = try {
                input.read(buffer)
            } catch (_: Exception) {
                break
            }
            if (length <= 28) continue

            val version = (buffer[0].toInt() ushr 4) and 0x0F
            if (version == 4) {
                handleIpv4Packet(buffer, length, output)
            } else if (version == 6) {
                handleIpv6Packet(buffer, length, output)
            }
        }
    }

    private fun handleIpv4Packet(buffer: ByteArray, length: Int, output: FileOutputStream) {
        val ihl = (buffer[0].toInt() and 0x0F) * 4
        if (ihl < 20 || length < ihl + 8) return

        val protocol = buffer[9].toInt() and 0xFF
        if (protocol != 17) return // Drop TCP/non-UDP (blocks DoH over HTTPS to 8.8.8.8/1.0.0.1)

        val srcPort = ((buffer[ihl].toInt() and 0xFF) shl 8) or (buffer[ihl + 1].toInt() and 0xFF)
        val dstPort = ((buffer[ihl + 2].toInt() and 0xFF) shl 8) or (buffer[ihl + 3].toInt() and 0xFF)
        if (dstPort != 53) return // Drop UDP port 443 QUIC DoH probes

        val dnsOffset = ihl + 8
        val dnsLength = length - dnsOffset
        if (dnsLength < 12) return

        val packetCopy = buffer.copyOf(length)
        val domain = parseQueryDomain(packetCopy, dnsOffset, length)

        if (domain != null && DomainBlocklist.isBlocked(this, domain)) {
            sessionBlockedDnsCount.incrementAndGet()
            FocusStatsStore.recordDnsBlocked(this)
            val nxDomainDns = buildNxDomainPayload(packetCopy, dnsOffset, length)
            val responsePacket = buildIpv4UdpResponse(packetCopy, srcPort, dstPort, nxDomainDns)
            writePacket(output, responsePacket)
            return
        }

        val cacheKey = domain?.let { extractQuestionKey(packetCopy, dnsOffset, length, it) }
        val cached = cacheKey?.let { getCachedDnsResponse(it, packetCopy, dnsOffset) }
        if (cached != null) {
            writePacket(output, buildIpv4UdpResponse(packetCopy, srcPort, dstPort, cached))
            return
        }

        enqueueForwardTask {
            forwardUpstreamIpv4(packetCopy, srcPort, dstPort, dnsOffset, dnsLength, cacheKey, output)
        }
    }

    private fun handleIpv6Packet(buffer: ByteArray, length: Int, output: FileOutputStream) {
        if (length < 48) return
        val nextHeader = buffer[6].toInt() and 0xFF
        if (nextHeader != 17) return // UDP only

        val srcPort = ((buffer[40].toInt() and 0xFF) shl 8) or (buffer[41].toInt() and 0xFF)
        val dstPort = ((buffer[42].toInt() and 0xFF) shl 8) or (buffer[43].toInt() and 0xFF)
        if (dstPort != 53) return

        val dnsOffset = 48
        val dnsLength = length - dnsOffset
        if (dnsLength < 12) return

        val packetCopy = buffer.copyOf(length)
        val domain = parseQueryDomain(packetCopy, dnsOffset, length)

        if (domain != null && DomainBlocklist.isBlocked(this, domain)) {
            sessionBlockedDnsCount.incrementAndGet()
            FocusStatsStore.recordDnsBlocked(this)
            val nxDomainDns = buildNxDomainPayload(packetCopy, dnsOffset, length)
            val responsePacket = buildIpv6UdpResponse(packetCopy, srcPort, dstPort, nxDomainDns)
            writePacket(output, responsePacket)
            return
        }

        val cacheKey = domain?.let { extractQuestionKey(packetCopy, dnsOffset, length, it) }
        val cached = cacheKey?.let { getCachedDnsResponse(it, packetCopy, dnsOffset) }
        if (cached != null) {
            writePacket(output, buildIpv6UdpResponse(packetCopy, srcPort, dstPort, cached))
            return
        }

        enqueueForwardTask {
            forwardUpstreamIpv6(packetCopy, srcPort, dstPort, dnsOffset, dnsLength, cacheKey, output)
        }
    }

    private fun enqueueForwardTask(task: () -> Unit) {
        val executor = pool ?: return
        if (!running || executor.isShutdown) return
        try {
            executor.execute(task)
        } catch (_: RejectedExecutionException) {
        }
    }

    private fun writePacket(output: FileOutputStream, responsePacket: ByteArray) {
        synchronized(output) {
            try {
                output.write(responsePacket)
            } catch (_: Exception) {
            }
        }
    }

    private fun getCachedDnsResponse(key: String, queryPacket: ByteArray, dnsOffset: Int): ByteArray? {
        val entry = synchronized(dnsResponseCache) { dnsResponseCache.get(key) } ?: return null
        if (SystemClock.elapsedRealtime() >= entry.expiresAtElapsedMs) {
            synchronized(dnsResponseCache) { dnsResponseCache.remove(key) }
            return null
        }
        return patchDnsTransactionId(entry.response, queryPacket, dnsOffset)
    }

    private fun cacheDnsResponse(key: String?, response: ByteArray) {
        if (key == null || response.size < 12) return
        // Cache only NOERROR responses (rcode == 0).
        val rcode = response[3].toInt() and 0x0F
        if (rcode != 0) return
        synchronized(dnsResponseCache) {
            dnsResponseCache.put(
                key,
                CachedDnsEntry(response.copyOf(), SystemClock.elapsedRealtime() + CACHE_TTL_MS)
            )
        }
    }

    private fun parseQueryDomain(packet: ByteArray, dnsOffset: Int, packetLen: Int): String? {
        var pos = dnsOffset + 12
        val sb = StringBuilder()

        while (pos < packetLen) {
            val len = packet[pos].toInt() and 0xFF
            if (len == 0) break
            if ((len and 0xC0) != 0) return null
            pos++
            if (pos + len > packetLen) return null
            if (sb.isNotEmpty()) sb.append('.')
            for (i in 0 until len) {
                sb.append((packet[pos + i].toInt() and 0xFF).toChar())
            }
            pos += len
        }
        return if (sb.isEmpty()) null else sb.toString().lowercase()
    }

    private fun buildNxDomainPayload(packet: ByteArray, dnsOffset: Int, packetLen: Int): ByteArray {
        val dns = packet.copyOfRange(dnsOffset, packetLen)
        dns[2] = ((dns[2].toInt() and 0x01) or 0x81).toByte()
        dns[3] = 0x83.toByte() // NXDOMAIN
        for (i in 6..11) {
            if (i < dns.size) dns[i] = 0
        }
        return dns
    }

    private fun upstreamCandidates(): List<InetAddress> {
        return resolveUpstreamCandidates(
            primary = primaryUpstreamAddress,
            fallback = fallbackDnsServers,
            secondary = secondaryUpstreamAddress
        )
    }

    private fun queryUpstreamResolver(origPacket: ByteArray, dnsOffset: Int, dnsLength: Int): ByteArray? {
        val candidates = upstreamCandidates()
        val respBuf = ByteArray(DNS_BUFFER_BYTES)
        for (upstream in candidates) {
            if (!running) return null
            var socket: DatagramSocket? = null
            try {
                socket = DatagramSocket()
                protect(socket)
                socket.soTimeout = 1800
                socket.send(DatagramPacket(origPacket, dnsOffset, dnsLength, upstream, 53))
                val inPkt = DatagramPacket(respBuf, respBuf.size)
                socket.receive(inPkt)
                return respBuf.copyOf(inPkt.length)
            } catch (_: Exception) {
                // Fall back to next active-network or secondary resolver.
            } finally {
                socket?.close()
            }
        }
        return null
    }

    private fun forwardUpstreamIpv4(
        origPacket: ByteArray,
        srcPort: Int,
        dstPort: Int,
        dnsOffset: Int,
        dnsLength: Int,
        cacheKey: String?,
        output: FileOutputStream
    ) {
        val dnsResp = queryUpstreamResolver(origPacket, dnsOffset, dnsLength) ?: return
        cacheDnsResponse(cacheKey, dnsResp)
        writePacket(output, buildIpv4UdpResponse(origPacket, srcPort, dstPort, dnsResp))
    }

    private fun forwardUpstreamIpv6(
        origPacket: ByteArray,
        srcPort: Int,
        dstPort: Int,
        dnsOffset: Int,
        dnsLength: Int,
        cacheKey: String?,
        output: FileOutputStream
    ) {
        val dnsResp = queryUpstreamResolver(origPacket, dnsOffset, dnsLength) ?: return
        cacheDnsResponse(cacheKey, dnsResp)
        writePacket(output, buildIpv6UdpResponse(origPacket, srcPort, dstPort, dnsResp))
    }

    private fun buildIpv4UdpResponse(
        origPacket: ByteArray,
        srcPort: Int,
        dstPort: Int,
        dnsPayload: ByteArray
    ): ByteArray {
        val udpLen = 8 + dnsPayload.size
        val totalLen = 20 + udpLen
        val out = ByteArray(totalLen)

        out[0] = 0x45.toByte()
        out[2] = ((totalLen ushr 8) and 0xFF).toByte()
        out[3] = (totalLen and 0xFF).toByte()
        out[4] = origPacket[4]
        out[5] = origPacket[5]
        out[6] = 0x40.toByte()
        out[8] = 64.toByte()
        out[9] = 17.toByte()

        System.arraycopy(origPacket, 16, out, 12, 4)
        System.arraycopy(origPacket, 12, out, 16, 4)

        var sum = 0
        for (i in 0 until 20 step 2) {
            if (i == 10) continue
            sum += ((out[i].toInt() and 0xFF) shl 8) or (out[i + 1].toInt() and 0xFF)
        }
        while ((sum ushr 16) != 0) {
            sum = (sum and 0xFFFF) + (sum ushr 16)
        }
        val checksum = sum.inv() and 0xFFFF
        out[10] = ((checksum ushr 8) and 0xFF).toByte()
        out[11] = (checksum and 0xFF).toByte()

        out[20] = ((dstPort ushr 8) and 0xFF).toByte()
        out[21] = (dstPort and 0xFF).toByte()
        out[22] = ((srcPort ushr 8) and 0xFF).toByte()
        out[23] = (srcPort and 0xFF).toByte()
        out[24] = ((udpLen ushr 8) and 0xFF).toByte()
        out[25] = (udpLen and 0xFF).toByte()

        System.arraycopy(dnsPayload, 0, out, 28, dnsPayload.size)
        return out
    }

    private fun buildIpv6UdpResponse(
        origPacket: ByteArray,
        srcPort: Int,
        dstPort: Int,
        dnsPayload: ByteArray
    ): ByteArray {
        val udpLen = 8 + dnsPayload.size
        val totalLen = 40 + udpLen
        val out = ByteArray(totalLen)

        out[0] = 0x60.toByte()
        out[4] = ((udpLen ushr 8) and 0xFF).toByte()
        out[5] = (udpLen and 0xFF).toByte()
        out[6] = 17.toByte() // Next Header = UDP
        out[7] = 64.toByte() // Hop Limit

        // Swap Source IPv6 (8..23) and Destination IPv6 (24..39)
        System.arraycopy(origPacket, 24, out, 8, 16)
        System.arraycopy(origPacket, 8, out, 24, 16)

        // UDP Header
        out[40] = ((dstPort ushr 8) and 0xFF).toByte()
        out[41] = (dstPort and 0xFF).toByte()
        out[42] = ((srcPort ushr 8) and 0xFF).toByte()
        out[43] = (srcPort and 0xFF).toByte()
        out[44] = ((udpLen ushr 8) and 0xFF).toByte()
        out[45] = (udpLen and 0xFF).toByte()

        System.arraycopy(dnsPayload, 0, out, 48, dnsPayload.size)

        // Compute mandatory IPv6 UDP Checksum
        var sum = 0
        for (i in 8 until 40 step 2) {
            sum += ((out[i].toInt() and 0xFF) shl 8) or (out[i + 1].toInt() and 0xFF)
        }
        sum += (udpLen ushr 16) and 0xFFFF
        sum += udpLen and 0xFFFF
        sum += 17 // Next Header UDP

        var i = 40
        while (i < totalLen) {
            val high = out[i].toInt() and 0xFF
            val low = if (i + 1 < totalLen) out[i + 1].toInt() and 0xFF else 0
            sum += (high shl 8) or low
            i += 2
        }
        while ((sum ushr 16) != 0) {
            sum = (sum and 0xFFFF) + (sum ushr 16)
        }
        val finalChecksum = (sum.inv() and 0xFFFF).let { if (it == 0) 0xFFFF else it }
        out[46] = ((finalChecksum ushr 8) and 0xFF).toByte()
        out[47] = (finalChecksum and 0xFF).toByte()

        return out
    }

    private fun startForegroundNotification() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Website Blocker",
            NotificationManager.IMPORTANCE_LOW
        )
        manager.createNotificationChannel(channel)

        val notification = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("FocusGuard Website Blocker Active")
            .setContentText("Filtering distracting and adult websites on this device")
            .setSmallIcon(R.drawable.ic_stat_focusguard)
            .setOngoing(true)
            .build()

        startForeground(NOTIF_ID, notification)
    }

    private fun stopVpn(userRequested: Boolean = false) {
        synchronized(lifecycleLock) {
            running = false
            isTunnelActive = false
            if (userRequested) {
                FocusPrefs.setVpnEnabled(this, false)
            }
            unregisterUnderlyingNetworkCallback()
            workerThread?.interrupt()
            workerThread = null
            runCatching { vpnInterface?.close() }
            vpnInterface = null
            pool?.shutdownNow()
            pool = null
            synchronized(dnsResponseCache) { dnsResponseCache.evictAll() }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    override fun onRevoke() {
        stopVpn(userRequested = false)
        super.onRevoke()
    }

    override fun onDestroy() {
        stopVpn(userRequested = false)
        super.onDestroy()
    }
}
