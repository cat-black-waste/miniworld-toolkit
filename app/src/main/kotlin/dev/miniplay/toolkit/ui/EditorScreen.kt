package dev.miniplay.toolkit.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.miniplay.toolkit.ToolkitState
import dev.miniplay.toolkit.core.FileEditor
import dev.miniplay.toolkit.core.MiniWorld
import dev.miniplay.toolkit.core.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun EditorScreen(
    state: ToolkitState,
    entry: MiniWorld.Entry,
    onClose: () -> Unit,
) {
    var doc by remember { mutableStateOf<FileEditor.Doc?>(null) }
    var loading by remember { mutableStateOf(true) }
    var reloadKey by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(entry.fullPath, reloadKey) {
        loading = true
        doc = withContext(Dispatchers.IO) { FileEditor.open(entry.fullPath) }
        loading = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            TextButton(text = "返回", onClick = onClose)
            TextButton(
                text = "导出",
                onClick = {
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            Shell.mkdirs("/sdcard/Download/DSH-Go") &&
                                Shell.exec(
                                    "cp ${Shell.quote(entry.fullPath)} /sdcard/Download/DSH-Go/ 2>/dev/null && echo 1 || echo 0",
                                ).output.trim() == "1"
                        }
                        state.notify(if (ok) "已导出到 Download/DSH-Go" else "导出失败")
                    }
                },
            )
            TextButton(
                text = "删除",
                onClick = {
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) { Shell.remove(entry.fullPath) }
                        state.notify(if (ok) "已删除 ${entry.name}" else "删除失败")
                        if (ok) onClose()
                    }
                },
            )
            Spacer(Modifier.weight(1f))
            TextButton(text = "重新读取", onClick = { reloadKey++ })
        }

        Text(
            text = entry.name,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            style = MiuixTheme.textStyles.title4,
        )

        val current = doc
        if (loading) {
            Text(
                text = "读取中…",
                modifier = Modifier.padding(16.dp),
                style = MiuixTheme.textStyles.body2,
            )
        } else if (current == null) {
            Text(
                text = "读取失败：没有权限或文件不存在",
                modifier = Modifier.padding(16.dp),
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.error,
            )
        } else {
            Text(
                text = "${FileEditor.humanKind(current.kind)} · ${MiniWorld.humanSize(current.size)}" +
                    if (current.truncated) " · 已截断" else "",
                modifier = Modifier.padding(horizontal = 16.dp),
                style = MiuixTheme.textStyles.footnote2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(8.dp))
            if (current.kind == FileEditor.Kind.BINARY) {
                Text(
                    text = "二进制文件，暂不支持在线编辑。",
                    modifier = Modifier.padding(16.dp),
                    style = MiuixTheme.textStyles.body2,
                )
            } else {
                key(reloadKey) {
                    EditorBody(doc = current, state = state, onClose = onClose)
                }
            }
        }
    }
}

@Composable
private fun EditorBody(
    doc: FileEditor.Doc,
    state: ToolkitState,
    onClose: () -> Unit,
) {
    var sourceMode by remember { mutableStateOf(true) }
    val field = rememberTextFieldState(doc.text)
    val scope = rememberCoroutineScope()

    val text = field.text.toString()
    val line = remember(text, field.selection.start) {
        FileEditor.lineAt(text, field.selection.start)
    }
    val suggestions = remember(line?.key, line?.value) {
        FileEditor.suggestFor(line?.key, line?.value)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TextButton(text = "源码", onClick = { sourceMode = true })
            TextButton(text = "表单", onClick = { sourceMode = false })
            Spacer(Modifier.weight(1f))
            TextButton(
                text = "保存",
                onClick = {
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) { FileEditor.save(doc, field.text.toString()) }
                        state.notify(if (ok) "已保存（原文件备份为 .bak）" else "保存失败，已回滚")
                    }
                },
            )
        }

        if (sourceMode) {
            TextField(
                state = field,
                label = doc.name,
                useLabelAsPlaceholder = false,
                lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 8, maxHeightInLines = 24),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 12.dp),
            )

            val info = line
            if (suggestions.isNotEmpty() && info != null && info.key.isNotEmpty()) {
                SmallTitle("${info.key} 可选值")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    suggestions.take(4).forEach { value ->
                        TextButton(
                            text = value,
                            onClick = {
                                val indent = text.substring(info.start, info.end)
                                    .takeWhile { it == ' ' || it == '\t' }
                                field.edit {
                                    replace(
                                        info.start,
                                        info.end,
                                        "$indent\"${info.key}\": $value",
                                    )
                                }
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        } else {
            JsonForm(
                text = text,
                onTextChange = { updated ->
                    field.edit {
                        replace(0, length, updated)
                    }
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun JsonForm(
    text: String,
    onTextChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val json = remember(text) { runCatching { JSONObject(text) }.getOrNull() }
    if (json == null) {
        Text(
            text = "当前内容不是合法 JSON，切到源码模式编辑。",
            modifier = Modifier.padding(16.dp),
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        return
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp),
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            val keys = json.keys().asSequence().toList()
            keys.forEachIndexed { index, key ->
                if (index > 0) HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
                val value = json.opt(key)
                when (value) {
                    is Boolean -> BasicComponent(
                        title = key,
                        summary = value.toString(),
                        endActions = {
                            Switch(
                                checked = value,
                                onCheckedChange = { next ->
                                    json.put(key, next)
                                    onTextChange(json.toString(2))
                                },
                            )
                        },
                    )

                    is Number -> BasicComponent(
                        title = key,
                        summary = value.toString(),
                        onClick = {
                            json.put(key, value.toDouble() + 1)
                            onTextChange(json.toString(2))
                        },
                    )

                    is String -> BasicComponent(title = key, summary = value)
                    null -> BasicComponent(title = key, summary = "null")
                    else -> BasicComponent(title = key, summary = "嵌套结构，用源码模式编辑")
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
