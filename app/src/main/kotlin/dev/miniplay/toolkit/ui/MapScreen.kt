package dev.miniplay.toolkit.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import dev.miniplay.toolkit.ToolkitState
import dev.miniplay.toolkit.core.MapScanner
import dev.miniplay.toolkit.core.MiniWorld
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
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.ArrowRight
import top.yukonga.miuix.kmp.icon.extended.File
import top.yukonga.miuix.kmp.icon.extended.MapAlbum
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun MapScreen(state: ToolkitState) {
    val scope = rememberCoroutineScope()
    var maps by remember { mutableStateOf<List<MapScanner.MapFolder>>(emptyList()) }
    var scanning by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<MapScanner.MapFolder?>(null) }
    var info by remember { mutableStateOf<MapScanner.Info?>(null) }
    var files by remember { mutableStateOf<List<MiniWorld.Entry>>(emptyList()) }
    var loadingDetail by remember { mutableStateOf(false) }

    LaunchedEffect(state.path) {
        if (state.path.isEmpty()) return@LaunchedEffect
        scanning = true
        maps = withContext(Dispatchers.IO) { MapScanner.scan(state.path) }
        scanning = false
    }

    val current = selected
    if (current != null) {
        MapDetail(
            folder = current,
            info = info,
            files = files,
            loading = loadingDetail,
            onBack = {
                selected = null
                info = null
                files = emptyList()
            },
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
    ) {
        item { SmallTitle("存档扫描") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                BasicComponent(
                    title = if (scanning) "扫描中…" else "扫描地图目录",
                    summary = if (state.path.isEmpty()) {
                        "先在文件页选一个实例"
                    } else {
                        "查找 ${state.path}/w<地图id>"
                    },
                    onClick = {
                        scope.launch {
                            scanning = true
                            maps = withContext(Dispatchers.IO) { MapScanner.scan(state.path) }
                            scanning = false
                        }
                    },
                    endActions = {
                        Icon(
                            imageVector = MiuixIcons.Basic.ArrowRight,
                            contentDescription = null,
                        )
                    },
                )
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
        item { SmallTitle("地图 (${maps.size})") }

        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                if (maps.isEmpty()) {
                    BasicComponent(
                        title = if (scanning) "读取中" else "没有找到地图目录",
                        summary = "目录名形如 w78462127923331",
                    )
                } else {
                    maps.forEachIndexed { index, folder ->
                        if (index > 0) {
                            HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
                        }
                        MapRow(
                            folder = folder,
                            onClick = {
                                scope.launch {
                                    selected = folder
                                    loadingDetail = true
                                    val (parsed, listing) = withContext(Dispatchers.IO) {
                                        val main = MapScanner.largestR(folder)
                                        (main?.let { MapScanner.info(it) }) to
                                            MiniWorld.list(folder.path).take(24)
                                    }
                                    info = parsed
                                    files = listing
                                    loadingDetail = false
                                }
                            },
                        )
                    }
                }
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
        item { SmallTitle("格式参数") }
        item { FormatParameterCard() }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun MapDetail(
    folder: MapScanner.MapFolder,
    info: MapScanner.Info?,
    files: List<MiniWorld.Entry>,
    loading: Boolean,
    onBack: () -> Unit,
) {
    val currentInfo = info
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(text = "返回", onClick = onBack)
                Spacer(Modifier.weight(1f))
            }
        }

        item { SmallTitle(folder.name ?: "w${folder.id}") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = folder.path,
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Metric("总大小", MiniWorld.humanSize(folder.sizeBytes), Modifier.weight(1f))
                        Metric(".r 文件", folder.rCount.toString(), Modifier.weight(1f))
                        Metric("插件目录", if (folder.hasMods) "有" else "无", Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Metric("描述", if (!folder.name.isNullOrBlank()) "已解析" else "缺失", Modifier.weight(1f))
                        Metric("地图 ID", folder.id, Modifier.weight(1f))
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
        item { SmallTitle("主存档") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    if (loading) {
                        Text(text = "读取中…", style = MiuixTheme.textStyles.body2)
                    } else if (currentInfo == null) {
                        Text(
                            text = "没有可解析的 .r，或读取失败",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Metric("页数", currentInfo.pages.toString(), Modifier.weight(1f))
                            Metric("区块", currentInfo.chunkCount.toString(), Modifier.weight(1f))
                            Metric("记录", currentInfo.records.toString(), Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Metric("zstd", currentInfo.zstdRecords.toString(), Modifier.weight(1f))
                            Metric("引擎压缩", currentInfo.engineRecords.toString(), Modifier.weight(1f))
                            Metric("未知页", currentInfo.unknownPages.toString(), Modifier.weight(1f))
                        }
                        if (currentInfo.truncated) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "文件超过 4 MB，记录统计只覆盖头部片段。",
                                style = MiuixTheme.textStyles.footnote2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                }
            }
        }

        if (currentInfo != null) {
            item { Spacer(Modifier.height(12.dp)) }
            item { SmallTitle("区块分布") }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    ChunkGrid(currentInfo.chunkMask, Modifier.padding(16.dp))
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
        item { SmallTitle("文件构成 (${files.size})") }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                if (files.isEmpty()) {
                    BasicComponent(title = "空目录", summary = "没有可显示的条目")
                } else {
                    files.forEachIndexed { index, entry ->
                        if (index > 0) {
                            HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
                        }
                        BasicComponent(
                            title = entry.name,
                            summary = if (entry.dir) "目录" else MiniWorld.humanSize(entry.size),
                            startAction = {
                                Icon(
                                    imageVector = MiuixIcons.File,
                                    contentDescription = null,
                                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            },
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
        item { SmallTitle("参数语义") }
        item { FormatParameterCard() }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun Metric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            text = value,
            style = MiuixTheme.textStyles.title4,
            maxLines = 1,
        )
        Text(
            text = label,
            style = MiuixTheme.textStyles.footnote2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

@Composable
internal fun ChunkGrid(mask: BooleanArray, modifier: Modifier = Modifier) {
    val accent = MiuixTheme.colorScheme.primary
    val empty = MiuixTheme.colorScheme.outline.copy(alpha = 0.18f)
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f),
    ) {
        val cell = size.minDimension / 32f
        for (index in 0 until 1024) {
            val x = index % 32
            val y = index / 32
            drawRect(
                color = if (mask.getOrElse(index) { false }) accent else empty,
                topLeft = Offset(x * cell, y * cell),
                size = Size(cell - 1f, cell - 1f),
            )
        }
    }
}

@Composable
internal fun FormatParameterCard() {
    Card(modifier = Modifier.fillMaxWidth()) {
        ParamRow("目录命名", "data/w<地图id>，id 与存档里 worldid 一致")
        HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
        ParamRow("页大小", "4096 字节，文件长度是它的整数倍")
        HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
        ParamRow("第 0 页", "32×32 共 1024 个 u32 区块索引，非 0 表示该区块有存档")
        HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
        ParamRow("第 1 页", "第二元数据表，原始文档标注为用途待确认")
        HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
        ParamRow("记录头", "u32 payload_size + u32 flags")
        HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
        ParamRow("flags 高 4 位", "压缩类型：2 = 引擎自研，3 = zstd")
        HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
        ParamRow("flags 低 28 位", "解压后大小")
        HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
        ParamRow("记录长度", "300 ~ 200000 字节，按页对齐")
        HorizontalDivider(modifier = Modifier.padding(start = 16.dp))
        ParamRow("mods/", "地图插件库，list_manifest.json 记录启用顺序")
    }
}

@Composable
private fun ParamRow(title: String, summary: String) {
    BasicComponent(title = title, summary = summary)
}


@Composable
private fun MapRow(
    folder: MapScanner.MapFolder,
    onClick: () -> Unit,
) {
    var mask by remember(folder.path) { mutableStateOf<BooleanArray?>(null) }
    var cover by remember(folder.path) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(folder.path) {
        withContext(Dispatchers.IO) {
            cover = loadCoverBitmap(folder.coverPath)
            if (cover == null) {
                mask = MapScanner.quickMask(folder)
            }
        }
    }

    BasicComponent(
        title = folder.name ?: "w${folder.id}",
        summary = buildString {
            if (!folder.author.isNullOrBlank()) {
                append(folder.author)
                append(" · ")
            }
            if (!folder.version.isNullOrBlank()) {
                append("v")
                append(folder.version)
                append(" · ")
            }
            append(MiniWorld.humanSize(folder.sizeBytes))
            append(" · ")
            append(folder.rCount)
            append(" 个 .r")
            if (folder.hasMods) append(" · 插件")
        },
        startAction = {
            MapThumbnail(cover = cover, mask = mask)
        },
        onClick = onClick,
    )
}

@Composable
private fun MapThumbnail(cover: ImageBitmap?, mask: BooleanArray?) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(shape)
            .background(MiuixTheme.colorScheme.surfaceContainerHigh),
    ) {
        if (cover != null) {
            Image(
                bitmap = cover,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(44.dp)
                    .clip(shape),
            )
        } else if (mask != null) {
            MiniChunkGrid(mask, Modifier.size(44.dp))
        } else {
            Icon(
                imageVector = MiuixIcons.MapAlbum,
                contentDescription = null,
                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(22.dp),
            )
        }
    }
}

@Composable
private fun MiniChunkGrid(mask: BooleanArray, modifier: Modifier = Modifier) {
    val accent = MiuixTheme.colorScheme.primary
    val empty = MiuixTheme.colorScheme.outline.copy(alpha = 0.25f)
    Canvas(modifier = modifier) {
        val cell = size.minDimension / 32f
        for (index in 0 until 1024) {
            if (!mask.getOrElse(index) { false }) continue
            val x = index % 32
            val y = index / 32
            drawRect(
                color = accent,
                topLeft = Offset(x * cell, y * cell),
                size = Size(cell, cell),
            )
        }
        if (mask.count { it } == 0) {
            drawRect(color = empty, size = size)
        }
    }
}

private fun loadCoverBitmap(path: String?): ImageBitmap? {
    if (path.isNullOrBlank()) return null
    val bytes = Shell.readHead(path, 2 * 1024 * 1024) ?: return null
    return runCatching {
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    }.getOrNull()
}
