package com.flux.shared.max

import android.os.Build
import com.flux.shared.AndroidSharedStorageHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.OutputStream
import java.net.InetSocketAddress
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

private object SharedOkHttp {
    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .build()

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()
}

actual class PlatformWebSocket actual constructor() {
    private var webSocket: WebSocket? = null

    actual fun connect(url: String, origin: String, userAgent: String, listener: MaxWebSocketListener) {
        close()
        val request = Request.Builder()
            .url(url)
            .header("Origin", origin)
            .header("User-Agent", userAgent)
            .build()

        webSocket = SharedOkHttp.client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                listener.onOpen()
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                listener.onMessage(text)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                listener.onClosed(reason.ifBlank { "code=$code" })
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(code, reason)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                listener.onFailure(t.message ?: t::class.simpleName ?: "WebSocket error")
            }
        })
    }

    actual fun send(text: String): Boolean {
        return webSocket?.send(text) ?: false
    }

    actual fun close() {
        runCatching { webSocket?.close(1000, "client close") }
        webSocket = null
    }
}

actual class PlatformBinarySocket actual constructor() {
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeExecutor = Executors.newSingleThreadExecutor()

    @Volatile
    private var sslSocket: SSLSocket? = null

    @Volatile
    private var outputStream: OutputStream? = null

    @Volatile
    private var closedByClient = false

    @Volatile
    private var activeListener: MaxBinarySocketListener? = null

    private var readerJob: Job? = null

    actual fun connect(host: String, port: Int, listener: MaxBinarySocketListener) {
        close()
        closedByClient = false
        activeListener = listener

        readerJob = ioScope.launch {
            var socket: SSLSocket? = null
            try {
                val factory = SSLSocketFactory.getDefault()
                socket = (factory.createSocket() as SSLSocket).apply {
                    tcpNoDelay = true
                    soTimeout = 15_000
                }
                socket.connect(InetSocketAddress(host, port), 15_000)
                socket.startHandshake()
                socket.soTimeout = 0

                if (closedByClient) {
                    runCatching { socket.close() }
                    return@launch
                }

                sslSocket = socket
                outputStream = socket.outputStream
                listener.onOpen()

                val dis = DataInputStream(BufferedInputStream(socket.inputStream, 16 * 1024))
                val headerBuf = ByteArray(MaxPacketCodec.BINARY_HEADER_SIZE)

                while (!closedByClient && !socket.isClosed) {
                    dis.readFully(headerBuf)
                    val header = MaxPacketCodec.decodeBinaryHeader(headerBuf)
                    if (header == null) {
                        if (!closedByClient) {
                            listener.onFailure("Некорректный заголовок пакета MAX")
                        }
                        break
                    }
                    val payloadBuf = ByteArray(header.payloadLength)
                    if (header.payloadLength > 0) {
                        dis.readFully(payloadBuf)
                    }
                    val payloadObj = MaxPacketCodec.decodeBinaryPayload(payloadBuf, header.compFlag)
                    if (payloadObj != null) {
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
                if (!closedByClient) {
                    listener.onClosed("EOF")
                }
            } catch (eof: EOFException) {
                if (!closedByClient) {
                    listener.onClosed("EOF")
                }
            } catch (t: Throwable) {
                if (!closedByClient) {
                    listener.onFailure(t.message ?: t::class.simpleName ?: "TLS TCP error")
                }
            } finally {
                runCatching { socket?.close() }
                if (sslSocket === socket) {
                    sslSocket = null
                    outputStream = null
                }
            }
        }
    }

    actual fun sendFrame(frameBytes: ByteArray): Boolean {
        val out = outputStream ?: return false
        if (closedByClient || sslSocket?.isClosed == true) return false
        return runCatching {
            writeExecutor.execute {
                try {
                    out.write(frameBytes)
                    out.flush()
                } catch (t: Throwable) {
                    if (!closedByClient) {
                        activeListener?.onFailure(t.message ?: "Ошибка записи TCP")
                    }
                }
            }
            true
        }.getOrDefault(false)
    }

    actual fun close() {
        closedByClient = true
        activeListener = null
        readerJob?.cancel()
        readerJob = null
        runCatching { outputStream?.close() }
        runCatching { sslSocket?.close() }
        outputStream = null
        sslSocket = null
    }
}

actual class PlatformStorage actual constructor() {
    actual fun getString(key: String): String? = AndroidSharedStorageHolder.get(key)
    actual fun putString(key: String, value: String) = AndroidSharedStorageHolder.put(key, value)
    actual fun remove(key: String) = AndroidSharedStorageHolder.remove(key)
}

actual suspend fun platformHttpUpload(
    uploadUrl: String,
    fieldName: String,
    fileName: String,
    mimeType: String,
    bytes: ByteArray
): String? = withContext(Dispatchers.IO) {
    runCatching {
        val mediaType = mimeType.toMediaTypeOrNull()
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                fieldName,
                fileName,
                bytes.toRequestBody(mediaType)
            )
            .build()

        val request = Request.Builder()
            .url(uploadUrl)
            .header("Origin", MaxEndpoints.ORIGIN)
            .header("User-Agent", MaxEndpoints.DEFAULT_MOBILE_USER_AGENT)
            .post(body)
            .build()

        SharedOkHttp.httpClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) null else resp.body?.string()
        }
    }.getOrNull()
}

actual suspend fun platformHttpDownload(url: String): ByteArray? = withContext(Dispatchers.IO) {
    runCatching {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", MaxEndpoints.DEFAULT_MOBILE_USER_AGENT)
            .get()
            .build()
        SharedOkHttp.httpClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) null else resp.body?.bytes()
        }
    }.getOrNull()
}

actual fun platformRandomUuid(): String = UUID.randomUUID().toString()

actual fun platformEpochMillis(): Long = System.currentTimeMillis()

actual fun platformDeviceProfile(): MaxDeviceProfile {
    val lang = Locale.getDefault().language.ifBlank { "ru" }
    val androidVer = Build.VERSION.RELEASE?.ifBlank { "15" } ?: "15"
    val model = listOf(Build.MANUFACTURER, Build.MODEL)
        .filter { it.isNotBlank() }
        .joinToString(" ")
        .ifBlank { "Pixel 8" }
    return MaxDeviceProfile(
        deviceType = "ANDROID",
        locale = lang,
        deviceLocale = lang,
        osVersion = "Android $androidVer",
        deviceName = model,
        headerUserAgent = "OKMessages/${MaxEndpoints.MOBILE_APP_VERSION} (Android $androidVer; $model; $lang)",
        appVersion = MaxEndpoints.MOBILE_APP_VERSION,
        buildNumber = MaxEndpoints.MOBILE_BUILD_NUMBER,
        screen = "xxhdpi 440dpi 1080x2400",
        timezone = TimeZone.getDefault().id.ifBlank { "Europe/Moscow" }
    )
}
