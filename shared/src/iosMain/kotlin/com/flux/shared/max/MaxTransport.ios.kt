package com.flux.shared.max

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.Foundation.*
import platform.UIKit.UIDevice
import platform.darwin.NSObject
import platform.posix.memcpy
import kotlin.coroutines.resume

private var iosVpnBypassEnabled: Boolean = true

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private fun ByteArray.toNSData(): NSData {
    if (isEmpty()) return NSData()
    return usePinned { pinned ->
        NSData.create(bytes = pinned.addressOf(0), length = size.toULong())
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun NSData.toByteArray(): ByteArray {
    val len = length.toInt()
    if (len <= 0) return ByteArray(0)
    val result = ByteArray(len)
    val src = bytes ?: return ByteArray(0)
    result.usePinned { pinned ->
        memcpy(pinned.addressOf(0), src, length)
    }
    return result
}

private fun makeIosSessionConfig(): NSURLSessionConfiguration =
    NSURLSessionConfiguration.defaultSessionConfiguration.apply {
        allowsExpensiveNetworkAccess = true
        allowsConstrainedNetworkAccess = true
        waitsForConnectivity = true
        if (iosVpnBypassEnabled) {
            connectionProxyDictionary = emptyMap<Any?, Any>()
        }
    }

@OptIn(BetaInteropApi::class)
actual class PlatformWebSocket actual constructor() {
    private var session: NSURLSession? = null
    private var task: NSURLSessionWebSocketTask? = null
    private var isClosedByClient = false

    actual fun connect(url: String, origin: String, userAgent: String, listener: MaxWebSocketListener) {
        close()
        isClosedByClient = false
        val nsUrl = NSURL.URLWithString(url)
        if (nsUrl == null) {
            listener.onFailure("Invalid WebSocket URL: $url")
            return
        }
        val req = NSMutableURLRequest.requestWithURL(nsUrl)
        req.setValue(origin, forHTTPHeaderField = "Origin")
        req.setValue(userAgent, forHTTPHeaderField = "User-Agent")

        val delegate = object : NSObject(), NSURLSessionWebSocketDelegateProtocol {
            override fun URLSession(
                session: NSURLSession,
                webSocketTask: NSURLSessionWebSocketTask,
                didOpenWithProtocol: String?
            ) {
                listener.onOpen()
                receiveLoop(webSocketTask, listener)
            }

            override fun URLSession(
                session: NSURLSession,
                webSocketTask: NSURLSessionWebSocketTask,
                didCloseWithCode: Long,
                reason: NSData?
            ) {
                if (!isClosedByClient) {
                    val reasonStr = reason?.let {
                        NSString.create(data = it, encoding = NSUTF8StringEncoding)?.toString()
                    }
                    listener.onClosed(reasonStr ?: "code=$didCloseWithCode")
                }
            }
        }

        val config = makeIosSessionConfig()
        val nsSession = NSURLSession.sessionWithConfiguration(
            configuration = config,
            delegate = delegate,
            delegateQueue = NSOperationQueue.mainQueue
        )
        session = nsSession
        val wsTask = nsSession.webSocketTaskWithRequest(req as NSURLRequest)
        task = wsTask
        wsTask.resume()
    }

    private fun receiveLoop(wsTask: NSURLSessionWebSocketTask, listener: MaxWebSocketListener) {
        wsTask.receiveMessageWithCompletionHandler { message, error ->
            if (isClosedByClient) return@receiveMessageWithCompletionHandler
            if (error != null) {
                listener.onFailure(error.localizedDescription)
                return@receiveMessageWithCompletionHandler
            }
            if (message != null) {
                when (message.type) {
                    NSURLSessionWebSocketMessageTypeString -> {
                        message.string?.let { listener.onMessage(it) }
                    }
                    NSURLSessionWebSocketMessageTypeData -> {
                        val str = message.data?.let {
                            NSString.create(data = it, encoding = NSUTF8StringEncoding)?.toString()
                        }
                        if (str != null) listener.onMessage(str)
                    }
                    else -> Unit
                }
            }
            if (!isClosedByClient && task == wsTask) {
                receiveLoop(wsTask, listener)
            }
        }
    }

    actual fun send(text: String): Boolean {
        val wsTask = task ?: return false
        val msg = NSURLSessionWebSocketMessage(string = text)
        wsTask.sendMessage(msg) { _ -> }
        return true
    }

    actual fun close() {
        isClosedByClient = true
        task?.cancelWithCloseCode(1000L, reason = null)
        task = null
        session?.invalidateAndCancel()
        session = null
    }
}

actual class PlatformBinarySocket actual constructor() {
    private var session: NSURLSession? = null
    private var streamTask: NSURLSessionStreamTask? = null
    private var activeListener: MaxBinarySocketListener? = null
    private var isClosedByClient = false
    private var rxBuffer = ByteArray(0)

    actual fun connect(host: String, port: Int, listener: MaxBinarySocketListener) {
        close()
        isClosedByClient = false
        activeListener = listener
        rxBuffer = ByteArray(0)

        val config = makeIosSessionConfig()
        val nsSession = NSURLSession.sessionWithConfiguration(
            configuration = config,
            delegate = null,
            delegateQueue = NSOperationQueue.mainQueue
        )
        session = nsSession
        val sTask = nsSession.streamTaskWithHostName(host, port = port.toLong())
        streamTask = sTask
        sTask.startSecureConnection()
        sTask.resume()
        listener.onOpen()
        readLoop(sTask, listener)
    }

    private fun readLoop(sTask: NSURLSessionStreamTask, listener: MaxBinarySocketListener) {
        sTask.readDataOfMinLength(
            1UL,
            65536UL,
            0.0
        ) { data: NSData?, atEOF: Boolean, error: NSError? ->
            if (isClosedByClient || streamTask !== sTask) return@readDataOfMinLength
            if (error != null) {
                listener.onFailure(error.localizedDescription)
                return@readDataOfMinLength
            }
            if (data != null && data.length > 0UL) {
                val chunk = data.toByteArray()
                rxBuffer += chunk
                drainFrames(listener)
            }
            if (atEOF) {
                if (!isClosedByClient) listener.onClosed("EOF")
            } else if (!isClosedByClient && streamTask === sTask) {
                readLoop(sTask, listener)
            }
        }
    }

    private fun drainFrames(listener: MaxBinarySocketListener) {
        while (rxBuffer.size >= MaxPacketCodec.BINARY_HEADER_SIZE) {
            val header = MaxPacketCodec.decodeBinaryHeader(rxBuffer)
            if (header == null) {
                rxBuffer = ByteArray(0)
                if (!isClosedByClient) listener.onFailure("Invalid MAX binary header")
                return
            }
            val totalLen = MaxPacketCodec.BINARY_HEADER_SIZE + header.payloadLength
            if (rxBuffer.size < totalLen) break
            val payloadBytes = rxBuffer.copyOfRange(MaxPacketCodec.BINARY_HEADER_SIZE, totalLen)
            rxBuffer = if (rxBuffer.size == totalLen) {
                ByteArray(0)
            } else {
                rxBuffer.copyOfRange(totalLen, rxBuffer.size)
            }
            val payloadObj = MaxPacketCodec.decodeBinaryPayload(payloadBytes, header.compFlag)
                ?: kotlinx.serialization.json.JsonObject(emptyMap())
            if (!isClosedByClient) {
                listener.onFrame(
                    MaxFrame(
                        ver = header.ver,
                        cmd = header.cmd,
                        seq = header.seq,
                        opcode = header.opcode,
                        payload = payloadObj
                    )
                )
            }
        }
    }

    actual fun sendFrame(frameBytes: ByteArray): Boolean {
        val sTask = streamTask ?: return false
        if (isClosedByClient) return false
        sTask.writeData(frameBytes.toNSData(), 30.0) { err: NSError? ->
            if (err != null && !isClosedByClient && streamTask === sTask) {
                activeListener?.onFailure(err.localizedDescription)
            }
        }
        return true
    }

    actual fun close() {
        isClosedByClient = true
        activeListener = null
        streamTask?.closeRead()
        streamTask?.closeWrite()
        streamTask?.cancel()
        streamTask = null
        session?.invalidateAndCancel()
        session = null
        rxBuffer = ByteArray(0)
    }
}

actual class PlatformStorage actual constructor() {
    private val defaults = NSUserDefaults.standardUserDefaults

    actual fun getString(key: String): String? = defaults.stringForKey("flux_max_$key")

    actual fun putString(key: String, value: String) {
        defaults.setObject(value, forKey = "flux_max_$key")
    }

    actual fun remove(key: String) {
        defaults.removeObjectForKey("flux_max_$key")
    }
}

@OptIn(BetaInteropApi::class)
actual suspend fun platformHttpUpload(
    uploadUrl: String,
    fieldName: String,
    fileName: String,
    mimeType: String,
    bytes: ByteArray
): String? = suspendCancellableCoroutine { cont ->
    val url = NSURL.URLWithString(uploadUrl)
    if (url == null) {
        cont.resume(null)
        return@suspendCancellableCoroutine
    }
    val boundary = "FluxBoundary${NSUUID().UUIDString}"
    val body = NSMutableData()
    val headerPart = "--$boundary\r\n" +
        "Content-Disposition: form-data; name=\"$fieldName\"; filename=\"$fileName\"\r\n" +
        "Content-Type: $mimeType\r\n\r\n"
    val footerPart = "\r\n--$boundary--\r\n"
    body.appendData(headerPart.encodeToByteArray().toNSData())
    body.appendData(bytes.toNSData())
    body.appendData(footerPart.encodeToByteArray().toNSData())

    val request = NSMutableURLRequest.requestWithURL(url)
    request.setHTTPMethod("POST")
    request.setValue("multipart/form-data; boundary=$boundary", forHTTPHeaderField = "Content-Type")
    request.setValue(MaxEndpoints.ORIGIN, forHTTPHeaderField = "Origin")
    request.setValue(MaxEndpoints.DEFAULT_MOBILE_USER_AGENT, forHTTPHeaderField = "User-Agent")
    request.setHTTPBody(body)

    val dataTask: NSURLSessionDataTask = NSURLSession.sharedSession.dataTaskWithRequest(request) { data: NSData?, _: NSURLResponse?, error: NSError? ->
        if (error != null || data == null) {
            if (cont.isActive) cont.resume(null)
        } else {
            val text = NSString.create(data = data, encoding = NSUTF8StringEncoding)?.toString()
            if (cont.isActive) cont.resume(text)
        }
    }
    cont.invokeOnCancellation { dataTask.cancel() }
    dataTask.resume()
}

@OptIn(BetaInteropApi::class)
actual suspend fun platformHttpDownload(url: String): ByteArray? = suspendCancellableCoroutine { cont ->
    val nsUrl = NSURL.URLWithString(url)
    if (nsUrl == null) {
        cont.resume(null)
        return@suspendCancellableCoroutine
    }
    val request = NSMutableURLRequest.requestWithURL(nsUrl)
    request.setValue(MaxEndpoints.DEFAULT_MOBILE_USER_AGENT, forHTTPHeaderField = "User-Agent")
    val dataTask = NSURLSession.sharedSession.dataTaskWithRequest(request) { data: NSData?, _: NSURLResponse?, error: NSError? ->
        if (error != null || data == null) {
            if (cont.isActive) cont.resume(null)
        } else {
            if (cont.isActive) cont.resume(data.toByteArray())
        }
    }
    cont.invokeOnCancellation { dataTask.cancel() }
    dataTask.resume()
}

@OptIn(BetaInteropApi::class)
actual suspend fun platformHttpGetText(
    url: String,
    headers: Map<String, String>
): String? = suspendCancellableCoroutine { cont ->
    val nsUrl = NSURL.URLWithString(url)
    if (nsUrl == null) {
        cont.resume(null)
        return@suspendCancellableCoroutine
    }
    val request = NSMutableURLRequest.requestWithURL(nsUrl)
    request.setHTTPMethod("GET")
    request.setTimeoutInterval(15.0)
    if (headers.keys.none { it.equals("User-Agent", ignoreCase = true) }) {
        request.setValue("FluxMessenger/1.0 (iOS)", forHTTPHeaderField = "User-Agent")
    }
    headers.forEach { (k, v) -> request.setValue(v, forHTTPHeaderField = k) }
    val dataTask = NSURLSession.sharedSession.dataTaskWithRequest(request) { data: NSData?, resp: NSURLResponse?, error: NSError? ->
        val statusCode = (resp as? NSHTTPURLResponse)?.statusCode ?: 200L
        if (error != null || data == null || statusCode !in 200L..299L) {
            if (cont.isActive) cont.resume(null)
        } else {
            val text = NSString.create(data = data, encoding = NSUTF8StringEncoding)?.toString()
            if (cont.isActive) cont.resume(text)
        }
    }
    cont.invokeOnCancellation { dataTask.cancel() }
    dataTask.resume()
}

@OptIn(BetaInteropApi::class)
actual suspend fun platformHttpPostJson(
    url: String,
    jsonBody: String,
    headers: Map<String, String>
): String? = suspendCancellableCoroutine { cont ->
    val nsUrl = NSURL.URLWithString(url)
    if (nsUrl == null) {
        cont.resume(null)
        return@suspendCancellableCoroutine
    }
    val request = NSMutableURLRequest.requestWithURL(nsUrl)
    request.setHTTPMethod("POST")
    request.setTimeoutInterval(15.0)
    val customContentType = headers.entries
        .firstOrNull { it.key.equals("Content-Type", ignoreCase = true) }
        ?.value
        ?.takeIf { it.isNotBlank() }
    request.setValue(customContentType ?: "application/json", forHTTPHeaderField = "Content-Type")
    if (headers.keys.none { it.equals("User-Agent", ignoreCase = true) }) {
        request.setValue("FluxMessenger/1.0 (iOS)", forHTTPHeaderField = "User-Agent")
    }
    headers.forEach { (k, v) -> request.setValue(v, forHTTPHeaderField = k) }
    request.setHTTPBody(jsonBody.encodeToByteArray().toNSData())
    val dataTask = NSURLSession.sharedSession.dataTaskWithRequest(request) { data: NSData?, resp: NSURLResponse?, error: NSError? ->
        val statusCode = (resp as? NSHTTPURLResponse)?.statusCode ?: 200L
        if (error != null || data == null || statusCode !in 200L..299L) {
            if (cont.isActive) cont.resume(null)
        } else {
            val text = NSString.create(data = data, encoding = NSUTF8StringEncoding)?.toString()
            if (cont.isActive) cont.resume(text)
        }
    }
    cont.invokeOnCancellation { dataTask.cancel() }
    dataTask.resume()
}

actual fun platformRandomUuid(): String = NSUUID().UUIDString.lowercase()

actual fun platformEpochMillis(): Long = (NSDate().timeIntervalSince1970 * 1000.0).toLong()

actual fun platformSetVpnBypassEnabled(enabled: Boolean) {
    iosVpnBypassEnabled = enabled
}

actual fun platformIsVpnActive(): Boolean = false

actual fun platformNetworkRouteLabel(): String =
    if (iosVpnBypassEnabled) "Прямой маршрут MAX (без прокси)" else "Системный маршрут iOS"

actual fun platformDeviceProfile(): MaxDeviceProfile {
    val lang = (NSLocale.currentLocale.languageCode ?: "ru").ifBlank { "ru" }
    val dev = UIDevice.currentDevice
    val osVer = "${dev.systemName} ${dev.systemVersion}"
    return MaxDeviceProfile(
        deviceType = "IOS",
        locale = lang,
        deviceLocale = lang,
        osVersion = osVer,
        deviceName = dev.model,
        headerUserAgent = "OKMessages/${MaxEndpoints.MOBILE_APP_VERSION} ($osVer; ${dev.model}; $lang)",
        appVersion = MaxEndpoints.MOBILE_APP_VERSION,
        buildNumber = MaxEndpoints.MOBILE_BUILD_NUMBER,
        screen = "1179x2556 3.0x",
        timezone = NSTimeZone.localTimeZone.name.ifBlank { "Europe/Moscow" },
        pushDeviceType = "APNS",
        arch = "arm64-v8a"
    )
}
