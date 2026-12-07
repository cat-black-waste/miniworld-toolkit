package dev.miniplay.toolkit.core

/**
 * 存档描述 wdesc.fb 是 FlatBuffers（字段顺序见 docs/FORMATS.md 第 657/718 行）：
 * [0] worldid、[2] 地图名、[12] 作者 uin、[13] 作者昵称、[16] 客户端版本、[29] uuid。
 * 这里只取能对上的字符串字段，不解析整棵树。
 */
object MapMeta {

    data class Desc(
        val name: String?,
        val author: String?,
        val version: String?,
    )

    fun readDesc(folderPath: String): Desc? {
        val head = Shell.readHead("$folderPath/wdesc.fb", 16_384) ?: return null
        return parseDesc(head)
    }

    fun parseDesc(head: ByteArray): Desc? {
        if (head.size < 8) return null
        return Desc(
            name = fbString(head, 2),
            author = fbString(head, 13),
            version = fbString(head, 16),
        )
    }

    private fun fbString(bytes: ByteArray, field: Int): String? {
        val root = readU32(bytes, 0)
        if (root <= 0 || root + 4 > bytes.size) return null
        val soffset = readI32(bytes, root)
        val vtable = root - soffset
        if (vtable < 0 || vtable + 4 > bytes.size) return null
        val vtableSize = readU16(bytes, vtable)
        val slot = 4 + field * 2
        if (slot + 2 > vtableSize || vtable + slot + 2 > bytes.size) return null
        val fieldOffset = readU16(bytes, vtable + slot)
        if (fieldOffset == 0) return null
        val pos = root + fieldOffset
        if (pos + 4 > bytes.size) return null
        val target = pos + readU32(bytes, pos)
        if (target + 4 > bytes.size) return null
        val length = readU32(bytes, target)
        if (length <= 0 || length > 4096 || target + 4 + length > bytes.size) return null
        val text = runCatching { String(bytes, target + 4, length, Charsets.UTF_8) }.getOrNull()
        return text?.takeIf { it.isNotBlank() && it.all { ch -> ch == '\n' || ch == '\t' || !ch.isISOControl() } }
    }

    private fun readU16(bytes: ByteArray, offset: Int): Int {
        if (offset + 2 > bytes.size) return 0
        return (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)
    }

    private fun readU32(bytes: ByteArray, offset: Int): Int {
        if (offset + 4 > bytes.size) return 0
        return (bytes[offset].toInt() and 0xFF) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 3].toInt() and 0xFF) shl 24)
    }

    private fun readI32(bytes: ByteArray, offset: Int): Int = readU32(bytes, offset)
}
