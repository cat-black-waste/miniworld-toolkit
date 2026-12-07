package dev.miniplay.toolkit.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.miniplay.toolkit.ToolkitState
import dev.miniplay.toolkit.core.BackendKind
import dev.miniplay.toolkit.core.Shell
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.Check
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun SettingsScreen(
    state: ToolkitState,
    prefer: BackendKind,
    onPreferChange: (BackendKind) -> Unit,
    onRequestShizuku: () -> Unit,
) {
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp),
    ) {
        SmallTitle("权限通道")
        Card(modifier = Modifier.fillMaxWidth()) {
            BackendRow(
                title = "自动",
                summary = "Root 优先，其次 Shizuku",
                value = BackendKind.NONE,
                current = prefer,
                onChange = onPreferChange,
            )
            HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
            BackendRow(
                title = "仅 Root",
                summary = "su 不可用时保持未授权",
                value = BackendKind.ROOT,
                current = prefer,
                onChange = onPreferChange,
            )
            HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
            BackendRow(
                title = "仅 Shizuku",
                summary = "通过 shell 身份读写",
                value = BackendKind.SHIZUKU,
                current = prefer,
                onChange = onPreferChange,
            )
        }

        Spacer(Modifier.height(12.dp))
        SmallTitle("运行")
        Card(modifier = Modifier.fillMaxWidth()) {
            BasicComponent(
                title = "重新检测",
                summary = "当前通道：${state.backend.label}",
                onClick = { scope.launch { state.detect(prefer) } },
            )
            HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
            BasicComponent(
                title = "请求 Shizuku 授权",
                summary = if (Shell.shizukuRunning()) "Shizuku 服务正在运行" else "需要先启动 Shizuku",
                onClick = onRequestShizuku,
            )
            HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
            BasicComponent(
                title = "数据目录",
                summary = state.instance?.path ?: "未选择实例",
            )
        }

        Spacer(Modifier.height(12.dp))
        SmallTitle("关于")
        Card(modifier = Modifier.fillMaxWidth()) {
            BasicComponent(title = "版本", summary = "1.0.0")
            HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
            BasicComponent(title = "界面", summary = "Miuix 0.9.5-rc02")
            HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
            BasicComponent(title = "液体玻璃", summary = "AndroidLiquidGlass 2.0.2")
            HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
            BasicComponent(title = "体积", summary = "R8 代码压缩 + 资源收缩")
        }

        Spacer(Modifier.height(12.dp))
        SmallTitle("设备")
        Card(modifier = Modifier.fillMaxWidth()) {
            BasicComponent(title = "架构", summary = android.os.Build.SUPPORTED_ABIS.firstOrNull() ?: "未知")
            HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
            BasicComponent(title = "系统", summary = "Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})")
        }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun BackendRow(
    title: String,
    summary: String,
    value: BackendKind,
    current: BackendKind,
    onChange: (BackendKind) -> Unit,
) {
    BasicComponent(
        title = title,
        summary = summary,
        onClick = { onChange(value) },
        endActions = {
            if (current == value) {
                Icon(
                    imageVector = MiuixIcons.Basic.Check,
                    contentDescription = null,
                    tint = MiuixTheme.colorScheme.primary,
                )
            }
        },
    )
}
