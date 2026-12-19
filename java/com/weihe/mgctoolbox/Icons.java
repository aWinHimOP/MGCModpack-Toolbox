package com.weihe.mgctoolbox;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/**
 * 矢量图标。
 *
 * 界面上的图标以前是用字符拼的（⌂ ✦ ☰ ⚙ ⏱ ▭）：省事，但每个字体的
 * 粗细、基线、字面大小都不一样 —— 同一行里 ⌂ 比 ⚙ 高半头、比 ✦ 瘦一圈，
 * 换台机器换个系统字体又变一次。要做到"精细"，图标必须是画出来的。
 *
 * 约定：所有路径都写在 **24×24 的方格**里，{@link #draw} 负责缩放到目标尺寸。
 * 线宽也跟着缩放（stroke 用的是 24 空间里的值），所以 16dp 的小图标和
 * 54dp 的大图标看起来是同一套笔画粗细比例。
 */
public final class Icons {

    public static final int NONE = 0;
    public static final int HOME = 1;
    public static final int SPARK = 2;     // 星链
    public static final int LIST = 3;      // 日志
    public static final int SLIDERS = 4;   // 设置（推子比齿轮好画也更好认）
    public static final int CAST = 5;      // 串流：屏幕 + 无线
    public static final int SHIELD = 6;    // 系统应用化
    public static final int KEYBOARD = 7;
    public static final int SWAP = 8;      // 互传
    public static final int CLOCK = 9;     // 延迟自测
    public static final int MONITOR = 10;  // 电脑端
    public static final int BACK = 11;
    public static final int CHECK = 12;
    public static final int PLAY = 13;
    public static final int STOP = 14;
    // ── 新卡片界面用的图标（2026-12-19）──────────────────────────
    public static final int CHECK_CIRCLE = 15;   // 状态卡右侧大对勾圆
    public static final int CHEVRON_RIGHT = 16;  // 列表行右箭头
    public static final int WIFI = 17;           // 网络
    public static final int BATTERY = 18;        // 后台 / 省电
    public static final int INFO = 19;           // 关于
    public static final int PHONE = 20;          // 设备型号
    public static final int CHIP = 21;           // 系统版本
    public static final int GRID = 22;           // 工具
    public static final int TOUCH = 23;          // 触摸设备
    // ── 工具箱子页用（2026-12-19）────────────────────────────────
    public static final int CLOUD = 24;          // 云端
    public static final int FOLDER = 25;         // 本地
    public static final int DOWNLOAD = 26;       // 下载
    public static final int GLOBE = 27;          // 语言
    public static final int FILE = 28;           // 文件

    private Icons() { }

    /** 在 (cx, cy) 处以 size 见方画一个图标。size 是整个图标的边长，图形占 24 方格。 */
    public static void draw(Canvas c, int kind, float cx, float cy, float size,
                            int color, boolean filled) {
        if (kind == NONE || size <= 0) return;
        float scale = size / 24f;
        c.save();
        c.translate(cx - 12f * scale, cy - 12f * scale);
        c.scale(scale, scale);

        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeWidth(1.9f);
        if (filled) p.setStyle(Paint.Style.FILL);
        else p.setStyle(Paint.Style.STROKE);

        switch (kind) {
            case HOME:
                c.drawPath(homePath(), p);
                break;
            case SPARK:
                p.setStyle(Paint.Style.FILL);
                c.drawPath(sparkPath(), p);
                break;
            case LIST:
                line(c, p, 4, 6.5f, 20, 6.5f);
                line(c, p, 4, 12, 20, 12);
                line(c, p, 4, 17.5f, 13.5f, 17.5f);
                break;
            case SLIDERS:
                // 三条轨道 + 三个推子：比齿轮直观，小尺寸下也不会糊成一团圆
                line(c, p, 3.5f, 7, 20.5f, 7);
                line(c, p, 3.5f, 12, 20.5f, 12);
                line(c, p, 3.5f, 17, 20.5f, 17);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(9f, 7, 2.4f, p);
                c.drawCircle(15.5f, 12, 2.4f, p);
                c.drawCircle(7.5f, 17, 2.4f, p);
                break;
            case CAST: {
                // 屏幕框 + 一角无线扇形
                RectF r = new RectF(3f, 5.5f, 21f, 18.5f);
                c.drawRoundRect(r, 2.6f, 2.6f, p);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(6.6f, 15.2f, 1.15f, p);
                for (int i = 1; i <= 2; i++) {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(1.5f);
                    RectF arc = new RectF(6.6f - i * 3.2f, 15.2f - i * 3.2f,
                            6.6f + i * 3.2f, 15.2f + i * 3.2f);
                    c.drawArc(arc, 270f, 90f, false, p);
                }
                break;
            }
            case SHIELD:
                c.drawPath(shieldPath(), p);
                p.setStrokeWidth(1.7f);
                c.drawPath(checkPath(), p);
                break;
            case KEYBOARD: {
                RectF r = new RectF(2.5f, 6f, 21.5f, 18f);
                c.drawRoundRect(r, 2.2f, 2.2f, p);
                p.setStyle(Paint.Style.FILL);
                for (int row = 0; row < 2; row++) {
                    for (int i = 0; i < 4; i++) {
                        c.drawCircle(6.4f + i * 3.7f, 10f + row * 3.2f, 0.85f, p);
                    }
                }
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.7f);
                line(c, p, 8.5f, 15.6f, 15.5f, 15.6f);
                break;
            }
            case SWAP:
                line(c, p, 8.5f, 4.5f, 8.5f, 19.5f);
                c.drawPath(arrow(8.5f, 4.5f, -90), p);
                line(c, p, 15.5f, 19.5f, 15.5f, 4.5f);
                c.drawPath(arrow(15.5f, 19.5f, 90), p);
                break;
            case CLOCK:
                c.drawCircle(12, 12.5f, 8f, p);
                line(c, p, 12, 8.2f, 12, 12.8f);
                line(c, p, 12, 12.8f, 15.2f, 14.6f);
                break;
            case MONITOR: {
                RectF r = new RectF(3f, 5f, 21f, 16.5f);
                c.drawRoundRect(r, 2.4f, 2.4f, p);
                p.setStrokeWidth(1.7f);
                line(c, p, 12, 16.5f, 12, 19.5f);
                line(c, p, 8.5f, 19.5f, 15.5f, 19.5f);
                break;
            }
            case BACK:
                c.drawPath(chevron(), p);
                break;
            case CHECK:
                c.drawPath(checkPath(), p);
                break;
            case PLAY: {
                p.setStyle(Paint.Style.FILL);
                Path tri = new Path();
                tri.moveTo(7.5f, 4.8f);
                tri.lineTo(19f, 12f);
                tri.lineTo(7.5f, 19.2f);
                tri.close();
                c.drawPath(tri, p);
                break;
            }
            case STOP:
                p.setStyle(Paint.Style.FILL);
                c.drawRoundRect(new RectF(6.5f, 6.5f, 17.5f, 17.5f), 2f, 2f, p);
                break;
            case CHECK_CIRCLE:
                p.setStrokeWidth(2.1f);
                c.drawCircle(12f, 12f, 9.3f, p);
                c.drawPath(checkPath(), p);
                break;
            case CHEVRON_RIGHT: {
                Path ch = new Path();
                ch.moveTo(9.4f, 5.6f);
                ch.lineTo(15.8f, 12f);
                ch.lineTo(9.4f, 18.4f);
                c.drawPath(ch, p);
                break;
            }
            case WIFI: {
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(12f, 17.4f, 1.5f, p);
                p.setStyle(Paint.Style.STROKE);
                for (int i = 1; i <= 3; i++) {
                    float r = i * 3.6f;
                    RectF arc = new RectF(12f - r, 17.4f - r, 12f + r, 17.4f + r);
                    c.drawArc(arc, -135f, 90f, false, p);
                }
                break;
            }
            case BATTERY: {
                c.drawRoundRect(new RectF(3f, 7.5f, 18.6f, 16.5f), 2.4f, 2.4f, p);
                p.setStyle(Paint.Style.FILL);
                c.drawRoundRect(new RectF(19.4f, 10.2f, 21.4f, 13.8f), 1f, 1f, p);
                Path bolt = new Path();
                bolt.moveTo(12.6f, 8.9f);
                bolt.lineTo(9.0f, 12.7f);
                bolt.lineTo(11.4f, 12.7f);
                bolt.lineTo(10.4f, 15.2f);
                bolt.lineTo(14.1f, 11.2f);
                bolt.lineTo(11.7f, 11.2f);
                bolt.close();
                c.drawPath(bolt, p);
                break;
            }
            case INFO:
                c.drawCircle(12f, 12f, 9f, p);
                line(c, p, 12f, 11.2f, 12f, 16.4f);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(12f, 7.8f, 1.15f, p);
                break;
            case PHONE:
                c.drawRoundRect(new RectF(6.6f, 2.8f, 17.4f, 21.2f), 2.8f, 2.8f, p);
                p.setStrokeWidth(1.8f);
                line(c, p, 10.4f, 18.2f, 13.6f, 18.2f);
                break;
            case CHIP: {
                c.drawRoundRect(new RectF(6.5f, 6.5f, 17.5f, 17.5f), 2.2f, 2.2f, p);
                p.setStrokeWidth(1.7f);
                c.drawRoundRect(new RectF(10f, 10f, 14f, 14f), 0.8f, 0.8f, p);
                for (int i = 0; i < 3; i++) {
                    float v = 9.2f + i * 2.8f;
                    line(c, p, v, 6.5f, v, 3.4f);
                    line(c, p, v, 17.5f, v, 20.6f);
                    line(c, p, 6.5f, v, 3.4f, v);
                    line(c, p, 17.5f, v, 20.6f, v);
                }
                break;
            }
            case GRID: {
                float[][] cells = {
                        { 4f, 4f, 10.4f, 10.4f }, { 13.6f, 4f, 20f, 10.4f },
                        { 4f, 13.6f, 10.4f, 20f }, { 13.6f, 13.6f, 20f, 20f }
                };
                for (int i = 0; i < cells.length; i++) {
                    float[] q = cells[i];
                    c.drawRoundRect(new RectF(q[0], q[1], q[2], q[3]), 2.4f, 2.4f, p);
                }
                break;
            }
            case TOUCH: {
                c.drawCircle(12f, 12f, 8.2f, p);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(12f, 12f, 2.5f, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.7f);
                line(c, p, 12f, 1.6f, 12f, 3.2f);
                line(c, p, 12f, 20.8f, 12f, 22.4f);
                line(c, p, 1.6f, 12f, 3.2f, 12f);
                line(c, p, 20.8f, 12f, 22.4f, 12f);
                break;
            }
            case CLOUD: {
                Path cloud = new Path();
                cloud.moveTo(7f, 18.2f);
                cloud.cubicTo(3.8f, 18.2f, 2.4f, 15.2f, 4.5f, 13.2f);
                cloud.cubicTo(4.2f, 9.4f, 7.2f, 7.2f, 10.2f, 8.2f);
                cloud.cubicTo(11.6f, 5.4f, 16.3f, 5.4f, 17.6f, 8.8f);
                cloud.cubicTo(20.8f, 8.8f, 22.2f, 12f, 20.5f, 14.6f);
                cloud.cubicTo(20.2f, 16.8f, 18.6f, 18.2f, 16.6f, 18.2f);
                cloud.close();
                c.drawPath(cloud, p);
                break;
            }
            case FOLDER: {
                Path f = new Path();
                f.moveTo(3.2f, 6.4f);
                f.lineTo(9.4f, 6.4f);
                f.lineTo(11.4f, 8.6f);
                f.lineTo(20.8f, 8.6f);
                f.lineTo(20.8f, 18.6f);
                f.lineTo(3.2f, 18.6f);
                f.close();
                c.drawPath(f, p);
                break;
            }
            case DOWNLOAD: {
                // 方形圆角槽 + 槽内向下的箭头（安装按键）
                c.drawRoundRect(new RectF(3.6f, 3.6f, 20.4f, 20.4f), 4.6f, 4.6f, p);
                p.setStrokeWidth(1.9f);
                line(c, p, 12f, 6.8f, 12f, 15.2f);
                c.drawPath(arrow(12f, 15.2f, 90), p);
                break;
            }
            case GLOBE:
                c.drawCircle(12f, 12f, 8.8f, p);
                c.drawOval(new RectF(8f, 3.2f, 16f, 20.8f), p);
                line(c, p, 3.2f, 12f, 20.8f, 12f);
                line(c, p, 4.4f, 7.4f, 19.6f, 7.4f);
                line(c, p, 4.4f, 16.6f, 19.6f, 16.6f);
                break;
            case FILE: {
                Path f = new Path();
                f.moveTo(6f, 3f);
                f.lineTo(14f, 3f);
                f.lineTo(19f, 8f);
                f.lineTo(19f, 21f);
                f.lineTo(6f, 21f);
                f.close();
                c.drawPath(f, p);
                line(c, p, 14f, 3f, 14f, 8f);
                line(c, p, 14f, 8f, 19f, 8f);
                break;
            }
            default:
                break;
        }
        c.restore();
    }

    // ── 路径（都在 24×24 里）───────────────────────────────────

    private static Path homePath() {
        Path p = new Path();
        p.moveTo(12f, 3.4f);
        p.lineTo(20.4f, 10.2f);
        p.lineTo(20.4f, 20.6f);
        p.lineTo(14.3f, 20.6f);
        p.lineTo(14.3f, 14.6f);
        p.lineTo(9.7f, 14.6f);
        p.lineTo(9.7f, 20.6f);
        p.lineTo(3.6f, 20.6f);
        p.lineTo(3.6f, 10.2f);
        p.close();
        return p;
    }

    /** 四角星，四个凹弧收腰 —— 直接连直线会像个菱形，不好看。 */
    private static Path sparkPath() {
        Path p = new Path();
        p.moveTo(12f, 2.2f);
        p.cubicTo(12.7f, 8.1f, 15.9f, 11.3f, 21.8f, 12f);
        p.cubicTo(15.9f, 12.7f, 12.7f, 15.9f, 12f, 21.8f);
        p.cubicTo(11.3f, 15.9f, 8.1f, 12.7f, 2.2f, 12f);
        p.cubicTo(8.1f, 11.3f, 11.3f, 8.1f, 12f, 2.2f);
        p.close();
        return p;
    }

    private static Path shieldPath() {
        Path p = new Path();
        p.moveTo(12f, 2.6f);
        p.lineTo(19.6f, 5.4f);
        p.lineTo(19.6f, 12.2f);
        p.cubicTo(19.6f, 16.6f, 16.4f, 19.8f, 12f, 21.4f);
        p.cubicTo(7.6f, 19.8f, 4.4f, 16.6f, 4.4f, 12.2f);
        p.lineTo(4.4f, 5.4f);
        p.close();
        return p;
    }

    private static Path checkPath() {
        Path p = new Path();
        p.moveTo(8f, 12.2f);
        p.lineTo(11f, 15.2f);
        p.lineTo(16.2f, 9.2f);
        return p;
    }

    private static Path chevron() {
        Path p = new Path();
        p.moveTo(14.8f, 5.6f);
        p.lineTo(8.4f, 12f);
        p.lineTo(14.8f, 18.4f);
        return p;
    }

    /** 箭头尖：从 (x,y) 往 degrees 方向划两笔。 */
    private static Path arrow(float x, float y, float deg) {
        double a = Math.toRadians(deg);
        float dx = (float) Math.cos(a) * 3.4f;
        float dy = (float) Math.sin(a) * 3.4f;
        Path p = new Path();
        p.moveTo(x + dx - dy * 0.72f, y + dy + dx * 0.72f);
        p.lineTo(x, y);
        p.lineTo(x + dx + dy * 0.72f, y + dy - dx * 0.72f);
        return p;
    }

    private static void line(Canvas c, Paint p, float x1, float y1, float x2, float y2) {
        p.setStyle(Paint.Style.STROKE);
        c.drawLine(x1, y1, x2, y2, p);
    }
}
