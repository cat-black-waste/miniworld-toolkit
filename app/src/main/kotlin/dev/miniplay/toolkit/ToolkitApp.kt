package dev.miniplay.toolkit

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import dev.miniplay.toolkit.core.BackendKind
import dev.miniplay.toolkit.core.ShizukuBridge
import dev.miniplay.toolkit.ui.EditorScreen
import dev.miniplay.toolkit.ui.FilesScreen
import dev.miniplay.toolkit.ui.HomeScreen
import dev.miniplay.toolkit.ui.MapScreen
import dev.miniplay.toolkit.ui.ScriptsScreen
import dev.miniplay.toolkit.ui.SettingsScreen
import dev.miniplay.toolkit.ui.liquid
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.File
import top.yukonga.miuix.kmp.icon.extended.Folder
import top.yukonga.miuix.kmp.icon.extended.MapAlbum
import top.yukonga.miuix.kmp.icon.extended.Home
import top.yukonga.miuix.kmp.icon.extended.Settings
import top.yukonga.miuix.kmp.theme.MiuixTheme

private data class Tab(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

private val tabs = listOf(
    Tab("状态", MiuixIcons.Home),
    Tab("文件", MiuixIcons.Folder),
    Tab("地图", MiuixIcons.MapAlbum),
    Tab("脚本", MiuixIcons.File),
    Tab("设置", MiuixIcons.Settings),
)

@Composable
fun ToolkitApp(onRequestShizuku: () -> Unit) {
    val state = remember { ToolkitState() }
    val scope = rememberCoroutineScope()
    val backdrop = rememberLayerBackdrop()

    var tab by rememberSaveable { mutableIntStateOf(0) }
    var prefer by rememberSaveable { mutableStateOf(BackendKind.NONE.name) }
    var shizukuTick by remember { mutableIntStateOf(0) }

    val transition = rememberInfiniteTransition(label = "aurora")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(18_000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "phase",
    )

    LaunchedEffect(Unit) {
        state.detect(BackendKind.valueOf(prefer))
    }

    LaunchedEffect(Unit) {
        ShizukuBridge.init { shizukuTick++ }
    }

    val toast = state.toast
    LaunchedEffect(toast) {
        if (toast != null) {
            delay(2400)
            state.toast = null
        }
    }

    val editing = state.editing
    if (editing != null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MiuixTheme.colorScheme.background),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
            ) {
                EditorScreen(
                    state = state,
                    entry = editing,
                    onClose = { state.editing = null },
                )
            }
        }
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AuroraBackground(Modifier.fillMaxSize(), phase)

        // 录制层：玻璃采样这一层
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(backdrop),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(top = 84.dp, bottom = 108.dp),
            ) {
                TabContent(
                    tab = tab,
                    state = state,
                    shizukuTick = shizukuTick,
                    prefer = BackendKind.valueOf(prefer),
                    onPreferChange = { kind ->
                        prefer = kind.name
                        scope.launch { state.detect(kind) }
                    },
                    onRequestShizuku = onRequestShizuku,
                    onOpenFiles = { tab = 1 },
                )
            }
        }

        // 玻璃层：与录制层兄弟
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 16.dp),
        ) {
            Spacer(Modifier.height(10.dp))
            LiquidTopBar(state, backdrop)
            Spacer(Modifier.weight(1f))
            LiquidNavBar(
                selected = tab,
                backdrop = backdrop,
                onSelect = { tab = it },
            )
            Spacer(
                Modifier
                    .navigationBarsPadding()
                    .height(10.dp),
            )
        }

        if (toast != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 150.dp),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Text(
                    text = toast,
                    modifier = Modifier
                        .liquid(
                            backdrop = backdrop,
                            shape = RoundedCornerShape(22.dp),
                            blurRadius = 10.dp,
                            tint = MiuixTheme.colorScheme.surface.copy(alpha = 0.10f),
                        )
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    style = MiuixTheme.textStyles.footnote1,
                )
            }
        }
    }
}

@Composable
private fun AuroraBackground(modifier: Modifier, phase: Float) {
    val colors = MiuixTheme.colorScheme
    Box(
        modifier = modifier
            .background(colors.background)
            .drawBehind {
                val base = size.minDimension
                drawCircle(
                    color = colors.primary.copy(alpha = 0.20f),
                    radius = base * 0.62f,
                    center = Offset(size.width * (0.12f + 0.12f * phase), size.height * 0.10f),
                )
                drawCircle(
                    color = colors.primaryContainer.copy(alpha = 0.26f),
                    radius = base * 0.52f,
                    center = Offset(size.width * (0.92f - 0.10f * phase), size.height * 0.36f),
                )
                drawCircle(
                    color = colors.tertiaryContainer.copy(alpha = 0.30f),
                    radius = base * 0.58f,
                    center = Offset(size.width * (0.18f + 0.08f * phase), size.height * 0.88f),
                )
            },
    )
}

@Composable
private fun LiquidTopBar(state: ToolkitState, backdrop: Backdrop) {
    val colors = MiuixTheme.colorScheme
    val statusColor = when (state.backend) {
        BackendKind.ROOT -> Color(0xFF36D167)
        BackendKind.SHIZUKU -> Color(0xFF4C9AFF)
        BackendKind.NONE -> colors.error
    }
    val statusText = when (state.backend) {
        BackendKind.ROOT -> "Root 已授权"
        BackendKind.SHIZUKU -> "Shizuku 已授权"
        BackendKind.NONE -> if (state.detecting) "检测中" else "未授权"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .liquid(
                backdrop = backdrop,
                shape = RoundedCornerShape(26.dp),
                blurRadius = 12.dp,
                refraction = 16.dp,
                tint = colors.surface.copy(alpha = 0.06f),
            )
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(statusColor),
        )
        Spacer(Modifier.width(10.dp))
        Column {
            Text(
                text = "MiniPlay Toolkit",
                style = MiuixTheme.textStyles.title4,
            )
            Text(
                text = statusText,
                style = MiuixTheme.textStyles.footnote2,
                color = colors.onSurfaceVariantSummary,
            )
        }
        Spacer(Modifier.weight(1f))
        Text(
            text = "v1.0",
            style = MiuixTheme.textStyles.footnote1,
            color = colors.onSurfaceVariantSummary,
        )
    }
}

@Composable
private fun LiquidNavBar(
    selected: Int,
    backdrop: Backdrop,
    onSelect: (Int) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .liquid(
                backdrop = backdrop,
                shape = RoundedCornerShape(32.dp),
                blurRadius = 14.dp,
                refraction = 18.dp,
                tint = colors.surface.copy(alpha = 0.05f),
            )
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEachIndexed { index, item ->
            NavItem(
                tab = item,
                selected = index == selected,
                onClick = { onSelect(index) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun NavItem(
    tab: Tab,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MiuixTheme.colorScheme
    val tint = if (selected) colors.primary else colors.onSurfaceVariantSummary
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(if (selected) colors.primary.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = tab.icon,
            contentDescription = tab.label,
            tint = tint,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = tab.label,
            style = MiuixTheme.textStyles.footnote2,
            color = tint,
        )
    }
}

@Composable
private fun TabContent(
    tab: Int,
    state: ToolkitState,
    shizukuTick: Int,
    prefer: BackendKind,
    onPreferChange: (BackendKind) -> Unit,
    onRequestShizuku: () -> Unit,
    onOpenFiles: () -> Unit,
) {
    val fade = remember { Animatable(1f) }
    var renderedTab by remember { mutableIntStateOf(tab) }

    LaunchedEffect(tab) {
        if (tab != renderedTab) {
            renderedTab = tab
            fade.snapTo(0f)
            fade.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = 380f))
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = fade.value
                translationY = (1f - fade.value) * 28.dp.toPx()
            },
    ) {
        when (tab) {
            0 -> HomeScreen(
                state = state,
                shizukuTick = shizukuTick,
                onRequestShizuku = onRequestShizuku,
                onOpenFiles = onOpenFiles,
            )

            1 -> FilesScreen(state = state)
            2 -> MapScreen(state = state)
            3 -> ScriptsScreen(state = state)
            else -> SettingsScreen(
                state = state,
                prefer = prefer,
                onPreferChange = onPreferChange,
                onRequestShizuku = onRequestShizuku,
            )
        }
    }
}
