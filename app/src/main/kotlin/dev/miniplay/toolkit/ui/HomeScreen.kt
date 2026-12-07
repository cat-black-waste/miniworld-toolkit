package dev.miniplay.toolkit.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.miniplay.toolkit.ToolkitState
import dev.miniplay.toolkit.core.BackendKind
import dev.miniplay.toolkit.core.Shell
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.ArrowRight
import top.yukonga.miuix.kmp.icon.basic.Check
import top.yukonga.miuix.kmp.icon.extended.Lock
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType

@Composable
fun HomeScreen(
    state: ToolkitState,
    onRequestShizuku: () -> Unit,
    onOpenFiles: () -> Unit,
) {
    val scope = rememberCoroutineScope()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
    ) {
        item { StatusCard(state) }
        item { Spacer(Modifier.height(12.dp)) }
        item { SmallTitle("游戏实例") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                if (state.instances.isEmpty()) {
                    BasicComponent(
                        title = if (state.backend == BackendKind.NONE) "先完成授权" else "未发现实例",
                        summary = if (state.backend == BackendKind.NONE) {
                            "读取 Android/data 需要 Root 或 Shizuku"
                        } else {
                            "安装迷你世界并运行一次，然后点下面的重新检测"
                        },
                    )
                } else {
                    state.instances.forEachIndexed { index, item ->
                        if (index > 0) {
                            HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
                        }
                        BasicComponent(
                            title = item.pkg,
                            summary = item.path,
                            onClick = {
                                state.instance = item
                                state.path = item.path
                                scope.launch {
                                    state.load(item.path)
                                    onOpenFiles()
                                }
                            },
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
        item { SmallTitle("权限") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                BasicComponent(
                    title = "重新检测",
                    summary = "自动选择：Root 优先，其次是 Shizuku",
                    onClick = { scope.launch { state.detect(BackendKind.NONE) } },
                    endActions = {
                        Icon(imageVector = MiuixIcons.Refresh, contentDescription = null)
                    },
                )
                HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
                BasicComponent(
                    title = "请求 Shizuku 授权",
                    summary = if (Shell.shizukuRunning()) {
                        "Shizuku 服务正在运行"
                    } else {
                        "需要先在设备上启动 Shizuku"
                    },
                    onClick = onRequestShizuku,
                    endActions = {
                        Icon(
                            imageVector = MiuixIcons.Basic.ArrowRight,
                            contentDescription = null,
                        )
                    },
                )
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun StatusCard(state: ToolkitState) {
    val dark = isSystemInDarkTheme()
    val colors = MiuixTheme.colorScheme
    val ok = state.backend != BackendKind.NONE

    val container = when (state.backend) {
        BackendKind.ROOT -> if (dark) Color(0xFF17361F) else Color(0xFFDFFAE4)
        BackendKind.SHIZUKU -> if (dark) Color(0xFF14263D) else Color(0xFFDCEBFF)
        BackendKind.NONE -> colors.surfaceContainer
    }
    val accent = when (state.backend) {
        BackendKind.ROOT -> Color(0xFF36D167)
        BackendKind.SHIZUKU -> Color(0xFF4C9AFF)
        BackendKind.NONE -> colors.error
    }

    val title = when {
        state.detecting -> "正在检测权限"
        state.backend == BackendKind.ROOT -> "Root 已授权"
        state.backend == BackendKind.SHIZUKU -> "Shizuku 已授权"
        else -> "未授权"
    }
    val subtitle = when (state.backend) {
        BackendKind.ROOT -> "su 可用，可读写 Android/data"
        BackendKind.SHIZUKU -> "以 shell 身份读写游戏数据目录"
        BackendKind.NONE -> "授予 Root 或启动 Shizuku 后可用"
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.defaultColors(color = container),
        pressFeedbackType = PressFeedbackType.Tilt,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(146.dp),
        ) {
            Icon(
                imageVector = if (ok) MiuixIcons.Basic.Check else MiuixIcons.Lock,
                contentDescription = null,
                tint = accent.copy(alpha = 0.85f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 10.dp, y = 16.dp)
                    .size(112.dp),
            )
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(18.dp),
            ) {
                Text(text = title, style = MiuixTheme.textStyles.title3)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = MiuixTheme.textStyles.body2,
                    color = colors.onSurfaceVariantSummary,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = buildString {
                        append(if (ok) "通道 " else "状态 ")
                        append(state.backend.label)
                        append(" · 实例 ")
                        append(state.instances.size)
                    },
                    style = MiuixTheme.textStyles.footnote1,
                    color = colors.onSurfaceVariantSummary,
                )
            }
        }
    }
}
