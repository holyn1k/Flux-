package com.example.vpn

import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * Pure-Kotlin local SOCKS5 bridge (127.0.0.1:<ephemeralPort>) that forwards TDLib traffic
 * through SOCKS5, HTTP/HTTPS CONNECT, VLESS (TCP/TLS/WS/HTTPUpgrade), Trojan (TLS/WS/HTTPUpgrade),
 * AnyTLS, and Shadowsocks AEAD (AES-128-GCM, AES-256-GCM, ChaCha20-Poly1305).
 */
class LocalProxyBridge(
    private val protectSocket: (Socket) -> Boolean
) {
    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private var executor: ExecutorService? = null

    @Volatile
    var currentNode: VpnServerNode? = null

    var boundPort: Int = 0
        private set

    fun start(node: VpnServerNode): Int {
        if (running.get() && serverSocket != null && serverSocket?.isClosed == false) {
            currentNode = node
            return boundPort
        }
        stop()
        currentNode = node
        val ss = ServerSocket(0, 64, InetAddress.getByName("127.0.0.1"))
        serverSocket = ss
        boundPort = ss.localPort
        running.set(true)
        val pool = Executors.newFixedThreadPool(48)
        executor = pool

        pool.execute {
            while (running.get() && !ss.isClosed) {
                try {
                    val client = ss.accept()
                    client.tcpNoDelay = true
                    pool.execute { handleSocksClient(client) }
                } catch (_: Throwable) {
                    if (!running.get()) break
                }
            }
        }
        return boundPort
    }

    fun updateNode(node: VpnServerNode) {
        currentNode = node
    }

    fun stop() {
        running.set(false)
        boundPort = 0
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null
        try {
            executor?.shutdownNow()
        } catch (_: Exception) {
        }
        executor = null
    }

    private fun handleSocksClient(client: Socket) {
        var upstream: Socket? = null
        try {
            val node = currentNode ?: run {
                client.close()
                return
            }
            val inStream = client.getInputStream()
            val outStream = client.getOutputStream()

            // 1. SOCKS5 greeting
            val ver = inStream.read()
            val nMethods = inStream.read()
            if (ver != 5 || nMethods <= 0) {
                client.close()
                return
            }
            val methods = ByteArray(nMethods)
            readFully(inStream, methods)
            outStream.write(byteArrayOf(0x05, 0x00))
            outStream.flush()

            // 2. SOCKS5 request
            val rVer = inStream.read()
            val cmd = inStream.read()
            val rsv = inStream.read()
            val atyp = inStream.read()
            if (rVer != 5 || cmd != 1 || rsv != 0) {
                outStream.write(byteArrayOf(0x05, 0x07, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
                outStream.flush()
                client.close()
                return
            }

            val targetHost: String = when (atyp) {
                1 -> {
                    val addr = ByteArray(4)
                    readFully(inStream, addr)
                    InetAddress.getByAddress(addr).hostAddress ?: ""
                }
                3 -> {
                    val len = inStream.read()
                    if (len <= 0) {
                        client.close()
                        return
                    }
                    val domain = ByteArray(len)
                    readFully(inStream, domain)
                    String(domain, StandardCharsets.UTF_8)
                }
                4 -> {
                    val addr = ByteArray(16)
                    readFully(inStream, addr)
                    InetAddress.getByAddress(addr).hostAddress ?: ""
                }
                else -> {
                    client.close()
                    return
                }
            }
            val portHi = inStream.read()
            val portLo = inStream.read()
            if (portHi < 0 || portLo < 0) {
                client.close()
                return
            }
            val targetPort = (portHi shl 8) or portLo

            val tunnel = openUpstreamTunnel(node, targetHost, targetPort)
            upstream = tunnel.socket

            // Reply SOCKS5 success to TDLib
            outStream.write(byteArrayOf(0x05, 0x00, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
            outStream.flush()

            val pool = executor
            val writeTask = Runnable {
                try {
                    val buf = ByteArray(16 * 1024)
                    while (running.get()) {
                        val read = inStream.read(buf)
                        if (read <= 0) break
                        tunnel.writeChunk(buf, 0, read)
                    }
                } catch (_: Throwable) {
                } finally {
                    try { tunnel.close() } catch (_: Throwable) {}
                }
            }
            if (pool != null && !pool.isShutdown) {
                pool.execute(writeTask)
            } else {
                Thread(writeTask).start()
            }

            try {
                tunnel.readLoop { data, len ->
                    outStream.write(data, 0, len)
                    outStream.flush()
                }
            } catch (_: Throwable) {
            } finally {
                try { client.close() } catch (_: Throwable) {}
                try { tunnel.close() } catch (_: Throwable) {}
            }
        } catch (_: Throwable) {
            try { client.close() } catch (_: Throwable) {}
            try { upstream?.close() } catch (_: Throwable) {}
        }
    }

    private fun openUpstreamTunnel(
        node: VpnServerNode,
        targetHost: String,
        targetPort: Int
    ): UpstreamTunnel {
        if (!node.isLocallyTunnelable && node.protocol != ProxyProtocol.MTPROTO) {
            throw IOException("${node.protocol.label} (${node.network}/${node.security}) requires external core")
        }

        val rawSocket = Socket()
        protectSocket(rawSocket)
        rawSocket.tcpNoDelay = true
        rawSocket.soTimeout = 5_000
        rawSocket.connect(InetSocketAddress(node.host, node.port), 5_000)

        val useTls = node.security.equals("tls", ignoreCase = true) ||
            node.protocol == ProxyProtocol.TROJAN ||
            node.protocol == ProxyProtocol.ANYTLS
        val baseSocket: Socket = if (useTls) {
            wrapTls(rawSocket, node)
        } else {
            rawSocket
        }

        val net = node.network.lowercase()
        val transport: ByteTransport = when (net) {
            "ws" -> {
                performHttpUpgrade(baseSocket, node, isWebSocket = true)
                WebSocketByteTransport(baseSocket)
            }
            "httpupgrade" -> {
                performHttpUpgrade(baseSocket, node, isWebSocket = false)
                RawSocketTransport(baseSocket)
            }
            else -> RawSocketTransport(baseSocket)
        }

        val activeTransport: ByteTransport = when (node.protocol) {
            ProxyProtocol.SOCKS5 -> {
                performUpstreamSocks5(baseSocket, node, targetHost, targetPort)
                transport
            }
            ProxyProtocol.HTTP -> {
                performUpstreamHttpConnect(baseSocket, node, targetHost, targetPort)
                transport
            }
            ProxyProtocol.VLESS -> {
                performVlessHandshake(transport, node, targetHost, targetPort)
                transport
            }
            ProxyProtocol.TROJAN, ProxyProtocol.ANYTLS -> {
                performTrojanHandshake(transport, node, targetHost, targetPort)
                transport
            }
            ProxyProtocol.SHADOWSOCKS -> {
                val cipherName = node.secret.lowercase().ifBlank { "aes-256-gcm" }
                if (cipherName == "none" || cipherName == "plain") {
                    val addrHeader = ByteArrayOutputStream().apply {
                        writeSocksAddress(this, targetHost, targetPort)
                    }.toByteArray()
                    transport.write(addrHeader, 0, addrHeader.size)
                    transport
                } else {
                    val ssTransport = ShadowsocksAeadTransport(baseSocket, node.uuidOrPassword, cipherName)
                    val addrHeader = ByteArrayOutputStream().apply {
                        writeSocksAddress(this, targetHost, targetPort)
                    }.toByteArray()
                    ssTransport.write(addrHeader, 0, addrHeader.size)
                    ssTransport
                }
            }
            ProxyProtocol.MTPROTO -> throw IOException("MTProto is handled directly by TDLib")
            else -> throw IOException("Unsupported bridge protocol: ${node.protocol}")
        }

        runCatching { baseSocket.soTimeout = 60_000 }
        return UpstreamTunnel(baseSocket, activeTransport)
    }

    companion object {
        fun probeLocalSocksTarget(
            localPort: Int,
            targetHost: String = "149.154.167.50",
            targetPort: Int = 443,
            timeoutMs: Int = 5_000
        ): Boolean {
            if (localPort <= 0) return false
            val socket = Socket()
            return try {
                socket.soTimeout = timeoutMs
                socket.connect(InetSocketAddress("127.0.0.1", localPort), timeoutMs)
                val out = socket.getOutputStream()
                val inp = socket.getInputStream()
                out.write(byteArrayOf(0x05, 0x01, 0x00))
                out.flush()
                val ver = inp.read()
                val method = inp.read()
                if (ver != 5 || method != 0) return false

                val ip = InetAddress.getByName(targetHost).address
                val req = ByteArrayOutputStream().apply {
                    write(0x05)
                    write(0x01)
                    write(0x00)
                    if (ip.size == 4) {
                        write(0x01)
                        write(ip)
                    } else {
                        val hb = targetHost.toByteArray(StandardCharsets.UTF_8)
                        write(0x03)
                        write(hb.size)
                        write(hb)
                    }
                    write((targetPort ushr 8) and 0xFF)
                    write(targetPort and 0xFF)
                }.toByteArray()
                out.write(req)
                out.flush()
                val rep = ByteArray(4)
                var read = 0
                while (read < 4) {
                    val r = inp.read(rep, read, 4 - read)
                    if (r < 0) return false
                    read += r
                }
                rep[0].toInt() == 5 && rep[1].toInt() == 0
            } catch (_: Throwable) {
                false
            } finally {
                runCatching { socket.close() }
            }
        }
    }

    private fun wrapTls(plainSocket: Socket, node: VpnServerNode): SSLSocket {
        val sniHost = node.sni.ifBlank { node.host }
        val factory: SSLSocketFactory = if (node.allowInsecure) {
            val trustAll = arrayOf<TrustManager>(object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}
                override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {}
                override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
            })
            SSLContext.getInstance("TLS").apply {
                init(null, trustAll, SecureRandom())
            }.socketFactory
        } else {
            SSLSocketFactory.getDefault() as SSLSocketFactory
        }

        val sslSocket = factory.createSocket(plainSocket, sniHost, node.port, true) as SSLSocket
        val params = sslSocket.sslParameters
        if (sniHost.isNotBlank() && !sniHost.all { it.isDigit() || it == '.' || it == ':' }) {
            runCatching { params.serverNames = listOf(SNIHostName(sniHost)) }
        }
        val net = node.network.lowercase()
        if (net == "ws" || net == "httpupgrade") {
            params.applicationProtocols = arrayOf("http/1.1")
        } else if (node.alpn.isNotBlank()) {
            params.applicationProtocols = node.alpn.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toTypedArray()
        }
        sslSocket.sslParameters = params
        sslSocket.startHandshake()
        return sslSocket
    }

    private fun performHttpUpgrade(socket: Socket, node: VpnServerNode, isWebSocket: Boolean) {
        val keyBytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val wsKey = Base64.encodeToString(keyBytes, Base64.NO_WRAP)
        val path = node.wsPath.ifBlank { "/" }.let { if (it.startsWith("/")) it else "/$it" }
        val hostHeader = node.wsHost.ifBlank { node.sni.ifBlank { node.host } }

        val req = buildString {
            append("GET ").append(path).append(" HTTP/1.1\r\n")
            append("Host: ").append(hostHeader).append("\r\n")
            append("Upgrade: websocket\r\n")
            append("Connection: Upgrade\r\n")
            if (isWebSocket) {
                append("Sec-WebSocket-Key: ").append(wsKey).append("\r\n")
                append("Sec-WebSocket-Version: 13\r\n")
            }
            append("User-Agent: Mozilla/5.0\r\n")
            append("\r\n")
        }
        val out = socket.getOutputStream()
        out.write(req.toByteArray(StandardCharsets.US_ASCII))
        out.flush()

        val headerText = readHttpHeader(socket.getInputStream())
        if (!headerText.contains("101")) {
            throw IOException("HTTP/WS upgrade failed: ${headerText.lineSequence().firstOrNull()}")
        }
    }

    private fun performUpstreamSocks5(
        socket: Socket,
        node: VpnServerNode,
        targetHost: String,
        targetPort: Int
    ) {
        val inStream = socket.getInputStream()
        val outStream = socket.getOutputStream()
        val hasAuth = node.username.isNotEmpty() || node.uuidOrPassword.isNotEmpty()
        if (hasAuth) {
            outStream.write(byteArrayOf(0x05, 0x02, 0x00, 0x02))
        } else {
            outStream.write(byteArrayOf(0x05, 0x01, 0x00))
        }
        outStream.flush()

        val ver = inStream.read()
        val method = inStream.read()
        if (ver != 5 || method == 0xFF) throw IOException("SOCKS5 greeting rejected")

        if (method == 0x02) {
            val u = node.username.toByteArray(StandardCharsets.UTF_8)
            val p = node.uuidOrPassword.toByteArray(StandardCharsets.UTF_8)
            val auth = ByteArrayOutputStream().apply {
                write(0x01)
                write(u.size)
                write(u)
                write(p.size)
                write(p)
            }.toByteArray()
            outStream.write(auth)
            outStream.flush()
            val av = inStream.read()
            val st = inStream.read()
            if (av != 1 || st != 0) throw IOException("SOCKS5 auth failed")
        }

        val req = ByteArrayOutputStream().apply {
            write(0x05)
            write(0x01)
            write(0x00)
            writeSocksAddress(this, targetHost, targetPort)
        }.toByteArray()
        outStream.write(req)
        outStream.flush()

        val rep = ByteArray(4)
        readFully(inStream, rep)
        if (rep[1].toInt() != 0) throw IOException("SOCKS5 connect failed: ${rep[1]}")
        when (rep[3].toInt()) {
            1 -> readFully(inStream, ByteArray(4))
            3 -> {
                val l = inStream.read()
                if (l < 0) throw EOFException("Unexpected EOF")
                readFully(inStream, ByteArray(l))
            }
            4 -> readFully(inStream, ByteArray(16))
        }
        readFully(inStream, ByteArray(2))
    }

    private fun performUpstreamHttpConnect(
        socket: Socket,
        node: VpnServerNode,
        targetHost: String,
        targetPort: Int
    ) {
        val out = socket.getOutputStream()
        val req = buildString {
            append("CONNECT ").append(targetHost).append(":").append(targetPort).append(" HTTP/1.1\r\n")
            append("Host: ").append(targetHost).append(":").append(targetPort).append("\r\n")
            if (node.username.isNotEmpty() || node.uuidOrPassword.isNotEmpty()) {
                val creds = "${node.username}:${node.uuidOrPassword}"
                val b64 = Base64.encodeToString(creds.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
                append("Proxy-Authorization: Basic ").append(b64).append("\r\n")
            }
            append("\r\n")
        }
        out.write(req.toByteArray(StandardCharsets.US_ASCII))
        out.flush()
        val header = readHttpHeader(socket.getInputStream())
        if (!header.contains(" 200")) {
            throw IOException("HTTP CONNECT failed: ${header.lineSequence().firstOrNull()}")
        }
    }

    private fun performVlessHandshake(
        transport: ByteTransport,
        node: VpnServerNode,
        targetHost: String,
        targetPort: Int
    ) {
        val uuidBytes = parseUuidBytes(node.uuidOrPassword)
        val header = ByteArrayOutputStream().apply {
            write(0x00)
            write(uuidBytes)
            write(0x00)
            write(0x01)
            write((targetPort ushr 8) and 0xFF)
            write(targetPort and 0xFF)
            writeVlessAddress(this, targetHost)
        }.toByteArray()
        transport.write(header, 0, header.size)
        transport.expectsVlessResponseHeader = true
    }

    private fun performTrojanHandshake(
        transport: ByteTransport,
        node: VpnServerNode,
        targetHost: String,
        targetPort: Int
    ) {
        val digest = MessageDigest.getInstance("SHA-224")
            .digest(node.uuidOrPassword.toByteArray(StandardCharsets.UTF_8))
        val hexHash = digest.joinToString("") { "%02x".format(it) }
        val packet = ByteArrayOutputStream().apply {
            write(hexHash.toByteArray(StandardCharsets.US_ASCII))
            write('\r'.code)
            write('\n'.code)
            write(0x01)
            writeSocksAddress(this, targetHost, targetPort)
            write('\r'.code)
            write('\n'.code)
        }.toByteArray()
        transport.write(packet, 0, packet.size)
    }

    private fun writeSocksAddress(out: ByteArrayOutputStream, host: String, port: Int) {
        val parsedIp = runCatching { InetAddress.getByName(host) }.takeIf {
            host.matches(Regex("^[0-9.]+$")) || host.contains(":")
        }?.getOrNull()

        when (parsedIp) {
            is Inet4Address -> {
                out.write(0x01)
                out.write(parsedIp.address)
            }
            is Inet6Address -> {
                out.write(0x04)
                out.write(parsedIp.address)
            }
            else -> {
                val bytes = host.toByteArray(StandardCharsets.UTF_8)
                out.write(0x03)
                out.write(bytes.size)
                out.write(bytes)
            }
        }
        out.write((port ushr 8) and 0xFF)
        out.write(port and 0xFF)
    }

    private fun writeVlessAddress(out: ByteArrayOutputStream, host: String) {
        val parsedIp = runCatching { InetAddress.getByName(host) }.takeIf {
            host.matches(Regex("^[0-9.]+$")) || host.contains(":")
        }?.getOrNull()

        when (parsedIp) {
            is Inet4Address -> {
                out.write(0x01)
                out.write(parsedIp.address)
            }
            is Inet6Address -> {
                out.write(0x03)
                out.write(parsedIp.address)
            }
            else -> {
                val bytes = host.toByteArray(StandardCharsets.UTF_8)
                out.write(0x02)
                out.write(bytes.size)
                out.write(bytes)
            }
        }
    }

    private fun parseUuidBytes(uuidStr: String): ByteArray {
        val hex = uuidStr.replace("-", "").trim()
        if (hex.length != 32) {
            return MessageDigest.getInstance("MD5")
                .digest(uuidStr.toByteArray(StandardCharsets.UTF_8))
        }
        val out = ByteArray(16)
        for (i in 0 until 16) {
            out[i] = hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        return out
    }

    private fun readHttpHeader(inStream: InputStream): String {
        val baos = ByteArrayOutputStream()
        var matched = 0
        while (baos.size() < 8192) {
            val b = inStream.read()
            if (b < 0) break
            baos.write(b)
            when (matched) {
                0 -> matched = if (b == '\r'.code) 1 else 0
                1 -> matched = if (b == '\n'.code) 2 else if (b == '\r'.code) 1 else 0
                2 -> matched = if (b == '\r'.code) 3 else 0
                3 -> if (b == '\n'.code) break else matched = 0
            }
        }
        return baos.toString(StandardCharsets.ISO_8859_1.name())
    }

    private fun readFully(inStream: InputStream, buffer: ByteArray) {
        var offset = 0
        while (offset < buffer.size) {
            val r = inStream.read(buffer, offset, buffer.size - offset)
            if (r < 0) throw EOFException("Unexpected EOF")
            offset += r
        }
    }

    private interface ByteTransport {
        var expectsVlessResponseHeader: Boolean
        fun write(data: ByteArray, offset: Int, length: Int)
        fun readChunk(): ByteArray?
        fun close()
    }

    private class RawSocketTransport(private val socket: Socket) : ByteTransport {
        override var expectsVlessResponseHeader: Boolean = false
        private val inStream = socket.getInputStream()
        private val outStream = socket.getOutputStream()
        private var strippedVlessHeader = false

        override fun write(data: ByteArray, offset: Int, length: Int) {
            synchronized(outStream) {
                outStream.write(data, offset, length)
                outStream.flush()
            }
        }

        override fun readChunk(): ByteArray? {
            if (expectsVlessResponseHeader && !strippedVlessHeader) {
                strippedVlessHeader = true
                val ver = inStream.read()
                if (ver < 0) return null
                val addonLen = inStream.read()
                if (addonLen < 0) return null
                if (addonLen > 0) {
                    var rem = addonLen
                    val skipBuf = ByteArray(addonLen)
                    while (rem > 0) {
                        val r = inStream.read(skipBuf, 0, rem)
                        if (r < 0) return null
                        rem -= r
                    }
                }
            }
            val buf = ByteArray(16 * 1024)
            val r = inStream.read(buf)
            if (r <= 0) return null
            return buf.copyOf(r)
        }

        override fun close() {
            socket.close()
        }
    }

    /**
     * SIP002 Shadowsocks AEAD stream transport (aes-128-gcm, aes-256-gcm, chacha20-poly1305).
     */
    private inner class ShadowsocksAeadTransport(
        private val socket: Socket,
        password: String,
        private val cipherMethod: String
    ) : ByteTransport {
        override var expectsVlessResponseHeader: Boolean = false
        private val inStream = DataInputStream(socket.getInputStream())
        private val outStream = socket.getOutputStream()

        private val isChaCha = cipherMethod.contains("chacha20")
        private val keySize = when {
            cipherMethod.contains("128") -> 16
            else -> 32
        }
        private val saltSize = keySize
        private val masterKey: ByteArray = if (cipherMethod.startsWith("2022-")) {
            runCatching { Base64.decode(password.trim(), Base64.DEFAULT) }.getOrNull()?.let { decoded ->
                if (decoded.size >= keySize) decoded.copyOf(keySize)
                else evpBytesToKey(password, keySize)
            } ?: evpBytesToKey(password, keySize)
        } else {
            evpBytesToKey(password, keySize)
        }

        private val txSalt = ByteArray(saltSize).also { SecureRandom().nextBytes(it) }
        private val txSubkey = hkdfSha1(masterKey, txSalt, "ss-subkey".toByteArray(StandardCharsets.US_ASCII), keySize)
        private val txNonce = ByteArray(12)
        private var txSaltSent = false

        private var rxSubkey: ByteArray? = null
        private val rxNonce = ByteArray(12)

        override fun write(data: ByteArray, offset: Int, length: Int) {
            synchronized(outStream) {
                if (!txSaltSent) {
                    outStream.write(txSalt)
                    txSaltSent = true
                }
                var pos = offset
                var rem = length
                while (rem > 0) {
                    val chunkLen = rem.coerceAtMost(0x3FFF)
                    val lenBytes = byteArrayOf(((chunkLen ushr 8) and 0xFF).toByte(), (chunkLen and 0xFF).toByte())
                    val encLen = aeadSeal(txSubkey, txNonce, lenBytes)
                    incrementNonce(txNonce)
                    val encPayload = aeadSeal(txSubkey, txNonce, data.copyOfRange(pos, pos + chunkLen))
                    incrementNonce(txNonce)
                    outStream.write(encLen)
                    outStream.write(encPayload)
                    pos += chunkLen
                    rem -= chunkLen
                }
                outStream.flush()
            }
        }

        override fun readChunk(): ByteArray? {
            return try {
                if (rxSubkey == null) {
                    val rxSalt = ByteArray(saltSize)
                    inStream.readFully(rxSalt)
                    rxSubkey = hkdfSha1(masterKey, rxSalt, "ss-subkey".toByteArray(StandardCharsets.US_ASCII), keySize)
                }
                val key = rxSubkey ?: return null
                val encLen = ByteArray(2 + 16)
                inStream.readFully(encLen)
                val lenBytes = aeadOpen(key, rxNonce, encLen)
                incrementNonce(rxNonce)
                val payloadLen = ((lenBytes[0].toInt() and 0xFF) shl 8) or (lenBytes[1].toInt() and 0xFF)
                val encPayload = ByteArray(payloadLen + 16)
                inStream.readFully(encPayload)
                val payload = aeadOpen(key, rxNonce, encPayload)
                incrementNonce(rxNonce)
                payload
            } catch (_: EOFException) {
                null
            }
        }

        override fun close() {
            socket.close()
        }

        private fun aeadSeal(key: ByteArray, nonce: ByteArray, plaintext: ByteArray): ByteArray {
            val cipher = if (isChaCha) {
                Cipher.getInstance("ChaCha20-Poly1305").apply {
                    init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "ChaCha20"), IvParameterSpec(nonce))
                }
            } else {
                Cipher.getInstance("AES/GCM/NoPadding").apply {
                    init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
                }
            }
            return cipher.doFinal(plaintext)
        }

        private fun aeadOpen(key: ByteArray, nonce: ByteArray, ciphertext: ByteArray): ByteArray {
            val cipher = if (isChaCha) {
                Cipher.getInstance("ChaCha20-Poly1305").apply {
                    init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "ChaCha20"), IvParameterSpec(nonce))
                }
            } else {
                Cipher.getInstance("AES/GCM/NoPadding").apply {
                    init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
                }
            }
            return cipher.doFinal(ciphertext)
        }

        private fun incrementNonce(nonce: ByteArray) {
            for (i in nonce.indices) {
                val next = (nonce[i].toInt() and 0xFF) + 1
                nonce[i] = next.toByte()
                if (next <= 0xFF) break
            }
        }

        private fun evpBytesToKey(password: String, targetLen: Int): ByteArray {
            val passBytes = password.toByteArray(StandardCharsets.UTF_8)
            val md = MessageDigest.getInstance("MD5")
            val out = ByteArrayOutputStream()
            var prev: ByteArray? = null
            while (out.size() < targetLen) {
                md.reset()
                if (prev != null) md.update(prev)
                md.update(passBytes)
                prev = md.digest()
                out.write(prev)
            }
            return out.toByteArray().copyOf(targetLen)
        }

        private fun hkdfSha1(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
            val mac = Mac.getInstance("HmacSHA1")
            mac.init(SecretKeySpec(salt, "HmacSHA1"))
            val prk = mac.doFinal(ikm)
            val result = ByteArrayOutputStream()
            var t = ByteArray(0)
            var counter = 1
            while (result.size() < length) {
                mac.init(SecretKeySpec(prk, "HmacSHA1"))
                mac.update(t)
                mac.update(info)
                mac.update(counter.toByte())
                t = mac.doFinal()
                result.write(t)
                counter++
            }
            return result.toByteArray().copyOf(length)
        }
    }

    private class WebSocketByteTransport(private val socket: Socket) : ByteTransport {
        override var expectsVlessResponseHeader: Boolean = false
        private val dataIn = DataInputStream(socket.getInputStream())
        private val outStream = socket.getOutputStream()
        private val random = SecureRandom()
        private var strippedVlessHeader = false

        override fun write(data: ByteArray, offset: Int, length: Int) {
            val mask = ByteArray(4).also { random.nextBytes(it) }
            val frame = ByteArrayOutputStream()
            frame.write(0x82)
            when {
                length < 126 -> frame.write(0x80 or length)
                length <= 65535 -> {
                    frame.write(0x80 or 126)
                    frame.write((length ushr 8) and 0xFF)
                    frame.write(length and 0xFF)
                }
                else -> {
                    frame.write(0x80 or 127)
                    val l = length.toLong()
                    for (shift in 56 downTo 0 step 8) {
                        frame.write(((l ushr shift) and 0xFFL).toInt())
                    }
                }
            }
            frame.write(mask)
            val masked = ByteArray(length)
            for (i in 0 until length) {
                masked[i] = (data[offset + i].toInt() xor mask[i % 4].toInt()).toByte()
            }
            frame.write(masked)
            synchronized(outStream) {
                outStream.write(frame.toByteArray())
                outStream.flush()
            }
        }

        override fun readChunk(): ByteArray? {
            while (true) {
                val b0 = try { dataIn.readUnsignedByte() } catch (_: EOFException) { return null }
                val b1 = dataIn.readUnsignedByte()
                val opcode = b0 and 0x0F
                val masked = (b1 and 0x80) != 0
                var len = (b1 and 0x7F).toLong()
                if (len == 126L) {
                    len = dataIn.readUnsignedShort().toLong()
                } else if (len == 127L) {
                    len = dataIn.readLong()
                }
                val maskKey = if (masked) ByteArray(4).also { dataIn.readFully(it) } else null
                if (len < 0 || len > 16 * 1024 * 1024) throw IOException("Invalid WebSocket frame size: $len")
                val payload = ByteArray(len.toInt())
                dataIn.readFully(payload)
                if (maskKey != null) {
                    for (i in payload.indices) {
                        payload[i] = (payload[i].toInt() xor maskKey[i % 4].toInt()).toByte()
                    }
                }

                when (opcode) {
                    0x08 -> return null
                    0x09 -> sendControlFrame(0x8A, payload)
                    0x0A -> continue
                    else -> {
                        if (expectsVlessResponseHeader && !strippedVlessHeader) {
                            strippedVlessHeader = true
                            if (payload.size >= 2) {
                                val addonLen = payload[1].toInt() and 0xFF
                                val start = 2 + addonLen
                                if (start <= payload.size) {
                                    val rest = payload.copyOfRange(start, payload.size)
                                    if (rest.isNotEmpty()) return rest
                                    continue
                                }
                            }
                        }
                        return payload
                    }
                }
            }
        }

        private fun sendControlFrame(firstByte: Int, payload: ByteArray) {
            val mask = ByteArray(4).also { random.nextBytes(it) }
            val len = payload.size.coerceAtMost(125)
            val frame = ByteArrayOutputStream().apply {
                write(firstByte)
                write(0x80 or len)
                write(mask)
                for (i in 0 until len) {
                    write(payload[i].toInt() xor mask[i % 4].toInt())
                }
            }.toByteArray()
            synchronized(outStream) {
                outStream.write(frame)
                outStream.flush()
            }
        }

        override fun close() {
            socket.close()
        }
    }

    private class UpstreamTunnel(
        val socket: Socket,
        private val transport: ByteTransport
    ) {
        fun writeChunk(data: ByteArray, offset: Int, length: Int) {
            transport.write(data, offset, length)
        }

        fun readLoop(onChunk: (ByteArray, Int) -> Unit) {
            while (true) {
                val chunk = transport.readChunk() ?: break
                if (chunk.isNotEmpty()) {
                    onChunk(chunk, chunk.size)
                }
            }
        }

        fun close() {
            transport.close()
        }
    }
}
