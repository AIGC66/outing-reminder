package com.nih.outingreminder

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle

/**
 * v2.0 · Kyant Backdrop 原库玻璃组件。
 *
 * 全部照抄 Kyant0/AndroidLiquidGlass 官方示例（app/.../catalog/components/）的
 * 参数与链路，不自己瞎调“差不多”的：
 * - LiquidButton（FAB）：vibrancy + blur(2dp) + lens(12dp, 24dp)，Capsule 形，
 *   onDrawSurface 用 tint 的 Hue 混合 + 半透明覆盖（示例原样）。
 * - LiquidBottomTabs（底导航）：vibrancy + blur(8dp) + lens(24dp, 24dp)，Capsule 形，
 *   onDrawSurface 画 containerColor（白 40%）；选中 pill 用
 *   rememberCombinedBackdrop + lens(10dp, 14dp, chromaticAberration = true)
 *   + Highlight.Default + Shadow + InnerShadow（示例原样）。
 * - LiquidToggle（开关）：track 用 layerBackdrop + drawBehind 插值上色，
 *   knob 用 rememberCombinedBackdrop + drawBackdrop + lens（示例原样思路，
 *   拖拽改为点按 + animateFloatAsState 动画，功能等价）。
 * - 卡片/弹窗：vibrancy + blur(8dp) + lens(16dp, 32dp)，RoundedRectangle(28dp)
 *   ——照抄 ScrollContainerContent 的卡片参数。
 *
 * 关键结构（照抄 BackdropDemoScaffold）：背景层（光斑 + 清单内容）挂
 * Modifier.layerBackdrop(backdrop)，玻璃层用 Modifier.drawBackdrop(backdrop, …)
 * 去采样/折射它。玻璃不是“半透明 + 模糊”的假玻璃，是真 Backdrop 采样 +
 * AGSL 圆角折射（API 33+ 才有 RuntimeShader；低版本库内自动只剩 blur）。
 */

/** v1.7 四色光斑底：放在 Backdrop 内容层里，让玻璃真正去采样/折射它。 */
@Composable
fun GlowBackground(modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        drawRect(AppColors.Bg)
        val w = size.width
        val h = size.height
        // 右上薄荷绿约 17%、左上淡紫约 12%、左下天空蓝约 14%、右下柔和薄荷约 8%
        drawCircle(Color(0xFF2ED3A3).copy(alpha = 0.17f), radius = w * 0.55f, center = Offset(w * 0.95f, -h * 0.05f))
        drawCircle(Color(0xFF9A8CFF).copy(alpha = 0.12f), radius = w * 0.45f, center = Offset(w * 0.05f, h * 0.08f))
        drawCircle(Color(0xFF38BDF8).copy(alpha = 0.14f), radius = w * 0.50f, center = Offset(w * 0.10f, h * 0.95f))
        drawCircle(Color(0xFF2ED3A3).copy(alpha = 0.08f), radius = w * 0.40f, center = Offset(w * 0.90f, h * 0.85f))
    }
}

/**
 * 安全模糊：RenderEffect 的模糊半径在部分实现/文档里上限是 25px；
 * 小米 11 这种 2K 高分屏（密度约 3.2）上 8dp ≈ 25.7px 会超限，超了直接闪退。
 * 钳到 25px，视觉上和 8dp 几乎没区别。
 */
private fun BackdropEffectScope.safeBlur(radiusDp: Float) {
    blur(minOf(radiusDp.dp.toPx(), 25f))
}

/** 通用玻璃卡：RoundedRectangle(28dp)，vibrancy + blur(8dp) + lens(16dp, 32dp)。 */
@Composable
fun LiquidGlassCard(
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 28.dp,
    surfaceColor: Color = AppColors.GlassCard,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier
            .drawBackdrop(
                backdrop = backdrop,
                shape = { RoundedRectangle(cornerRadius) },
                effects = {
                    vibrancy()
                    safeBlur(8f)
                    lens(16f.dp.toPx(), 32f.dp.toPx())
                },
                onDrawSurface = { drawRect(surfaceColor) }
            ),
        content = content
    )
}

/**
 * 圆形加号 FAB：照抄 LiquidButton。
 * Capsule 形（56dp 圆 = 胶囊），vibrancy + blur(2dp) + lens(12dp, 24dp)，
 * tint 用 Hue 混合 + 0.55 透明覆盖，内容（白色 +）画在玻璃之上。
 */
@Composable
fun LiquidFab(
    backdrop: Backdrop,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = AppColors.Mint,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier
            .size(56.dp)
            .drawBackdrop(
                backdrop = backdrop,
                shape = { Capsule() },
                effects = {
                    vibrancy()
                    safeBlur(2f)
                    lens(12f.dp.toPx(), 24f.dp.toPx())
                },
                onDrawSurface = {
                    drawRect(tint, blendMode = androidx.compose.ui.graphics.BlendMode.Hue)
                    drawRect(tint.copy(alpha = 0.55f))
                }
            )
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center,
        content = content
    )
}

/**
 * 底导航玻璃条：照抄 LiquidBottomTabs 的外层。
 * Capsule 形，vibrancy + blur(8dp) + lens(24dp, 24dp)，表面白 40%。
 */
@Composable
fun LiquidNavBar(
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier
            .height(72.dp)
            .drawBackdrop(
                backdrop = backdrop,
                shape = { Capsule() },
                effects = {
                    vibrancy()
                    safeBlur(8f)
                    lens(24f.dp.toPx(), 24f.dp.toPx())
                },
                onDrawSurface = { drawRect(Color(0xFFFAFAFA).copy(alpha = 0.4f)) }
            ),
        content = content
    )
}

/**
 * 选中态 pill：照抄 LiquidBottomTabs 里那个会跟着选中项滑动的 pill。
 * 用 rememberCombinedBackdrop(backdrop, tabsBackdrop) + lens(10dp, 14dp,
 * chromaticAberration = true) + Highlight.Default + Shadow + InnerShadow。
 */
@Composable
fun LiquidSelectedPill(
    backdrop: Backdrop,
    tabsBackdrop: LayerBackdrop,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier
            .drawBackdrop(
                backdrop = rememberCombinedBackdrop(backdrop, tabsBackdrop),
                shape = { Capsule() },
                effects = {
                    vibrancy()
                    safeBlur(8f)
                    lens(10f.dp.toPx(), 14f.dp.toPx(), chromaticAberration = true)
                },
                highlight = { Highlight.Default },
                shadow = { Shadow(alpha = 1f) },
                innerShadow = { InnerShadow.Default },
                onDrawSurface = {
                    drawRect(
                        Brush.linearGradient(
                            listOf(
                                AppColors.Mint.copy(alpha = 0.55f),
                                AppColors.Sky.copy(alpha = 0.55f)
                            )
                        )
                    )
                }
            ),
        contentAlignment = Alignment.Center,
        content = content
    )
}

/**
 * 开关：照抄 LiquidToggle 的结构（track 层 + knob 层），拖拽改为点按切换。
 * track：layerBackdrop(trackBackdrop) + drawBehind 按 fraction 在灰色与
 * 渐变绿之间插值；knob：rememberCombinedBackdrop + drawBackdrop，
 * lens(10dp, 14dp, chromaticAberration = true)，白色玻璃 knob。
 */
@Composable
fun LiquidToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    backdrop: Backdrop,
    modifier: Modifier = Modifier
) {
    val fraction by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = tween(250),
        label = "toggle"
    )
    val trackBackdrop = rememberLayerBackdrop()
    val trackColor = Color(0xFF787878).copy(alpha = 0.2f)
    val accent = Brush.linearGradient(listOf(AppColors.Mint, AppColors.Sky))
    Box(
        modifier
            .width(64.dp)
            .height(32.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { onCheckedChange(!checked) }
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            Modifier
                .layerBackdrop(trackBackdrop)
                .clip(Capsule())
                .drawBehind {
                    drawRect(lerp(trackColor, Color(0xFF34C759), fraction))
                    if (fraction > 0f) {
                        drawRect(
                            brush = accent,
                            alpha = fraction
                        )
                    }
                }
                .size(64.dp, 28.dp)
        )
        Box(
            Modifier
                .graphicsLayer {
                    translationX = (2f + 32f * fraction).dp.toPx()
                }
                .drawBackdrop(
                    backdrop = rememberCombinedBackdrop(backdrop, trackBackdrop),
                    shape = { Capsule() },
                    effects = {
                        vibrancy()
                        safeBlur(2f)
                        lens(10f.dp.toPx(), 14f.dp.toPx(), chromaticAberration = true)
                    },
                    highlight = { Highlight.Default },
                    onDrawSurface = { drawRect(Color.White.copy(alpha = 0.85f)) }
                )
                .size(28.dp, 28.dp)
        )
    }
}

/** 圆形进度环：薄荷绿→天空蓝渐变弧 + 浅色底弧，450ms 平滑过渡。 */
@Composable
fun ProgressRing(
    percent: Int,
    modifier: Modifier = Modifier,
    done: Boolean = false,
    size: Dp = 92.dp,
    stroke: Dp = 9.dp
) {
    val animated by animateFloatAsState(
        targetValue = percent / 100f,
        animationSpec = tween(450),
        label = "ring"
    )
    Canvas(modifier.size(size)) {
        val strokePx = stroke.toPx()
        drawArc(
            color = if (done) Color(0xFF1E7A70) else Color(0xFFDCE9F5),
            startAngle = -90f,
            sweepAngle = 360f,
            useCenter = false,
            style = Stroke(width = strokePx)
        )
        if (animated > 0f) {
            drawArc(
                brush = Brush.linearGradient(
                    listOf(AppColors.Mint, AppColors.Sky),
                    start = Offset(0f, size.toPx()),
                    end = Offset(size.toPx(), 0f)
                ),
                startAngle = -90f,
                sweepAngle = 360f * animated,
                useCenter = false,
                style = Stroke(width = strokePx)
            )
        }
    }
}
