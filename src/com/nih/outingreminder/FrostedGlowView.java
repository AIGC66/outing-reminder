package com.nih.outingreminder;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.os.Build;
import android.util.AttributeSet;
import android.view.View;

/**
 * 薄荷光晕背景层（Liquid Glass 的“透出层”）。
 *
 * API 31+：用 RenderEffect.createBlurEffect 对薄荷绿光晕做真实模糊，
 * 再画出来——玻璃卡片盖在它上面时，能透出柔和的、被磨砂过的薄荷光影，
 * 这就是液态玻璃的层次来源。
 * API 30 及以下：没有 RenderEffect，画低透明度纯色光晕降级，
 * 玻璃效果改由半透明底 + 白色高光描边模拟，不崩、不卡。
 *
 * 注意：RenderEffect 只用来模糊这一层自身的光晕色块（静态内容，画一次即可），
 * 不对含文字的玻璃卡片本身做 setRenderEffect——那会把文字也模糊掉。
 * Bottom Sheet 弹窗另有窗口级真实背景模糊（FLAG_BLUR_BEHIND，见 MainActivity）。
 */
public class FrostedGlowView extends View {

    private final Paint paintBig = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintSmall = new Paint(Paint.ANTI_ALIAS_FLAG);

    public FrostedGlowView(Context context) {
        super(context);
        init();
    }

    public FrostedGlowView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        paintBig.setColor(Color.parseColor("#2678C9A5"));   // 薄荷绿 15%
        paintSmall.setColor(Color.parseColor("#1478C9A5")); // 薄荷绿 8%
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // API 31+：把光晕画进 RenderNode，再整体模糊后贴出
            RenderNode node = new RenderNode("frosted-glow");
            node.setPosition(0, 0, w, h);
            Canvas c = node.beginRecording();
            drawGlows(c, w, h);
            node.endRecording();
            node.setRenderEffect(RenderEffect.createBlurEffect(
                    28f, 28f, Shader.TileMode.CLAMP));
            canvas.drawRenderNode(node);
        } else {
            drawGlows(canvas, w, h);
        }
    }

    private void drawGlows(Canvas c, int w, int h) {
        // 右上大光晕
        c.drawOval(w * 0.55f, -h * 0.12f, w * 1.15f, h * 0.22f, paintBig);
        // 左中小的光晕
        c.drawOval(-w * 0.25f, h * 0.38f, w * 0.25f, h * 0.62f, paintSmall);
    }
}
