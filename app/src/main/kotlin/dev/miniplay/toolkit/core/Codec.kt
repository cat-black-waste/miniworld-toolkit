package dev.miniplay.toolkit.core

import android.util.Base64

/**
 * 迷你世界落盘编码：标准 XXTEA + 自定义 base64 表（`ns_http_sec`）。
 * 密钥来自 libMiniBaseEngine.dll 的 .rdata 常量，见 common/xxtea.py。
 */
object Codec {

    private const val DELTA = 0x9E3779B9.toInt()

    private val KEY_BYTES = byteArrayOf(
        0xB4.toByte(), 0x8E.toByte(), 0x6E.toByte(), 0xF4.toByte(),
        0x4E.toByte(), 0xD1.toByte(), 0x3E.toByte(), 0xEE.toByte(),
        0x60.toByte(), 0x61.toByte(), 0x41.toByte(), 0x75.toByte(),
        0x0E.toByte(), 0x72.toByte(), 0x9C.toByte(), 0xF4.toByte(),
    )

    private const val MW_TABLE = "Vg21WQ5KdRt0yNpcr9m4O3PoHaZvsLeCY8FjSwiTkUbuEBIJlAG7fqXM6xDnzh-;"
    private const val STD_TABLE = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    private val toStd = IntArray(128) { -1 }
    private val toMw = CharArray(64)

    init {
        for (i in MW_TABLE.indices) toStd[MW_TABLE[i].code] = i
        for (i in STD_TABLE.indices) toMw[i] = MW_TABLE[i]
    }

    fun mwDecode(text: String): ByteArray? = runCatching {
        val sb = StringBuilder(text.length)
        for (ch in text) {
            when {
                ch.isWhitespace() -> Unit
                ch == '_' -> sb.append('=')
                ch == '=' -> sb.append('=')
                ch.code < 128 && toStd[ch.code] >= 0 -> sb.append(STD_TABLE[toStd[ch.code]])
                else -> return null
            }
        }
        while (sb.length % 4 != 0) sb.append('=')
        Base64.decode(sb.toString(), Base64.DEFAULT)
    }.getOrNull()

    fun mwEncode(bytes: ByteArray): String {
        val std = Base64.encodeToString(bytes, Base64.NO_WRAP)
        val sb = StringBuilder(std.length)
        for (ch in std) {
            when (ch) {
                '=' -> sb.append('_')
                '/' -> sb.append(MW_TABLE[63])
                '+' -> sb.append(MW_TABLE[62])
                else -> {
                    val index = STD_TABLE.indexOf(ch)
                    if (index in 0..63) sb.append(MW_TABLE[index]) else sb.append(ch)
                }
            }
        }
        return sb.toString()
    }

    fun looksLikeMwBase64(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return false
        var checked = 0
        for (b in bytes) {
            if (b == '\n'.code.toByte() || b == '\r'.code.toByte() || b == ' '.code.toByte()) continue
            val ch = b.toInt() and 0xFF
            if (ch >= 128) return false
            val c = ch.toChar()
            if (c != '=' && c != '_' && !MW_TABLE.contains(c)) return false
            checked++
            if (checked > 256) break
        }
        return checked > 16
    }

    private fun keyWords(): IntArray {
        val words = IntArray(4)
        for (i in 0 until 4) {
            words[i] = (KEY_BYTES[i * 4].toInt() and 0xFF) or
                ((KEY_BYTES[i * 4 + 1].toInt() and 0xFF) shl 8) or
                ((KEY_BYTES[i * 4 + 2].toInt() and 0xFF) shl 16) or
                ((KEY_BYTES[i * 4 + 3].toInt() and 0xFF) shl 24)
        }
        return words
    }

    fun xxteaDecrypt(data: ByteArray): ByteArray? {
        if (data.size < 8) return null
        val padded = if (data.size % 4 == 0) data else data.copyOf(data.size + (4 - data.size % 4))
        val n = padded.size / 4
        val v = IntArray(n)
        for (i in 0 until n) {
            v[i] = (padded[i * 4].toInt() and 0xFF) or
                ((padded[i * 4 + 1].toInt() and 0xFF) shl 8) or
                ((padded[i * 4 + 2].toInt() and 0xFF) shl 16) or
                ((padded[i * 4 + 3].toInt() and 0xFF) shl 24)
        }
        val key = keyWords()
        val rounds = 6 + 52 / n
        var sum = rounds * DELTA
        var y = v[0]
        while (sum != 0) {
            val e = (sum ushr 2) and 3
            for (p in n - 1 downTo 1) {
                val z = v[p - 1]
                v[p] -= mx(sum, y, z, p, e, key)
                y = v[p]
            }
            val z = v[n - 1]
            v[0] -= mx(sum, y, z, 0, e, key)
            y = v[0]
            sum -= DELTA
        }
        return wordsToBytes(v)
    }

    fun xxteaEncrypt(data: ByteArray): ByteArray {
        val padded = if (data.size % 4 == 0) data else data.copyOf(data.size + (4 - data.size % 4))
        val n = padded.size / 4
        if (n < 2) return padded
        val v = IntArray(n)
        for (i in 0 until n) {
            v[i] = (padded[i * 4].toInt() and 0xFF) or
                ((padded[i * 4 + 1].toInt() and 0xFF) shl 8) or
                ((padded[i * 4 + 2].toInt() and 0xFF) shl 16) or
                ((padded[i * 4 + 3].toInt() and 0xFF) shl 24)
        }
        val key = keyWords()
        val rounds = 6 + 52 / n
        var sum = 0
        var z = v[n - 1]
        repeat(rounds) {
            sum += DELTA
            val e = (sum ushr 2) and 3
            var p = 0
            while (p < n - 1) {
                val y = v[p + 1]
                v[p] += mx(sum, y, z, p, e, key)
                z = v[p]
                p++
            }
            val y = v[0]
            v[n - 1] += mx(sum, y, z, n - 1, e, key)
            z = v[n - 1]
        }
        return wordsToBytes(v)
    }

    private fun mx(sum: Int, y: Int, z: Int, p: Int, e: Int, key: IntArray): Int {
        return (((z ushr 5) xor (y shl 2)) + ((y ushr 3) xor (z shl 4))) xor
            ((sum xor y) + (key[(p and 3) xor e] xor z))
    }

    private fun wordsToBytes(words: IntArray): ByteArray {
        val out = ByteArray(words.size * 4)
        for (i in words.indices) {
            val w = words[i]
            out[i * 4] = (w and 0xFF).toByte()
            out[i * 4 + 1] = ((w ushr 8) and 0xFF).toByte()
            out[i * 4 + 2] = ((w ushr 16) and 0xFF).toByte()
            out[i * 4 + 3] = ((w ushr 24) and 0xFF).toByte()
        }
        return out
    }
}
