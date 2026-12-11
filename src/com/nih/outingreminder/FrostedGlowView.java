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
 * v1.7 · 酷安风格彩色光斑背景层（Liquid Glass 的“透出层”）。
 *
 * 不再是单色薄荷光晕：右上薄荷绿、左上淡紫、左下天空蓝、右下柔和薄荷，
 * 四团低透明度光斑，边缘柔和，随页面滚动仍在底层，玻璃卡片盖在上面时
 * 透出“彩色玻璃后背光”的感觉。API 31+ 用 RenderEffect 真实模糊；
 * API 30 及以下画低透明度纯色光晕降级，不崩、不卡。
 *
 * 注意：RenderEffect 只用来模糊这一层自身的光晕色块（静态内容，画一次即可），
 * 不对含文字的玻璃卡片本身做 setRenderEffect——那会把文字也模糊掉。
 * Bottom Sheet 弹窗另有窗口级真实背景模糊（FLAG_BLUR_BEHIND，见 MainActivity）。
 */
public class FrostedGlowView extends View {

    private final Paint paintBig = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintSmall = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintSky = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint paintViolet = new Paint(Paint.ANTI_ALIAS_FLAG);

    public FrostedGlowView(Context context) {
        super(context);
        init();
    }

    public FrostedGlowView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        paintBig.setColor(Color.parseColor("#2B2ED3A3"));   // 薄荷绿约 17%
        paintSmall.setColor(Color.parseColor("#142ED3A3")); // 薄荷绿约 8%
        paintSky.setColor(Color.parseColor("#2438BDF8"));   // 天空蓝约 14%
        paintViolet.setColor(Color.parseColor("#1F9A8CFF")); // 淡紫约 12%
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
        // 右上大光晕：薄荷绿
        c.drawOval(w * 0.55f, -h * 0.12f, w * 1.15f, h * 0.22f, paintBig);
        // 左上：淡紫
        c.drawOval(-w * 0.28f, -h * 0.06f, w * 0.28f, h * 0.16f, paintViolet);
        // 左下：天空蓝
        c.drawOval(-w * 0.25f, h * 0.62f, w * 0.30f, h * 0.95f, paintSky);
        // 右下：柔和薄荷
        c.drawOval(w * 0.68f, h * 0.78f, w * 1.12f, h * 1.02f, paintSmall);
    }
}
