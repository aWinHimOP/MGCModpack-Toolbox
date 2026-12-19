package com.weihe.mgctoolbox;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/**
 * 圆角按钮背景 + 从左到右的冰蓝进度填充。
 * 用于云端直链下载按键：progress 0→1 时填充宽度随之增大。
 */
public final class ProgressBg extends Drawable {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float radius;
    private final int baseColor;
    private final int fillColor;
    private final int strokeColor;
    private final float strokeWidth;
    private final RectF rect = new RectF();
    private final RectF fillRect = new RectF();
    private final Path clip = new Path();
    private float progress;

    public ProgressBg(float radiusPx, int baseColor, int fillColor, int strokeColor, float strokeWidthPx) {
        this.radius = radiusPx;
        this.baseColor = baseColor;
        this.fillColor = fillColor;
        this.strokeColor = strokeColor;
        this.strokeWidth = strokeWidthPx;
    }

    public void setProgress(float p) {
        progress = Math.max(0f, Math.min(1f, p));
        invalidateSelf();
    }

    @Override
    public void draw(Canvas c) {
        rect.set(getBounds());
        float half = strokeWidth / 2f;
        rect.inset(half, half);
        if (rect.width() <= 0 || rect.height() <= 0) return;

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(baseColor);
        c.drawRoundRect(rect, radius, radius, paint);

        if (progress > 0f) {
            c.save();
            clip.reset();
            clip.addRoundRect(rect, radius, radius, Path.Direction.CW);
            c.clipPath(clip);
            fillRect.set(rect.left, rect.top, rect.left + rect.width() * progress, rect.bottom);
            paint.setColor(fillColor);
            c.drawRect(fillRect, paint);
            c.restore();
        }

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(strokeWidth);
        paint.setColor(strokeColor);
        c.drawRoundRect(rect, radius, radius, paint);
    }

    @Override
    public void setAlpha(int alpha) {
        paint.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(ColorFilter cf) {
        paint.setColorFilter(cf);
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
