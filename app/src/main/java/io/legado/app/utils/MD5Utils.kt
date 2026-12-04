package io.legado.app.utils

import java.io.InputStream
import java.security.MessageDigest
import kotlin.concurrent.getOrSet

/**
 * 将字符串转化为MD5（直接使用 Android 原生 JCA MessageDigest，避免 BC Provider 兼容问题）
 */
@Suppress("unused")
object MD5Utils {

    private val hexChars = "0123456789abcdef".toCharArray()
    private val threadLocal = ThreadLocal<MessageDigest>()

    private fun md5Digest(): MessageDigest =
        threadLocal.getOrSet { MessageDigest.getInstance("MD5") }.apply { reset() }

    private fun toHex(bytes: ByteArray): String {
        val out = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            out[i * 2] = hexChars[v ushr 4]
            out[i * 2 + 1] = hexChars[v and 0x0F]
        }
        return String(out)
    }

    fun md5Encode(str: String?): String {
        val digest = md5Digest()
        if (str != null) {
            digest.update(str.toByteArray(Charsets.UTF_8))
        }
        return toHex(digest.digest())
    }

    fun md5Encode(inputStream: InputStream): String {
        val digest = md5Digest()
        val buffer = ByteArray(8192)
        var read: Int
        while (inputStream.read(buffer).also { read = it } != -1) {
            digest.update(buffer, 0, read)
        }
        return toHex(digest.digest())
    }

    fun md5Encode16(str: String): String {
        return md5Encode(str).substring(8, 24)
    }
}
