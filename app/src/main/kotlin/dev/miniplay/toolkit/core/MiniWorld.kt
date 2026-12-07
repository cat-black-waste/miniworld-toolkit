package dev.miniplay.toolkit.core

/** 迷你世界数据目录的发现与文件操作。 */
object MiniWorld {

    private const val DATA_ROOT = "/storage/emulated/0/Android/data"
    private const val PKG_PREFIX = "com.minitech.miniworld"
    private const val TAIL = "files/miniplay/data"

    data class Instance(val pkg: String, val path: String)

    data class Entry(
        val name: String,
        val dir: Boolean,
        val size: Long,
        val fullPath: String,
    )

    /** 扫描 com.minitech.miniworld.* 的实例，只保留 miniplay/data 真实存在的那些。 */
    fun instances(): List<Instance> {
        val listing = Shell.exec("ls -1 $DATA_ROOT 2>/dev/null")
        if (!listing.ok) return emptyList()
        return listing.output.lineSequence()
            .map { it.trim() }
            .filter { it.startsWith(PKG_PREFIX) && it.length > PKG_PREFIX.length }
            .map { Instance(it, "$DATA_ROOT/$it/$TAIL") }
            .filter { Shell.isDir(it.path) }
            .sortedBy { it.pkg }
            .toList()
    }

    fun list(path: String): List<Entry> {
        val cmd = buildString {
            append("cd ").append(Shell.quote(path)).append(" 2>/dev/null && ")
            append("for f in ./* ./.[!.]*; do ")
            append("[ -e \"\$f\" ] && stat -c '%F|%s|%n' -- \"\$f\"; ")
            append("done 2>/dev/null")
        }
        val result = Shell.exec(cmd)
        if (!result.ok && result.output.isBlank()) return emptyList()

        val dir = path.trimEnd('/')
        return result.output.lineSequence()
            .mapNotNull { line ->
                val parts = line.split('|', limit = 3)
                if (parts.size != 3) return@mapNotNull null
                val name = parts[2].removePrefix("./")
                if (name == "." || name == "..") return@mapNotNull null
                Entry(
                    name = name,
                    dir = parts[0].contains("directory"),
                    size = parts[1].toLongOrNull() ?: 0L,
                    fullPath = "$dir/$name",
                )
            }
            .sortedWith(compareByDescending<Entry> { it.dir }.thenBy { it.name.lowercase() })
            .toList()
    }

    fun parentOf(path: String): String? {
        val trimmed = path.trimEnd('/')
        val idx = trimmed.lastIndexOf('/')
        if (idx <= 0) return null
        val parent = trimmed.substring(0, idx)
        return if (parent.length < DATA_ROOT.length) null else parent
    }

    fun humanSize(bytes: Long): String = when {
        bytes >= 1L shl 30 -> String.format("%.1f GB", bytes / (1L shl 30).toDouble())
        bytes >= 1L shl 20 -> String.format("%.1f MB", bytes / (1L shl 20).toDouble())
        bytes >= 1L shl 10 -> String.format("%.1f KB", bytes / (1L shl 10).toDouble())
        else -> "$bytes B"
    }
}
