package com.nih.outingreminder;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;

/**
 * 今日出门准备 · 圆形进度环。
 * 底环 + 薄荷绿/深绿进度弧（圆角端点），进度变化时 ValueAnimator 平滑过渡约 450ms。
 * 全部带齐时由调用方换成白色弧 + 深绿底环（setColors）。
 */
public class RingProgressView extends View {

    private float progress = 0f; // 0-100，当前动画值
    private int trackColor = Color.parseColor("#DCE8E1");
    private int arcColor = Color.parseColor("#287D5A");
    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private ValueAnimator animator;

    public RingProgressView(Context context) {
        super(context);
        init();
    }

    public RingProgressView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        float stroke = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 10,
                getResources().getDisplayMetrics());
        trackPaint.setStyle(Paint.Style.STROKE);
        trackPaint.setStrokeWidth(stroke);
        trackPaint.setStrokeCap(Paint.Cap.ROUND);
        arcPaint.setStyle(Paint.Style.STROKE);
        arcPaint.setStrokeWidth(stroke);
        arcPaint.setStrokeCap(Paint.Cap.ROUND);
        applyColors();
    }

    private void applyColors() {
        trackPaint.setColor(trackColor);
        arcPaint.setColor(arcColor);
    }

    public void setColors(int track, int arc) {
        trackColor = track;
        arcColor = arc;
        applyColors();
        invalidate();
    }

    /** 平滑过渡到目标进度（0-100） */
    public void setProgressAnimated(int target) {
        float t = Math.max(0, Math.min(100, target));
        if (animator != null) animator.cancel();
        animator = ValueAnimator.ofFloat(progress, t);
        animator.setDuration(450);
        animator.addUpdateListener(animation -> {
            progress = (float) animation.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    /** 不带动画的直接设置（首帧） */
    public void setProgressImmediate(int target) {
        if (animator != null) animator.cancel();
        progress = Math.max(0, Math.min(100, target));
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float stroke = trackPaint.getStrokeWidth();
        float pad = stroke / 2f + 2f;
        oval.set(pad, pad, getWidth() - pad, getHeight() - pad);
        canvas.drawArc(oval, -90, 360, false, trackPaint);
        if (progress > 0.5f) {
            canvas.drawArc(oval, -90, progress * 3.6f, false, arcPaint);
        }
    }
}
