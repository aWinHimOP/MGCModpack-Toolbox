package com.weihe.mgctoolbox;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * 新界面的基础件（2026-12-19 改版）。
 *
 * 视觉参考 KernelSU 那套浅色卡片：
 *   · 浅灰页面底 + 白色大圆角卡片（无描边，轻投影）
 *   · 列表行 = 左侧矢量图标 + 加粗标题 + 灰色说明，可点的行带右箭头
 *   · 状态卡 = 浅绿底 + 大号粗标题 + 右侧大对勾圆
 *   · 强调色统一用绿色（开 / 选中 / 主按钮）
 *
 * 和旧的 Ui.java 完全独立：旧 Ui 还被 StreamPage 等未启用的类引用，保留不动。
 */
public final class CardUi {

    // ── 调色板 ────────────────────────────────────────────────
    public static final int BG         = 0xFFF4F5F7;
    public static final int CARD       = 0xFFFFFFFF;
    public static final int TEXT       = 0xFF101418;
    public static final int SUB        = 0xFF6B7280;
    public static final int FAINT      = 0xFF9AA1AB;
    public static final int LINE       = 0xFFECEEF2;
    public static final int ICON       = 0xFF242A36;
    public static final int NAV_OFF    = 0xFF8A919C;
    /** 主题强调色：冰蓝（只有「工作中」状态卡保留绿色）。 */
    public static final int ACCENT     = 0xFF118CC6;
    public static final int ACCENT_SOFT = 0xFFDDF2FB;
    public static final int ACCENT_LINE = 0xFFA6D9EF;
    public static final int WARN       = 0xFFB45309;
    public static final int BAD        = 0xFFC53030;
    public static final int SOFT       = 0xFFF2F4F6;

    private CardUi() { }

    public static int dp(Context c, float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                c.getResources().getDisplayMetrics());
    }

    // ── 形状 ──────────────────────────────────────────────────

    public static GradientDrawable round(Context c, int color, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, radiusDp));
        return d;
    }

    public static GradientDrawable roundStroke(Context c, int color, int stroke, float radiusDp) {
        GradientDrawable d = round(c, color, radiusDp);
        d.setStroke(Math.max(1, dp(c, 1)), stroke);
        return d;
    }

    /**
     * 按下反馈：薄荷…不对，冰蓝色的水波纹，带圆角蒙版。
     *
     * 不能用系统主题的 selectableItemBackground —— 那套水波纹取的是主题 accent（这台机器上
     * 是紫色）、形状是直角矩形，点在底部工具栏的格子上就是一个紫色方块（2026-12-19 用户反馈）。
     * radiusDp > 0 时用圆角矩形当蒙版（工具栏格子给 18dp，正好贴合格子轮廓）。
     */
    public static Drawable tapBg(Context c, float radiusDp) {
        GradientDrawable mask = new GradientDrawable();
        mask.setShape(GradientDrawable.RECTANGLE);
        mask.setColor(0xFFFFFFFF);
        mask.setCornerRadius(radiusDp > 0 ? dp(c, radiusDp) : 0f);
        return new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x38118CC6), null, mask);
    }

    /** 应用自己的图标（关于页用）。拿不到返回 null。 */
    public static Drawable appIcon(Context c) {
        try {
            return c.getPackageManager().getApplicationIcon(c.getPackageName());
        } catch (Throwable t) {
            return null;
        }
    }

    // ── 文字 ──────────────────────────────────────────────────

    public static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(sp);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    public static TextView mono(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(sp);
        t.setTypeface(Typeface.MONOSPACE, bold ? Typeface.BOLD : Typeface.NORMAL);
        return t;
    }

    /** 页面大标题（主页 / 设置等）。 */
    public static TextView pageTitle(Context c, String s) {
        TextView t = text(c, s, 28, TEXT, true);
        t.setPadding(dp(c, 4), 0, 0, dp(c, 14));
        return t;
    }

    /** 分组小标签（设置详情页里的小节名）。 */
    public static TextView groupLabel(Context c, String s) {
        TextView t = text(c, s, 12, FAINT, true);
        t.setPadding(dp(c, 18), dp(c, 12), dp(c, 18), dp(c, 8));
        return t;
    }

    /** 给 LinearLayout 子视图补左右/上下外边距（卡片里直接放按钮/文字时防止贴边）。 */
    public static void margin(View v, Context c, float left, float top, float right, float bottom) {
        if (v == null || !(v.getLayoutParams() instanceof LinearLayout.LayoutParams)) return;
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) v.getLayoutParams();
        lp.leftMargin = dp(c, left);
        lp.topMargin = dp(c, top);
        lp.rightMargin = dp(c, right);
        lp.bottomMargin = dp(c, bottom);
        v.setLayoutParams(lp);
    }

    /** 卡片内通栏分隔线，左右留 16dp。 */
    public static View dividerInset(Context c) {
        View v = new View(c);
        v.setBackgroundColor(LINE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 0.8f)));
        lp.leftMargin = dp(c, 18);
        lp.rightMargin = dp(c, 18);
        v.setLayoutParams(lp);
        return v;
    }

    /** 小胶囊。 */
    public static TextView pill(Context c, String s, int fg, int bg) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextColor(fg);
        t.setTextSize(12);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(dp(c, 12), dp(c, 6), dp(c, 12), dp(c, 6));
        t.setBackground(round(c, bg, 30));
        return t;
    }

    // ── 卡片 ──────────────────────────────────────────────────

    /** 白色大圆角卡片容器（无内边距，行自己带 16dp 边距）。 */
    public static LinearLayout card(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(round(c, CARD, 24));
        l.setElevation(dp(c, 1.5f));
        l.setClipToOutline(true);
        return l;
    }

    public static LinearLayout.LayoutParams cardLp(Context c) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(c, 14);
        return lp;
    }

    /** 卡片内分隔线：左侧缩进到文字起始位置（16 + 24 + 16 = 56dp）。 */
    public static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(LINE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 0.8f)));
        lp.leftMargin = dp(c, 56);
        v.setLayoutParams(lp);
        return v;
    }

    /** 通栏分隔线（不缩进）。 */
    public static View dividerFull(Context c) {
        View v = new View(c);
        v.setBackgroundColor(LINE);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 0.8f))));
        return v;
    }

    // ── 列表行 ────────────────────────────────────────────────

    /**
     * 图标 + 标题 + 说明的一行。行对象 tag 里存了 { 标题 TextView, 说明 TextView, 图标 IconView }，
     * 用 {@link #rowTitle(View)} / {@link #rowSub(View)} 取出来动态改字。
     */
    public static LinearLayout row(Context c, int iconKind, String title, String sub,
                                   boolean chevron, View.OnClickListener l) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(c, 18), dp(c, 14), dp(c, 16), dp(c, 14));

        IconView ic = new IconView(c, iconKind, ICON);
        ic.setBoxRatio(0.78f);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(c, 24), dp(c, 24));
        ilp.rightMargin = dp(c, 14);
        row.addView(ic, ilp);

        LinearLayout mid = new LinearLayout(c);
        mid.setOrientation(LinearLayout.VERTICAL);
        TextView t = text(c, title, 15.5f, TEXT, true);
        mid.addView(t);
        TextView s = text(c, sub == null ? "" : sub, 12.5f, SUB, false);
        s.setPadding(0, dp(c, 3), 0, 0);
        s.setLineSpacing(dp(c, 2f), 1f);
        mid.addView(s);
        row.addView(mid, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        if (chevron) {
            IconView ch = new IconView(c, Icons.CHEVRON_RIGHT, 0xFFB4BAC4);
            ch.setBoxRatio(0.72f);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(dp(c, 20), dp(c, 20));
            clp.leftMargin = dp(c, 8);
            row.addView(ch, clp);
        }
        if (l != null) {
            row.setClickable(true);
            row.setFocusable(true);
            row.setOnClickListener(l);
            row.setBackground(tapBg(c, 0f));
        }
        row.setTag(new Object[] { t, s, ic });
        return row;
    }

    public static TextView rowTitle(View row) {
        return (TextView) ((Object[]) row.getTag())[0];
    }

    public static TextView rowSub(View row) {
        return (TextView) ((Object[]) row.getTag())[1];
    }

    public static IconView rowIcon(View row) {
        return (IconView) ((Object[]) row.getTag())[2];
    }

    // ── 开关行 ────────────────────────────────────────────────

    /**
     * 开关行：左标题 + 灰说明，右侧「开 / 关」胶囊。整行可点。
     * tag 直接是右侧胶囊 TextView，方便调用方之后重新染色（{@link #styleSwitch}）。
     */
    public static LinearLayout switchRow(Context c, String title, String sub, boolean on,
                                         View.OnClickListener l) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(c, 18), dp(c, 14), dp(c, 18), dp(c, 14));

        LinearLayout mid = new LinearLayout(c);
        mid.setOrientation(LinearLayout.VERTICAL);
        TextView t = text(c, title, 15.5f, TEXT, true);
        mid.addView(t);
        if (sub != null && sub.length() > 0) {
            TextView s = text(c, sub, 12.5f, SUB, false);
            s.setPadding(0, dp(c, 3), 0, 0);
            s.setLineSpacing(dp(c, 2f), 1f);
            mid.addView(s);
        }
        row.addView(mid, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView pill = switchPill(c, on);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        plp.leftMargin = dp(c, 12);
        row.addView(pill, plp);

        if (l != null) {
            row.setClickable(true);
            row.setFocusable(true);
            row.setOnClickListener(l);
            row.setBackground(tapBg(c, 0f));
        }
        row.setTag(pill);
        return row;
    }

    public static TextView switchPill(Context c, boolean on) {
        TextView t = new TextView(c);
        t.setTextSize(12);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        t.setMinWidth(dp(c, 48));
        t.setPadding(dp(c, 10), dp(c, 5), dp(c, 10), dp(c, 5));
        styleSwitch(t, on);
        return t;
    }

    public static void styleSwitch(TextView t, boolean on) {
        if (t == null) return;
        Context c = t.getContext();
        t.setText(on ? L10n.s("开", "On") : L10n.s("关", "Off"));
        if (on) {
            // ★ 2026-12-19 用户要求：激活态按键背景整块变冰蓝色，白字更醒目
            t.setTextColor(0xFFFFFFFF);
            t.setBackground(round(c, ACCENT, 20));
        } else {
            t.setTextColor(NAV_OFF);
            t.setBackground(roundStroke(c, SOFT, 0xFFE4E7EB, 20));
        }
    }

    // ── 按钮 / 输入框 ─────────────────────────────────────────

    public static TextView button(Context c, String s, boolean primary) {
        TextView b = new TextView(c);
        b.setText(s);
        b.setTextSize(15);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 14));
        if (primary) {
            b.setTextColor(0xFFFFFFFF);
            b.setBackground(round(c, ACCENT, 16));
        } else {
            b.setTextColor(TEXT);
            b.setBackground(roundStroke(c, CARD, 0xFFE3E7EC, 16));
        }
        b.setElevation(primary ? dp(c, 1.2f) : 0f);
        b.setClickable(true);
        b.setFocusable(true);
        return b;
    }

    /** 小号按钮：工具栏/列表行右侧用。 */
    public static TextView smallButton(Context c, String s, boolean primary) {
        TextView b = new TextView(c);
        b.setText(s);
        b.setTextSize(13);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(c, 12), dp(c, 9), dp(c, 12), dp(c, 9));
        if (primary) {
            b.setTextColor(0xFFFFFFFF);
            b.setBackground(round(c, ACCENT, 14));
        } else {
            b.setTextColor(TEXT);
            b.setBackground(roundStroke(c, CARD, 0xFFE3E7EC, 14));
        }
        b.setClickable(true);
        b.setFocusable(true);
        return b;
    }

    /** 本地地图/模组页顶部的大圆角导入按键。 */
    public static TextView bigButton(Context c, String s, boolean primary) {
        TextView b = new TextView(c);
        b.setText(s);
        b.setTextSize(16);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(c, 20), dp(c, 17), dp(c, 20), dp(c, 17));
        if (primary) {
            b.setTextColor(0xFFFFFFFF);
            b.setBackground(round(c, ACCENT, 22));
        } else {
            b.setTextColor(TEXT);
            b.setBackground(roundStroke(c, CARD, 0xFFE3E7EC, 22));
        }
        b.setElevation(primary ? dp(c, 1.5f) : 0f);
        b.setClickable(true);
        b.setFocusable(true);
        return b;
    }

    public static EditText editBox(Context c, String value) {
        EditText e = new EditText(c);
        e.setText(value);
        e.setTextColor(TEXT);
        e.setTextSize(16);
        e.setTypeface(Typeface.MONOSPACE);
        e.setSingleLine(true);
        e.setBackground(roundStroke(c, SOFT, 0xFFE4E7EB, 12));
        e.setPadding(dp(c, 14), dp(c, 12), dp(c, 14), dp(c, 12));
        return e;
    }

    // ── 底部工具栏 ────────────────────────────────────────────

    /** 底部一格：上面矢量图标、下面文字，选中整格变绿加粗。tag = { IconView, TextView }。 */
    public static LinearLayout navItem(Context c, int iconKind, String label) {
        LinearLayout item = new LinearLayout(c);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER_HORIZONTAL);
        item.setPadding(0, dp(c, 7), 0, dp(c, 7));
        item.setClickable(true);
        item.setFocusable(true);
        item.setBackground(tapBg(c, 18f));

        IconView ic = new IconView(c, iconKind, NAV_OFF);
        ic.setBoxRatio(0.74f);
        item.addView(ic, new LinearLayout.LayoutParams(dp(c, 24), dp(c, 24)));

        TextView t = new TextView(c);
        t.setText(label);
        t.setTextSize(11);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(c, 2), 0, 0);
        item.addView(t);

        item.setTag(new Object[] { ic, t });
        styleNav(item, false);
        return item;
    }

    public static void styleNav(LinearLayout item, boolean on) {
        if (item == null) return;
        Object tag = item.getTag();
        if (!(tag instanceof Object[])) return;
        Object[] pair = (Object[]) tag;
        IconView ic = (IconView) pair[0];
        TextView t = (TextView) pair[1];
        ic.setIconColor(on ? ACCENT : NAV_OFF);
        t.setTextColor(on ? ACCENT : NAV_OFF);
        t.setTypeface(on ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
    }

    /**
     * 主页壁纸背景：把立绘按宽度铺满、垂直居中偏上（centerCrop），保持画面主体可见。
     * 用 Drawable 而不是给 ImageView 设图，是为了让它能直接挂到 ScrollView 的背景上，
     * 随主页滚动区域一起裁剪、且不影响卡片层级。
     */
    public static Drawable homeWallpaper(Context c, int resId) {
        return wallpaper(c, resId, 0.5f);
    }

    /**
     * 壁纸绘制：按宽度铺满、垂直按 vBias 定位（0.5=居中）。centerCrop 保证不变形。
     */
    public static Drawable wallpaper(Context c, int resId, final float vBias) {
        if (resId <= 0) return null;
        Bitmap bm = BitmapFactory.decodeResource(c.getResources(), resId);
        if (bm == null) return null;
        final Bitmap b = bm;
        return new Drawable() {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            @Override public void draw(Canvas cv) {
                Rect r = getBounds();
                if (r.width() <= 0 || r.height() <= 0) return;
                float scale = Math.max(r.width() / (float) b.getWidth(),
                        r.height() / (float) b.getHeight());
                int w = Math.round(b.getWidth() * scale);
                int h = Math.round(b.getHeight() * scale);
                int left = r.left + (r.width() - w) / 2;
                int top = r.top + (int) ((r.height() - h) * vBias);
                cv.save();
                cv.clipRect(r);
                cv.drawBitmap(b, null, new Rect(left, top, left + w, top + h), paint);
                cv.restore();
            }
            @Override public void setAlpha(int a) { paint.setAlpha(a); }
            @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
    }

    /** 「无背景」缩略图占位：浅灰底 + 对角斜线，直观表示不显示壁纸。 */
    public static Drawable noBgThumb(Context c) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(0xFFE8EBF0);
        d.setCornerRadius(dp(c, 16));
        return d;
    }

    /** 半透明卡片容器：透出主页壁纸，同时保证文字可读（与 card() 同规格）。 */
    public static LinearLayout glassCard(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(round(c, 0xE6FFFFFF, 24));
        l.setElevation(dp(c, 1.2f));
        l.setClipToOutline(true);
        return l;
    }

    /** 日志页深色字符背景上的底部工具栏配色：选中冰蓝亮字，未选中灰绿，保证在深底上清晰。 */
    public static void styleNavDark(LinearLayout item, boolean on) {
        if (item == null) return;
        Object tag = item.getTag();
        if (!(tag instanceof Object[])) return;
        Object[] pair = (Object[]) tag;
        IconView ic = (IconView) pair[0];
        TextView t = (TextView) pair[1];
        ic.setIconColor(on ? 0xFF6ED3FF : 0xFF9AB5A6);
        t.setTextColor(on ? 0xFF6ED3FF : 0xFF9AB5A6);
        t.setTypeface(on ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
    }
}
