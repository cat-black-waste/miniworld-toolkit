package dev.miniplay.toolkit.ui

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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.miniplay.toolkit.ToolkitState
import dev.miniplay.toolkit.core.MiniWorld
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.File
import top.yukonga.miuix.kmp.icon.extended.Folder
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun FilesScreen(state: ToolkitState) {
    val scope = rememberCoroutineScope()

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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${state.entries.size} 项 · " + if (state.busy) "读取中" else "点文件即可编辑",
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
                                    state.editing = entry
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}
