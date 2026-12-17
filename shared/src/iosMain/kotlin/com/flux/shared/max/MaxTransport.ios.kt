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
private var iosLegacyConnectionMode: Boolean = false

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
        if (iosVpnBypassEnabled && !iosLegacyConnectionMode) {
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
                didCloseWithCode: NSURLSessionWebSocketCloseCode,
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
        task?.cancelWithCloseCode(NSURLSessionWebSocketCloseCodeNormalClosure, reason = null)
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
            maxLength = 65536UL,
            timeout = 0.0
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
        sTask.writeData(frameBytes.toNSData(), timeout = 30.0) { err: NSError? ->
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

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
actual class PlatformStorage actual constructor() {
    private val defaults = NSUserDefaults.standardUserDefaults
    private val fileManager = NSFileManager.defaultManager

    private fun kvDirPath(): String? {
        val urls = fileManager.URLsForDirectory(
            NSApplicationSupportDirectory,
            inDomains = NSUserDomainMask
        )
        val baseUrl = urls.firstOrNull() as? NSURL ?: return null
        val dirUrl = baseUrl.URLByAppendingPathComponent("flux_kv", isDirectory = true) ?: return null
        val dirPath = dirUrl.path ?: return null
        if (!fileManager.fileExistsAtPath(dirPath)) {
            fileManager.createDirectoryAtPath(
                dirPath,
                withIntermediateDirectories = true,
                attributes = null,
                error = null
            )
        }
        return dirPath
    }

    private fun safeFileName(key: String): String {
        val sb = StringBuilder(key.length + 12)
        for (ch in key) {
            if (ch.isLetterOrDigit() || ch == '_' || ch == '-' || ch == '.') {
                sb.append(ch)
            } else {
                sb.append('_')
            }
        }
        return "flux_max_${sb}.txt"
    }

    private fun filePathFor(key: String): String? {
        val dir = kvDirPath() ?: return null
        return "$dir/${safeFileName(key)}"
    }

    actual fun getString(key: String): String? {
        val path = filePathFor(key)
        if (path != null && fileManager.fileExistsAtPath(path)) {
            val data = NSData.dataWithContentsOfFile(path)
            if (data != null) {
                return data.toByteArray().decodeToString()
            }
        }
        return defaults.stringForKey("flux_max_$key")
    }

    actual fun putString(key: String, value: String) {
        val path = filePathFor(key)
        if (path != null) {
            value.encodeToByteArray().toNSData().writeToFile(path, atomically = true)
        }
        if (value.length <= 8192) {
            defaults.setObject(value, forKey = "flux_max_$key")
            defaults.synchronize()
        } else {
            // Avoid bloating NSUserDefaults with multi-KB message/history JSON blobs;
            // file-backed atomic storage above is authoritative and survives swipe-to-kill.
            defaults.removeObjectForKey("flux_max_$key")
        }
    }

    actual fun remove(key: String) {
        val path = filePathFor(key)
        if (path != null && fileManager.fileExistsAtPath(path)) {
            fileManager.removeItemAtPath(path, error = null)
        }
        defaults.removeObjectForKey("flux_max_$key")
        defaults.synchronize()
    }
}

private fun isIosUploadBodyValid(body: String?, expectPhotoToken: Boolean): Boolean {
    if (body == null) return false
    val lower = body.trim().lowercase()
    if (lower.contains("\"error_code\"") || lower.contains("\"error_msg\"") || lower.contains("\"error\":")) {
        return false
    }
    if (expectPhotoToken && !lower.contains("token") && !lower.contains("photos")) {
        return false
    }
    return true
}

@OptIn(BetaInteropApi::class)
private suspend fun executeIosHttpRequest(request: NSURLRequest): String? = suspendCancellableCoroutine { cont ->
    val session = NSURLSession.sessionWithConfiguration(makeIosSessionConfig())
    val dataTask: NSURLSessionDataTask = session.dataTaskWithRequest(request) { data: NSData?, resp: NSURLResponse?, error: NSError? ->
        val statusCode = (resp as? NSHTTPURLResponse)?.statusCode ?: 0L
        if (error != null || data == null || statusCode !in 200L..299L) {
            if (cont.isActive) cont.resume(null)
        } else {
            val text = NSString.create(data = data, encoding = NSUTF8StringEncoding)?.toString().orEmpty()
            if (cont.isActive) cont.resume(text)
        }
        session.finishTasksAndInvalidate()
    }
    cont.invokeOnCancellation {
        dataTask.cancel()
        session.invalidateAndCancel()
    }
    dataTask.resume()
}

private fun iosAsciiSafeFileName(raw: String): String {
    val cleaned = raw
        .replace("\"", "")
        .replace("\r", "")
        .replace("\n", "")
        .trim()
        .ifBlank { "file.bin" }
    val dotIdx = cleaned.lastIndexOf('.')
    val ext = if (dotIdx in 1 until cleaned.length - 1) {
        cleaned.substring(dotIdx).filter { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '.' }.take(12)
    } else ""
    val stem = (if (dotIdx > 0) cleaned.substring(0, dotIdx) else cleaned)
        .map { ch ->
            if (ch.code in 0x20..0x7E && ch != '\\' && ch != '/' && ch != ';') ch else '_'
        }
        .joinToString("")
        .replace(Regex("_+"), "_")
        .trim('_')
        .ifBlank { "file" }
        .take(64)
    return "$stem$ext"
}

private fun iosRfc5987Encode(raw: String): String {
    val bytes = raw.encodeToByteArray()
    val sb = StringBuilder(bytes.size * 2)
    val hex = "0123456789ABCDEF"
    for (b in bytes) {
        val u = b.toInt() and 0xFF
        val isUnreserved = (u in 'a'.code..'z'.code) ||
            (u in 'A'.code..'Z'.code) ||
            (u in '0'.code..'9'.code) ||
            u == '-'.code || u == '.'.code || u == '_'.code || u == '~'.code
        if (isUnreserved) {
            sb.append(u.toChar())
        } else {
            sb.append('%')
            sb.append(hex[(u ushr 4) and 0x0F])
            sb.append(hex[u and 0x0F])
        }
    }
    return sb.toString()
}

@OptIn(BetaInteropApi::class)
private suspend fun executeIosUploadRequest(
    request: NSMutableURLRequest,
    bodyData: NSData,
    onProgress: (Float) -> Unit
): String? = suspendCancellableCoroutine { cont ->
    onProgress(0.02f)
    val delegate = object : NSObject(), NSURLSessionTaskDelegateProtocol {
        override fun URLSession(
            session: NSURLSession,
            task: NSURLSessionTask,
            didSendBodyData: Long,
            totalBytesSent: Long,
            totalBytesExpectedToSend: Long
        ) {
            val expected = if (totalBytesExpectedToSend > 0L) totalBytesExpectedToSend else bodyData.length.toLong().coerceAtLeast(1L)
            val frac = (totalBytesSent.toFloat() / expected.toFloat()).coerceIn(0f, 1f)
            onProgress(frac)
        }
    }
    val session = NSURLSession.sessionWithConfiguration(
        configuration = makeIosSessionConfig(),
        delegate = delegate,
        delegateQueue = null
    )
    val uploadTask = session.uploadTaskWithRequest(request, fromData = bodyData) { data: NSData?, resp: NSURLResponse?, error: NSError? ->
        val statusCode = (resp as? NSHTTPURLResponse)?.statusCode ?: 200L
        if (error != null || statusCode !in 200L..299L) {
            if (cont.isActive) cont.resume(null)
        } else {
            onProgress(1f)
            val text = if (data != null && data.length.toInt() > 0) {
                NSString.create(data = data, encoding = NSUTF8StringEncoding)?.toString() ?: ""
            } else {
                ""
            }
            if (cont.isActive) cont.resume(text)
        }
        session.finishTasksAndInvalidate()
    }
    cont.invokeOnCancellation {
        uploadTask.cancel()
        session.invalidateAndCancel()
    }
    uploadTask.resume()
}

@OptIn(BetaInteropApi::class)
actual suspend fun platformHttpUpload(
    uploadUrl: String,
    fieldName: String,
    fileName: String,
    mimeType: String,
    bytes: ByteArray,
    onProgress: (Float) -> Unit
): String? {
    val url = NSURL.URLWithString(uploadUrl) ?: return null
    val originalClean = fileName.replace("\"", "").replace("\r", "").replace("\n", "").trim().ifBlank { "file.bin" }
    val asciiName = iosAsciiSafeFileName(originalClean)
    val contentDispositionHeader = "attachment; filename=$asciiName"
    val urlLower = uploadUrl.lowercase()
    val isFileEndpoint = urlLower.contains("fu.") || urlLower.contains("uploadfile")
    val isImage = mimeType.startsWith("image/", ignoreCase = true) &&
        !urlLower.contains("vu.") &&
        !isFileEndpoint

    suspend fun tryMultipart(): String? {
        val boundary = "FluxBoundary${NSUUID().UUIDString}"
        val body = NSMutableData()
        val headerPart = "--$boundary\r\n" +
            "Content-Disposition: form-data; name=\"$fieldName\"; filename=\"$asciiName\"\r\n" +
            "Content-Type: $mimeType\r\n\r\n"
        val footerPart = "\r\n--$boundary--\r\n"
        body.appendData(headerPart.encodeToByteArray().toNSData())
        body.appendData(bytes.toNSData())
        body.appendData(footerPart.encodeToByteArray().toNSData())

        val request = NSMutableURLRequest.requestWithURL(url)
        request.setHTTPMethod("POST")
        request.setTimeoutInterval(180.0)
        request.setValue("multipart/form-data; boundary=$boundary", forHTTPHeaderField = "Content-Type")
        request.setValue(MaxEndpoints.ORIGIN, forHTTPHeaderField = "Origin")
        request.setValue(MaxEndpoints.DEFAULT_MOBILE_USER_AGENT, forHTTPHeaderField = "User-Agent")
        request.setValue("close", forHTTPHeaderField = "Connection")
        return executeIosUploadRequest(request, body, onProgress)
    }

    suspend fun tryRawBinary(includeContentRange: Boolean = true): String? {
        val endByte = (bytes.size - 1).coerceAtLeast(0)
        val request = NSMutableURLRequest.requestWithURL(url)
        request.setHTTPMethod("POST")
        request.setTimeoutInterval(180.0)
        request.setValue("application/octet-stream", forHTTPHeaderField = "Content-Type")
        request.setValue(contentDispositionHeader, forHTTPHeaderField = "Content-Disposition")
        if (includeContentRange) {
            request.setValue("bytes 0-$endByte/${bytes.size}", forHTTPHeaderField = "Content-Range")
        }
        request.setValue(asciiName, forHTTPHeaderField = "X-File-Name")
        request.setValue(MaxEndpoints.ORIGIN, forHTTPHeaderField = "Origin")
        request.setValue(MaxEndpoints.DEFAULT_MOBILE_USER_AGENT, forHTTPHeaderField = "User-Agent")
        request.setValue("close", forHTTPHeaderField = "Connection")
        return executeIosUploadRequest(request, bytes.toNSData(), onProgress)
    }

    return when {
        isImage -> {
            val mp = tryMultipart()
            if (isIosUploadBodyValid(mp, expectPhotoToken = true)) return mp
            val raw = tryRawBinary(includeContentRange = true)
            if (isIosUploadBodyValid(raw, expectPhotoToken = false)) return raw
            mp ?: raw
        }
        isFileEndpoint -> {
            // Never wrap archives/documents in multipart framing on raw-binary fu. endpoints
            val raw = tryRawBinary(includeContentRange = true)
            if (isIosUploadBodyValid(raw, expectPhotoToken = false)) return raw
            val rawNoRange = tryRawBinary(includeContentRange = false)
            if (isIosUploadBodyValid(rawNoRange, expectPhotoToken = false)) return rawNoRange
            raw ?: rawNoRange
        }
        else -> {
            val raw = tryRawBinary(includeContentRange = true)
            if (isIosUploadBodyValid(raw, expectPhotoToken = false)) return raw
            val mp = tryMultipart()
            if (isIosUploadBodyValid(mp, expectPhotoToken = false)) return mp
            raw ?: mp
        }
    }
}

@OptIn(BetaInteropApi::class)
actual suspend fun platformHttpDownload(url: String): ByteArray? = suspendCancellableCoroutine { cont ->
    val nsUrl = NSURL.URLWithString(url)
    if (nsUrl == null) {
        cont.resume(null)
        return@suspendCancellableCoroutine
    }
    val request = NSMutableURLRequest.requestWithURL(nsUrl)
    request.setTimeoutInterval(45.0)
    request.setValue(MaxEndpoints.DEFAULT_MOBILE_USER_AGENT, forHTTPHeaderField = "User-Agent")
    val session = NSURLSession.sessionWithConfiguration(makeIosSessionConfig())
    val dataTask = session.dataTaskWithRequest(request) { data: NSData?, resp: NSURLResponse?, error: NSError? ->
        val statusCode = (resp as? NSHTTPURLResponse)?.statusCode ?: 200L
        if (error != null || data == null || statusCode !in 200L..299L) {
            if (cont.isActive) cont.resume(null)
        } else {
            if (cont.isActive) cont.resume(data.toByteArray())
        }
        session.finishTasksAndInvalidate()
    }
    cont.invokeOnCancellation {
        dataTask.cancel()
        session.invalidateAndCancel()
    }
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

actual fun platformNetworkRouteLabel(): String = when {
    iosLegacyConnectionMode -> "Старый протокол (1.1 / 1.2) • api.oneme.ru"
    iosVpnBypassEnabled -> "Прямой маршрут MAX (без прокси)"
    else -> "Системный маршрут iOS"
}

actual fun platformSetNetworkChangeListener(listener: () -> Unit) {
    // iOS NSURLSession / NWConnection handles cellular/Wi-Fi handoffs via system path monitor
}

actual fun platformResetNetworkCooldowns() {
    // No OS VPN bypass cooldowns on iOS
}

actual fun platformSetLegacyConnectionMode(enabled: Boolean) {
    iosLegacyConnectionMode = enabled
}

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
