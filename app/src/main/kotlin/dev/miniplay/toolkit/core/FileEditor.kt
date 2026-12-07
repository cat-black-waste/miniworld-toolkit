package dev.miniplay.toolkit.core

import java.util.Locale

/**
 * 文件读写与编码识别。
 *
 * 迷你世界常见的落盘形态：
 * - 纯文本：`.lua` / `.json` / `.txt` / `allocatedidid.json`
 * - 自定义 base64 + XXTEA：`mods/list_manifest.json`，以及 `ss/vardata` 下的 `.data`
 * - FlatBuffers / 二进制：`*.fb`、`*.r`
 *
 * 写回时先备份 `.bak`，写完再解码校验；校验失败就回滚，避免把存档写坏。
 */
object FileEditor {

    enum class Kind {
        TEXT,
        ENCRYPTED_TEXT,
        BINARY,
    }

    data class Doc(
        val path: String,
        val name: String,
        val kind: Kind,
        val text: String,
        val size: Long,
        val truncated: Boolean,
    )

    private const val MAX_EDIT = 2 * 1024 * 1024

    fun open(path: String): Doc? {
        val bytes = Shell.readHead(path, MAX_EDIT) ?: return null
        if (bytes.isEmpty()) {
            return Doc(path, path.substringAfterLast('/'), Kind.TEXT, "", 0, false)
        }

        if (Codec.looksLikeMwBase64(bytes)) {
            val decoded = Codec.mwDecode(bytes.toString(Charsets.ISO_8859_1))
            if (decoded != null) {
                val plain = Codec.xxteaDecrypt(decoded)
                if (plain != null && isText(plain)) {
                    val text = trimTrailingZeros(plain).toString(Charsets.UTF_8)
                    return Doc(
                        path = path,
                        name = path.substringAfterLast('/'),
                        kind = Kind.ENCRYPTED_TEXT,
                        text = text,
                        size = bytes.size.toLong(),
                        truncated = bytes.size >= MAX_EDIT,
                    )
                }
            }
        }

        if (isText(bytes)) {
            return Doc(
                path = path,
                name = path.substringAfterLast('/'),
                kind = Kind.TEXT,
                text = bytes.toString(Charsets.UTF_8),
                size = bytes.size.toLong(),
                truncated = bytes.size >= MAX_EDIT,
            )
        }

        return Doc(
            path = path,
            name = path.substringAfterLast('/'),
            kind = Kind.BINARY,
            text = "",
            size = bytes.size.toLong(),
            truncated = false,
        )
    }

    fun save(doc: Doc, text: String): Boolean {
        if (doc.kind == Kind.BINARY) return false
        val backup = "${doc.path}.bak"
        Shell.exec("cp ${Shell.quote(doc.path)} ${Shell.quote(backup)} 2>/dev/null")
        val payload = when (doc.kind) {
            Kind.TEXT -> text.toByteArray(Charsets.UTF_8)
            Kind.ENCRYPTED_TEXT -> {
                val cipher = Codec.xxteaEncrypt(text.toByteArray(Charsets.UTF_8))
                Codec.mwEncode(cipher).toByteArray(Charsets.US_ASCII)
            }

            Kind.BINARY -> return false
        }
        if (!Shell.writeFile(doc.path, payload)) return false
        // 回读校验；失败就还原
        val verify = open(doc.path)
        val ok = verify != null && verify.text == text
        if (!ok) {
            Shell.exec("cp ${Shell.quote(backup)} ${Shell.quote(doc.path)} 2>/dev/null")
        }
        return ok
    }

    fun isText(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return true
        val sample = bytes.take(8192)
        var printable = 0
        for (b in sample) {
            val v = b.toInt() and 0xFF
            if (v == 0) return false
            if (v < 0x20 && v != 0x09 && v != 0x0A && v != 0x0D) continue
            printable++
        }
        return printable * 100 / sample.size >= 92
    }

    private fun trimTrailingZeros(bytes: ByteArray): ByteArray {
        var end = bytes.size
        while (end > 0 && bytes[end - 1].toInt() == 0) end--
        return if (end == bytes.size) bytes else bytes.copyOf(end)
    }

    fun humanKind(kind: Kind): String = when (kind) {
        Kind.TEXT -> "文本"
        Kind.ENCRYPTED_TEXT -> "base64 + XXTEA"
        Kind.BINARY -> "二进制"
    }

    fun looksLikeJson(text: String): Boolean {
        val trimmed = text.trim()
        return trimmed.startsWith("{") || trimmed.startsWith("[")
    }

    /** 源码编辑的候选值：按 key 命名与当前值给出保守建议。 */
    fun suggestFor(key: String?, current: String?): List<String> {
        val k = key?.lowercase(Locale.ROOT).orEmpty()
        val c = current?.trim().orEmpty()
        val base = mutableListOf<String>()
        when {
            k.contains("enable") || k.contains("visible") || k.contains("open") ||
                k.contains("allow") || k.contains("switch") || k.contains("debug") -> {
                base += listOf("true", "false")
            }

            k.contains("type") || k.contains("mode") || k.contains("kind") -> {
                base += listOf("0", "1", "2", "3")
            }

            k.contains("version") -> {
                base += listOf("1.0.0", "1.58.4")
            }

            k.contains("count") || k.contains("num") || k.contains("size") ||
                k.contains("max") || k.contains("min") -> {
                base += listOf("0", "1", "10", "100")
            }

            c == "true" || c == "false" -> base += listOf("true", "false")
        }
        base += listOf("\"\"", "null")
        return base.distinct()
    }

    data class LineInfo(
        val start: Int,
        val end: Int,
        val key: String,
        val value: String?,
    )

    /** 取光标所在行：返回行区间、key 与值文本。 */
    fun lineAt(text: String, cursor: Int): LineInfo? {
        if (text.isEmpty()) return null
        val pos = cursor.coerceIn(0, text.length)
        val start = if (pos == 0) {
            0
        } else {
            val idx = text.lastIndexOf('\n', pos - 1)
            if (idx < 0) 0 else idx + 1
        }
        var end = text.indexOf('\n', pos)
        if (end < 0) end = text.length
        val line = text.substring(start, end)
        val match = Regex("\"([^\"]+)\"\\s*:\\s*(.+?)\\s*,?\\s*$").find(line)
            ?: return LineInfo(start, end, "", null)
        return LineInfo(start, end, match.groupValues[1], match.groupValues[2])
    }
}
