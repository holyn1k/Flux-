package com.flux.shared.max

interface MaxWebSocketListener {
    fun onOpen()
    fun onMessage(text: String)
    fun onClosed(reason: String?)
    fun onFailure(error: String)
}

interface MaxBinarySocketListener {
    fun onOpen()
    fun onFrame(frame: MaxFrame)
    fun onClosed(reason: String?)
    fun onFailure(error: String)
}

expect class PlatformWebSocket() {
    fun connect(url: String, origin: String, userAgent: String, listener: MaxWebSocketListener)
    fun send(text: String): Boolean
    fun close()
}

expect class PlatformBinarySocket() {
    fun connect(host: String, port: Int, listener: MaxBinarySocketListener)
    fun sendFrame(frameBytes: ByteArray): Boolean
    fun close()
}

expect class PlatformStorage() {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
    fun remove(key: String)
}

expect suspend fun platformHttpUpload(
    uploadUrl: String,
    fieldName: String,
    fileName: String,
    mimeType: String,
    bytes: ByteArray,
    onProgress: (Float) -> Unit = {}
): String?

expect suspend fun platformHttpDownload(url: String): ByteArray?

expect suspend fun platformHttpGetText(
    url: String,
    headers: Map<String, String> = emptyMap()
): String?

expect suspend fun platformHttpPostJson(
    url: String,
    jsonBody: String,
    headers: Map<String, String> = emptyMap()
): String?

expect fun platformRandomUuid(): String

expect fun platformEpochMillis(): Long

expect fun platformDeviceProfile(): MaxDeviceProfile

expect fun platformSetVpnBypassEnabled(enabled: Boolean)

expect fun platformIsVpnActive(): Boolean

expect fun platformNetworkRouteLabel(): String

expect fun platformSetNetworkChangeListener(listener: () -> Unit)

expect fun platformResetNetworkCooldowns()

expect fun platformSetLegacyConnectionMode(enabled: Boolean)


