package dev.miniplay.toolkit.core

import android.content.pm.PackageManager
import android.util.Base64
import rikka.shizuku.Shizuku
import java.util.concurrent.TimeUnit

enum class BackendKind(val label: String) {
    NONE("未授权"),
    ROOT("Root"),
    SHIZUKU("Shizuku"),
}

data class ExecResult(val code: Int, val output: String) {
    val ok: Boolean get() = code == 0
}

/**
 * 单一通道：所有文件操作都转成一条 shell 命令。
 * Root 走 su -c，Shizuku 走 newProcess("sh -c")，上层代码只认 [exec]。
 */
object Shell {

    @Volatile
    var kind: BackendKind = BackendKind.NONE
        private set

    fun setKind(value: BackendKind) {
        kind = value
    }

    fun quote(path: String): String = "'" + path.replace("'", "'\\''") + "'"

    fun rootAvailable(): Boolean = runCatching {
        val proc = ProcessBuilder("su", "-c", "id").redirectErrorStream(true).start()
        // 必须先等进程结束再读，否则 su 等待授权时会卡在 readText()
        val finished = proc.waitFor(5, TimeUnit.SECONDS)
        if (!finished) {
            runCatching { proc.destroy() }
            return false
        }
        val out = proc.inputStream.bufferedReader().readText()
        proc.exitValue() == 0 && out.contains("uid=0")
    }.getOrDefault(false)

    fun shizukuAvailable(): Boolean = runCatching {
        Shizuku.pingBinder() &&
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    fun shizukuRunning(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    /** prefer 为 NONE 表示自动挑一个可用的。 */
    fun detect(prefer: BackendKind): BackendKind = when (prefer) {
        BackendKind.ROOT -> if (rootAvailable()) BackendKind.ROOT else BackendKind.NONE
        BackendKind.SHIZUKU -> if (shizukuAvailable()) BackendKind.SHIZUKU else BackendKind.NONE
        BackendKind.NONE -> when {
            rootAvailable() -> BackendKind.ROOT
            shizukuAvailable() -> BackendKind.SHIZUKU
            else -> BackendKind.NONE
        }
    }

    fun exec(cmd: String, timeoutMs: Long = 20_000): ExecResult {
        if (kind == BackendKind.NONE) return ExecResult(-2, "未授权，无法执行")
        return runCatching {
            val proc = startProcess(cmd) ?: return ExecResult(-2, "启动失败")
            readProcess(proc, timeoutMs)
        }.getOrElse { ExecResult(-3, it.message ?: it.javaClass.simpleName) }
    }

    private fun startProcess(cmd: String): Process? = when (kind) {
        BackendKind.ROOT -> ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start()
        BackendKind.SHIZUKU -> shizukuProcess(cmd)
        BackendKind.NONE -> null
    }

    /**
     * Shizuku 13.x 把 newProcess 收成了私有方法，公开接口只剩权限与 binder。
     * 这里用反射取回同一个方法；失败就当通道不可用，不影响 Root。
     */
    private fun shizukuProcess(cmd: String): Process? = runCatching {
        val arrayClass = emptyArray<String>().javaClass
        val method = Shizuku::class.java.getDeclaredMethod(
            "newProcess",
            arrayClass,
            arrayClass,
            String::class.java,
        )
        method.isAccessible = true
        method.invoke(null, arrayOf("sh", "-c", cmd), null, null) as? Process
    }.getOrNull()

    private fun readProcess(proc: Process, timeoutMs: Long): ExecResult {
        val buffer = StringBuilder()
        val reader = Thread {
            runCatching {
                proc.inputStream.bufferedReader().use { r ->
                    var line = r.readLine()
                    while (line != null) {
                        buffer.append(line).append('\n')
                        line = r.readLine()
                    }
                }
            }
        }
        reader.isDaemon = true
        reader.start()

        val finished = proc.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
        if (!finished) {
            runCatching { proc.destroy() }
            reader.join(600)
            return ExecResult(-1, buffer.toString() + "\n[超时]")
        }
        reader.join(1_500)
        val code = runCatching { proc.exitValue() }.getOrDefault(-4)
        return ExecResult(code, buffer.toString())
    }

    /** 只读文件开头 [maxBytes] 字节，避免整个地图存档 base64 过大。 */
    fun readHead(path: String, maxBytes: Int): ByteArray? {
        val result = exec("head -c $maxBytes ${quote(path)} 2>/dev/null | base64", 40_000)
        if (!result.ok || result.output.isBlank()) return null
        val clean = result.output.filterNot { it.isWhitespace() }
        return runCatching { Base64.decode(clean, Base64.DEFAULT) }.getOrNull()
    }

    fun readFile(path: String): ByteArray? {
        val result = exec("base64 ${quote(path)} 2>/dev/null")
        if (!result.ok || result.output.isBlank()) return null
        val clean = result.output.filterNot { it.isWhitespace() }
        return runCatching { Base64.decode(clean, Base64.DEFAULT) }.getOrNull()
    }

    fun writeFile(path: String, data: ByteArray): Boolean {
        if (kind == BackendKind.NONE) return false
        return runCatching {
            val proc = startProcess("base64 -d > ${quote(path)}") ?: return false
            val encoded = Base64.encodeToString(data, Base64.NO_WRAP)
            proc.outputStream.use { it.write(encoded.toByteArray(Charsets.US_ASCII)) }
            readProcess(proc, 30_000).ok
        }.getOrDefault(false)
    }

    fun exists(path: String): Boolean =
        exec("test -e ${quote(path)} && echo 1 || echo 0").output.trim() == "1"

    fun isDir(path: String): Boolean =
        exec("test -d ${quote(path)} && echo 1 || echo 0").output.trim() == "1"

    fun mkdirs(path: String): Boolean =
        exec("mkdir -p ${quote(path)} 2>/dev/null && echo 1 || echo 0").output.trim() == "1"

    fun remove(path: String): Boolean =
        exec("rm -rf ${quote(path)} 2>/dev/null && echo 1 || echo 0").output.trim() == "1"

    fun rename(from: String, to: String): Boolean =
        exec("mv ${quote(from)} ${quote(to)} 2>/dev/null && echo 1 || echo 0").output.trim() == "1"

    fun duSize(path: String): Long =
        exec("du -sk ${quote(path)} 2>/dev/null").output
            .lineSequence().firstOrNull()?.trim()?.substringBefore('\t')
            ?.toLongOrNull()?.times(1024) ?: 0L
}
