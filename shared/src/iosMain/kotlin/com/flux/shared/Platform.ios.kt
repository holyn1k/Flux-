package com.flux.shared

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSData
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.UIKit.UIDevice

actual fun platformLabel(): String = "${UIDevice.currentDevice.systemName} ${UIDevice.currentDevice.systemVersion}"

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
actual fun decodeUtf8Base64(encoded: String): String? {
    val clean = encoded.trim()
        .filterNot { it.isWhitespace() }
        .replace('-', '+')
        .replace('_', '/')
    if (clean.isEmpty()) return null
    val padded = when (clean.length % 4) {
        2 -> "$clean=="
        3 -> "$clean="
        else -> clean
    }
    val data = NSData.create(base64EncodedString = padded, options = 0UL) ?: return null
    return NSString.create(data = data, encoding = NSUTF8StringEncoding)?.toString()
}
