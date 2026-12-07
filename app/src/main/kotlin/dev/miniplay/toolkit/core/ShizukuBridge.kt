package dev.miniplay.toolkit.core

import android.content.Context
import android.content.pm.PackageManager
import rikka.shizuku.Shizuku

/**
 * Shizuku 的 binder 是异步到达的：应用启动时 pingBinder 往往还是 false，
 * 直接 requestPermission 会静默失败。这里先挂监听，状态变化时回调 UI。
 */
object ShizukuBridge {

    const val REQUEST_CODE = 1001
    const val PACKAGE = "moe.shizuku.privileged.api"

    enum class State {
        NOT_INSTALLED,
        NOT_RUNNING,
        NO_PERMISSION,
        GRANTED,
    }

    private var initialized = false

    fun init(onChange: () -> Unit) {
        if (initialized) return
        initialized = true
        runCatching {
            Shizuku.addBinderReceivedListenerSticky { onChange() }
            Shizuku.addBinderDeadListener { onChange() }
            Shizuku.addRequestPermissionResultListener { _, _ -> onChange() }
        }
    }

    fun isInstalled(context: Context): Boolean = runCatching {
        context.packageManager.getPackageInfo(PACKAGE, 0)
        true
    }.getOrDefault(false)

    fun isRunning(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    fun hasPermission(): Boolean = runCatching {
        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    fun state(context: Context): State = when {
        !isInstalled(context) -> State.NOT_INSTALLED
        !isRunning() -> State.NOT_RUNNING
        !hasPermission() -> State.NO_PERMISSION
        else -> State.GRANTED
    }

    /** 返回是否真的发出了请求（binder 未就绪时不发）。 */
    fun requestPermission(): Boolean {
        if (!isRunning()) return false
        if (hasPermission()) return true
        return runCatching {
            Shizuku.requestPermission(REQUEST_CODE)
            true
        }.getOrDefault(false)
    }

    fun label(context: Context): String = when (state(context)) {
        State.NOT_INSTALLED -> "未安装 Shizuku"
        State.NOT_RUNNING -> "Shizuku 未运行"
        State.NO_PERMISSION -> "未授权"
        State.GRANTED -> "已授权"
    }
}
