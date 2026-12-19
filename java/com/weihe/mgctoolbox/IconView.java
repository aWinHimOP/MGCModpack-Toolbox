package com.weihe.mgctoolbox;

import android.content.Context;
import android.graphics.Canvas;
import android.view.View;

/**
 * 一个只画图标的小 View。
 *
 * 为什么不直接给 TextView 设个 drawableLeft：图标要单独上色、单独加底、单独缩放，
 * 塞进 TextView 里就得跟文字的 padding/gravity 互相迁就，反而更绕。
 *
 * 背景（圆形/圆角渐变块）由调用方用 setBackground 给，这里只负责画图形 ——
 * 这样"选中态换渐变、未选中换淡底"还是原来那套代码，不用动。
 */
public final class IconView extends View {

    private int kind;
    private int color = 0xFFFFFFFF;
    private boolean filled = false;
    /** 图形占视图边长的比例。留白多一点显得精致，贴边会显得糙。 */
    private float boxRatio = 0.58f;

    public IconView(Context c, int kind, int color) {
        super(c);
        this.kind = kind;
        this.color = color;
    }

    public void setKind(int k) {
        if (kind != k) { kind = k; invalidate(); }
    }

    public void setIconColor(int c) {
        if (color != c) { color = c; invalidate(); }
    }

    public int iconColor() { return color; }

    public void setFilled(boolean f) {
        if (filled != f) { filled = f; invalidate(); }
    }

    /** 0.5 = 图形正好撑满短边；默认 0.58 是留一圈呼吸空间。 */
    public void setBoxRatio(float r) {
        boxRatio = r;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;
        float size = Math.min(w, h) * boxRatio;
        Icons.draw(c, kind, w / 2f, h / 2f, size, color, filled);
    }
}
