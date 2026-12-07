package dev.miniplay.toolkit.core

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * 迷你世界地图目录扫描。
 *
 * 目录布局：`.../files/miniplay/data/w<owid>/`
 * 已经确认的子结构（docs/UGC.md、docs/FORMATS.md）：
 * - `mods/`            地图插件库，`list_manifest.json` 记录启用顺序
 * - `modpkg/`          编辑器工作副本
 * - `wdesc.fb`         存档描述（地图名 / 作者 / 版本 / uuid / 简介）
 * - `*.r`              区块存档，4096 字节分页
 *
 * `.r` 记录布局：
 * - 第 0 页：32x32 = 1024 个 u32 区块索引，非 0 表示该区块有存档
 * - 第 1 页：第二元数据表，原始文档标注为用途待确认
 * - 第 2 页起：区块记录，按页对齐
 *     记录头 = u32 payload_size + u32 flags
 *     flags 高 4 位 = 压缩类型（0x2 引擎自研 / 0x3 zstd）
 *     flags 低 28 位 = 解压后大小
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
        val name: String,
        val path: String,
        val sizeBytes: Long,
        val rCount: Int,
        val hasMods: Boolean,
        val hasDesc: Boolean,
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

    /** 扫描 data 下的 w<owid> 目录。 */
    fun scan(dataDir: String): List<MapFolder> {
        if (dataDir.isBlank()) return emptyList()
        val cmd = buildString {
            append("for d in ").append(Shell.quote(dataDir)).append("/w*; do ")
            append("[ -d \"\$d\" ] || continue; ")
            append("n=\${d##*/}; id=\${n#w}; ")
            append("sz=\$(du -sk \"\$d\" 2>/dev/null | awk '{print \$1}'); ")
            append("rc=\$(find \"\$d\" -maxdepth 1 -type f -name '*.r' 2>/dev/null | wc -l); ")
            append("mc=0; [ -d \"\$d/mods\" ] && mc=1; ")
            append("dc=0; [ -f \"\$d/wdesc.fb\" ] && dc=1; ")
            append("echo \"\$id|\$sz|\$rc|\$mc|\$dc|\$n|\$d\"; ")
            append("done")
        }
        val result = Shell.exec(cmd, 60_000)
        if (!result.ok) return emptyList()
        return result.output.lineSequence()
            .mapNotNull { line ->
                val p = line.split('|', limit = 7)
                if (p.size != 7) return@mapNotNull null
                MapFolder(
                    id = p[0].ifBlank { p[5].removePrefix("w") },
                    name = p[5],
                    path = p[6],
                    sizeBytes = (p[1].toLongOrNull() ?: 0L) * 1024L,
                    rCount = p[2].toIntOrNull() ?: 0,
                    hasMods = p[3] == "1",
                    hasDesc = p[4] == "1",
                )
            }
            .sortedByDescending { it.sizeBytes }
            .toList()
    }

    /** 取地图目录里体积最大的 .r，作为主存档。 */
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
