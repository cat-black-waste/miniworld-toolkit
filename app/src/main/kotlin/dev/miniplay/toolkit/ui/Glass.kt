package dev.miniplay.toolkit.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.shapes.Capsule

/**
 * 真实液体玻璃：采样 [backdrop] 录制层，做 vibrancy + blur + 折射（lens）。
 * 走 Kyant0/AndroidLiquidGlass 的 drawBackdrop 管线，不是半透明色块模拟。
 */
@Composable
fun Modifier.liquid(
    backdrop: Backdrop,
    shape: Shape = Capsule(),
    blurRadius: Dp = 10.dp,
    refraction: Dp = 14.dp,
    tint: Color = Color.Unspecified,
): Modifier {
    val density = LocalDensity.current
    val blurPx = with(density) { blurRadius.toPx() }
    val refractionPx = with(density) { refraction.toPx() }
    return this.drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            vibrancy()
            blur(blurPx)
            lens(refractionPx, refractionPx * 2f)
        },
        onDrawSurface = if (tint.isSpecified) {
            {
                drawRect(color = tint)
            }
        } else {
            null
        },
    )
}
