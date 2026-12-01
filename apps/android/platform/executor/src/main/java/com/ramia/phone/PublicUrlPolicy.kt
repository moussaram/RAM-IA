package com.ramia.phone

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetAddress
import java.net.URI

/** Shared HTTPS/DNS policy for Android WebView navigation and resource requests. */
object PublicUrlPolicy {
    suspend fun validateHttps(raw: String?): String? = withContext(Dispatchers.IO) {
        validateHttpsBlocking(raw)
    }

    fun validateHttpsBlocking(raw: String?): String? {
        val value = raw?.takeIf { it.isNotBlank() && it.length <= 2048 } ?: return null
        return try {
            val uri = URI(value)
            if (!uri.scheme.equals("https", ignoreCase = true) || uri.host.isNullOrBlank() || uri.rawUserInfo != null) return null
            val host = uri.host.lowercase().removeSuffix(".")
            if (host.isBlank() || host == "localhost" || host.endsWith(".localhost") ||
                host.endsWith(".local") || host.endsWith(".internal") || host.endsWith(".lan") ||
                host.endsWith(".home") || host.endsWith(".test") || host.endsWith(".invalid") ||
                host.contains("%")) return null
            val addresses = InetAddress.getAllByName(host)
            if (addresses.isEmpty() || addresses.any { !isPublicAddress(it) }) null else uri.toASCIIString()
        } catch (_: Exception) {
            null
        }
    }

    private fun isPublicAddress(address: InetAddress): Boolean {
        if (address.isAnyLocalAddress || address.isLoopbackAddress || address.isLinkLocalAddress ||
            address.isSiteLocalAddress || address.isMulticastAddress) return false
        val bytes = address.address
        if (bytes.size == 4) {
            val a = bytes[0].toInt() and 255
            val b = bytes[1].toInt() and 255
            val c = bytes[2].toInt() and 255
            if (a == 0 || a == 10 || a == 127 || a >= 224 ||
                (a == 100 && b in 64..127) || (a == 169 && b == 254) ||
                (a == 172 && b in 16..31) || (a == 192 && (b == 0 || b == 2 || b == 168)) ||
                (a == 198 && (b == 18 || b == 19 || b == 51)) ||
                (a == 203 && b == 0 && c == 113)) return false
        } else if (bytes.size == 16) {
            val a = bytes[0].toInt() and 255
            val b = bytes[1].toInt() and 255
            if ((a and 0xfe) == 0xfc || (a == 0xfe && (b and 0xc0) == 0x80) ||
                a == 0xff || (a == 0x20 && b == 0x01 &&
                    (bytes[2].toInt() and 255) == 0x0d && (bytes[3].toInt() and 255) == 0xb8)) return false
        }
        return true
    }
}
