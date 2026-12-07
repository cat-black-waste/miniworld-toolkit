package dev.miniplay.toolkit.core

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * 迷你世界地图目录扫描。目录布局 `.../files/miniplay/data/w<owid>/`。
 *
 * 扫描只跑一次 shell：du 拿大小、find 拿 .r、ls 拿 mods/cover、循环 head 拿 wdesc.fb，
 * 避免每个目录都 fork 一组进程。
 *
 * `.r` 布局：4096 字节/页；第 0 页 32x32 区块索引；第 2 页起为记录
 * （u32 payload_size + u32 flags，flags 高 4 位压缩类型 2/3，低 28 位解压后大小）。
 */
object MapScanner {

    const val PAGE = 4096
    private const val CHUNK_AXIS = 32
    private const val CHUNK_COUNT = CHUNK_AXIS * CHUNK_AXIS
    private const val MIN_RECORD = 300
    private const val MAX_RECORD = 200_000
    private const val TYPE_ENGINE = 0x2
    private const val TYPE_ZSTD = 0x3
    private const val MAX_HEAD = 4 * 1024 * 1024

    data class MapFolder(
        val id: String,
        val dirName: String,
        val path: String,
        val sizeBytes: Long,
        val rCount: Int,
        val hasMods: Boolean,
        val coverPath: String?,
        val name: String?,
        val author: String?,
        val version: String?,
    )

    data class MapFile(
        val name: String,
        val path: String,
        val size: Long,
        val mtime: Long,
    )

    data class Info(
        val totalSize: Long,
        val pages: Int,
        val chunkCount: Int,
        val records: Int,
        val zstdRecords: Int,
        val engineRecords: Int,
        val unknownPages: Int,
        val chunkMask: BooleanArray,
        val truncated: Boolean,
    )

    fun scan(dataDir: String): List<MapFolder> {
        if (dataDir.isBlank()) return emptyList()
        val quoted = Shell.quote(dataDir)
        val cmd = buildString {
            append("cd ").append(quoted).append(" 2>/dev/null || exit 1; ")
            append("echo '##du'; du -sk w* 2>/dev/null; ")
            append("echo '##r'; find . -maxdepth 2 -type f -name '*.r' 2>/dev/null; ")
            append("echo '##mods'; ls -d w*/mods 2>/dev/null; ")
            append("echo '##cover'; ls w*/cover.* 2>/dev/null; ")
            append("echo '##desc'; for f in w*/wdesc.fb; do ")
            append("[ -f \"\$f\" ] && { echo \"@@\$f\"; head -c 16384 \"\$f\" | base64; }; ")
            append("done")
        }
        val result = Shell.exec(cmd, 60_000)
        if (!result.ok && result.output.isBlank()) return emptyList()

        val sections = HashMap<String, StringBuilder>()
        var current = ""
        for (line in result.output.lineSequence()) {
            when {
                line.startsWith("##") -> {
                    current = line.removePrefix("##")
                    sections.getOrPut(current) { StringBuilder() }
                }

                line.startsWith("@@") -> {
                    current = "desc:" + line.removePrefix("@@")
                    sections.getOrPut(current) { StringBuilder() }
                }

                else -> sections[current]?.append(line)
            }
        }

        val sizes = HashMap<String, Long>()
        sections["du"]?.lineSequence()?.forEach { line ->
            val tab = line.indexOf('\t')
            if (tab > 0) {
                val size = line.substring(0, tab).trim().toLongOrNull() ?: 0L
                val name = line.substring(tab + 1).trim()
                if (name.startsWith("w")) sizes[name] = size * 1024L
            }
        }

        val rCounts = HashMap<String, Int>()
        sections["r"]?.lineSequence()?.forEach { line ->
            val trimmed = line.trim().removePrefix("./")
            val dir = trimmed.substringBefore('/')
            if (dir.startsWith("w")) rCounts[dir] = (rCounts[dir] ?: 0) + 1
        }

        val mods = sections["mods"]?.lines()?.map { it.trim().substringBefore('/') }?.toSet().orEmpty()
        val covers = sections["cover"]?.lines()?.associate { it.trim().substringBefore('/') to it.trim() }.orEmpty()

        val descs = HashMap<String, MapMeta.Desc>()
        for ((key, value) in sections) {
            if (!key.startsWith("desc:")) continue
            val dir = key.removePrefix("desc:").substringBefore('/')
            val bytes = Codec.mwDecode(value.toString()) ?: continue
            MapMeta.parseDesc(bytes)?.let { descs[dir] = it }
        }

        return sizes.map { (dir, size) ->
            val desc = descs[dir]
            MapFolder(
                id = dir.removePrefix("w"),
                dirName = dir,
                path = "$dataDir/$dir",
                sizeBytes = size,
                rCount = rCounts[dir] ?: 0,
                hasMods = mods.contains(dir),
                coverPath = covers[dir]?.let { "$dataDir/$it" },
                name = desc?.name,
                author = desc?.author,
                version = desc?.version,
            )
        }.sortedByDescending { it.sizeBytes }
    }

    fun largestR(folder: MapFolder): MapFile? {
        val cmd = "find ${Shell.quote(folder.path)} -maxdepth 1 -type f -name '*.r' " +
            "-exec stat -c '%s|%Y|%n' {} \\; 2>/dev/null | sort -t'|' -k1 -n | tail -n 1"
        val result = Shell.exec(cmd, 30_000)
        if (!result.ok) return null
        val line = result.output.trim().lineSequence().lastOrNull()?.trim().orEmpty()
        if (line.isEmpty()) return null
        val p = line.split('|', limit = 3)
        if (p.size != 3) return null
        return MapFile(
            name = p[2].substringAfterLast('/'),
            path = p[2],
            size = p[0].toLongOrNull() ?: 0L,
            mtime = (p[1].toLongOrNull() ?: 0L) * 1000L,
        )
    }

    /** 列表缩略图用：只读主 .r 的第一页索引表。 */
    fun quickMask(folder: MapFolder): BooleanArray? {
        val main = largestR(folder) ?: return null
        val head = Shell.readHead(main.path, 8192) ?: return null
        return parseMask(head)
    }

    fun parseMask(bytes: ByteArray): BooleanArray {
        val mask = BooleanArray(CHUNK_COUNT)
        if (bytes.size < PAGE) return mask
        val head = ByteBuffer.wrap(bytes, 0, PAGE).order(ByteOrder.LITTLE_ENDIAN)
        for (index in 0 until CHUNK_COUNT) {
            if (head.getInt(index * 4) != 0) mask[index] = true
        }
        return mask
    }

    fun info(file: MapFile): Info? {
        val head = Shell.readHead(file.path, MAX_HEAD) ?: return null
        val info = parse(head, file.size)
        return info.copy(truncated = info.truncated || file.size > head.size)
    }

    fun parse(bytes: ByteArray, totalSize: Long): Info {
        val pages = if (totalSize > 0) (totalSize / PAGE).toInt() else bytes.size / PAGE
        val mask = BooleanArray(CHUNK_COUNT)
        var chunks = 0

        if (bytes.size >= PAGE) {
            val head = ByteBuffer.wrap(bytes, 0, PAGE).order(ByteOrder.LITTLE_ENDIAN)
            for (index in 0 until CHUNK_COUNT) {
                if (head.getInt(index * 4) != 0) {
                    mask[index] = true
                    chunks++
                }
            }
        }

        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var page = 2
        var records = 0
        var zstd = 0
        var engine = 0
        var unknown = 0
        var truncated = bytes.size < totalSize

        while ((page + 1) * PAGE <= bytes.size) {
            val offset = page * PAGE
            val size = buffer.getInt(offset)
            val flags = buffer.getInt(offset + 4)
            val type = (flags ushr 28) and 0xF
            val valid = size in MIN_RECORD..MAX_RECORD && (type == TYPE_ENGINE || type == TYPE_ZSTD)
            if (!valid) {
                unknown++
                page++
                continue
            }
            records++
            if (type == TYPE_ZSTD) zstd++ else engine++
            val end = offset + 8L + size
            val nextPage = ((end + PAGE - 1) / PAGE).toInt()
            if (end > bytes.size) {
                truncated = true
                break
            }
            page = if (nextPage > page) nextPage else page + 1
        }

        return Info(
            totalSize = totalSize,
            pages = pages,
            chunkCount = chunks,
            records = records,
            zstdRecords = zstd,
            engineRecords = engine,
            unknownPages = unknown,
            chunkMask = mask,
            truncated = truncated,
        )
    }

    fun chunkX(index: Int): Int = index % CHUNK_AXIS

    fun chunkZ(index: Int): Int = index / CHUNK_AXIS
}
