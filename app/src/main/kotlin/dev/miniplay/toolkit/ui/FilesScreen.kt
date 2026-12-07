package dev.miniplay.toolkit.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.miniplay.toolkit.ToolkitState
import dev.miniplay.toolkit.core.MiniWorld
import dev.miniplay.toolkit.core.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.File
import top.yukonga.miuix.kmp.icon.extended.Folder
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun FilesScreen(state: ToolkitState) {
    val scope = rememberCoroutineScope()
    var selected by remember { mutableStateOf<MiniWorld.Entry?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = state.path.ifEmpty { "未选择实例" },
                    style = MiuixTheme.textStyles.body2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(
                        text = "${state.entries.size} 项 · " + if (state.busy) "读取中" else "就绪",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Spacer(Modifier.weight(1f))
                    TextButton(
                        text = "上一级",
                        onClick = { scope.launch { state.up() } },
                    )
                    Spacer(Modifier.width(8.dp))
                    TextButton(
                        text = "刷新",
                        onClick = { scope.launch { state.load(state.path) } },
                    )
                }
            }
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 12.dp, vertical = 12.dp),
        ) {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (state.entries.isEmpty()) {
                    BasicComponent(
                        title = if (state.busy) "读取中" else "空目录",
                        summary = "miniplay/data 下没有内容",
                    )
                } else {
                    state.entries.forEachIndexed { index, entry ->
                        if (index > 0) {
                            HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
                        }
                        BasicComponent(
                            title = entry.name,
                            summary = if (entry.dir) "文件夹" else MiniWorld.humanSize(entry.size),
                            startAction = {
                                Icon(
                                    imageVector = if (entry.dir) MiuixIcons.Folder else MiuixIcons.File,
                                    contentDescription = null,
                                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            },
                            onClick = {
                                if (entry.dir) {
                                    scope.launch { state.enter(entry) }
                                } else {
                                    selected = entry
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    OverlayBottomSheet(
        show = selected != null,
        title = selected?.name ?: "",
        onDismissRequest = { selected = null },
    ) {
        val entry = selected
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (entry == null) {
                Spacer(Modifier.height(1.dp))
            } else {
                BasicComponent(
                    title = "导出到 Download",
                    summary = "/sdcard/Download/DSH-Go/",
                    onClick = {
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                Shell.mkdirs("/sdcard/Download/DSH-Go") &&
                                    Shell.exec(
                                        "cp ${Shell.quote(entry.fullPath)} /sdcard/Download/DSH-Go/ 2>/dev/null && echo 1 || echo 0",
                                    ).output.trim() == "1"
                            }
                            state.notify(if (ok) "已导出 ${entry.name}" else "导出失败")
                            selected = null
                        }
                    },
                )
                HorizontalDivider()
                BasicComponent(
                    title = "复制路径",
                    summary = entry.fullPath,
                    onClick = {
                        state.notify("路径：${entry.fullPath}")
                        selected = null
                    },
                )
                HorizontalDivider()
                BasicComponent(
                    title = "删除",
                    summary = "不可恢复",
                    onClick = {
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) { Shell.remove(entry.fullPath) }
                            state.notify(if (ok) "已删除 ${entry.name}" else "删除失败")
                            if (ok) state.load(state.path)
                            selected = null
                        }
                    },
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
