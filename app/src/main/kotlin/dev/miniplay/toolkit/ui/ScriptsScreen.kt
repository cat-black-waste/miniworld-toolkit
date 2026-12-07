package dev.miniplay.toolkit.ui

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.miniplay.toolkit.ToolkitState
import dev.miniplay.toolkit.core.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.File
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun ScriptsScreen(state: ToolkitState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scripts = remember(context) {
        context.assets.list("scripts")
            ?.filter { it.endsWith(".lua") }
            ?.sorted()
            .orEmpty()
    }
    val fieldState = rememberTextFieldState(state.scriptSubDir)

    LaunchedEffect(Unit) {
        snapshotFlow { fieldState.text.toString() }.collect { state.scriptSubDir = it }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp),
    ) {
        SmallTitle("投放目标")
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = state.targetDirForScripts().ifEmpty { "未选择实例" },
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Spacer(Modifier.height(10.dp))
                TextField(
                    state = fieldState,
                    label = "子目录（可空）",
                    useLabelAsPlaceholder = true,
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        SmallTitle("内置脚本 (${scripts.size})")
        Card(modifier = Modifier.fillMaxWidth()) {
            if (scripts.isEmpty()) {
                BasicComponent(title = "assets 为空", summary = "没有找到内置脚本")
            } else {
                scripts.forEachIndexed { index, name ->
                    if (index > 0) {
                        HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
                    }
                    BasicComponent(
                        title = name,
                        summary = "点击投放",
                        startAction = {
                            Icon(
                                imageVector = MiuixIcons.File,
                                contentDescription = null,
                                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        },
                        onClick = { scope.launch { deploy(context, state, name) } },
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "脚本来自本机 escape 研究目录，投放后出现在游戏数据目录。刷新文件页即可看到。",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

private suspend fun deploy(context: Context, state: ToolkitState, name: String) {
    val dir = state.targetDirForScripts()
    if (dir.isEmpty()) {
        state.notify("先选择一个实例")
        return
    }
    val ok = withContext(Dispatchers.IO) {
        Shell.mkdirs(dir) && runCatching {
            val bytes = context.assets.open("scripts/$name").readBytes()
            Shell.writeFile("$dir/$name", bytes)
        }.getOrDefault(false)
    }
    state.notify(if (ok) "已投放 $name" else "投放失败：$name")
    if (ok) state.load(dir)
}
