package com.weihe.mgctoolbox;

import android.app.Activity;
import android.app.ProgressDialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.Locale;

/**
 * MGCModpack 工具箱 —— 参考「唯呵の星链」代码拼 UI（CardUi + 底部四 tab）。
 * 安装：选原版 APK + 补丁 zip → 端上 apksig 签名 → 输出 APK。
 * 地图 / Mod：浏览 /sdcard/MGCModpack 下的 Maps / Mods。
 * 设置：全文件权限状态、路径、关于。
 */
public class MainActivity extends Activity {
    private static final int REQ_BASE_APK = 1001;
    private static final int REQ_PATCH_ZIP = 1002;
    private static final int REQ_MANAGE_STORAGE = 1003;

    private static final int TAB_INSTALL = 0;
    private static final int TAB_MAP = 1;
    private static final int TAB_MOD = 2;
    private static final int TAB_SETTINGS = 3;

    private LinearLayout rootView;
    private LinearLayout content;
    private final LinearLayout[] tabs = new LinearLayout[4];
    private int tab = TAB_INSTALL;

    private File baseApk;
    private File patchZip;
    private TextView baseApkLabel, patchZipLabel, installLog;
    private TextView permState, pathState;
    private LinearLayout mapList, modList;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        rootView = new LinearLayout(this);
        rootView.setOrientation(LinearLayout.VERTICAL);
        rootView.setBackgroundColor(CardUi.BG);

        // 顶部大标题栏
        rootView.addView(buildHeader());

        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        rootView.addView(content, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        rootView.addView(buildNav());
        setContentView(rootView);

        ensurePermission();
        selectTab(TAB_INSTALL);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (tab == TAB_SETTINGS) renderSettings();
    }

    // ── 权限 ──────────────────────────────────────────────────────
    private boolean hasManageStorage() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return Environment.isExternalStorageManager();
        }
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                || checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    private void ensurePermission() {
        if (hasManageStorage()) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                Intent i = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                i.setData(Uri.parse("package:" + getPackageName()));
                startActivityForResult(i, REQ_MANAGE_STORAGE);
            } catch (Exception e) {
                startActivityForResult(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
                        REQ_MANAGE_STORAGE);
            }
        } else {
            requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE,
                    android.Manifest.permission.READ_EXTERNAL_STORAGE}, REQ_MANAGE_STORAGE);
        }
    }

    private File dataRoot() {
        return new File(Environment.getExternalStorageDirectory(), "MGCModpack");
    }

    // ── 顶部大标题（融入页面背景，无白底/无图标/无副标题）─────────
    private View buildHeader() {
        TextView main = CardUi.text(this, "MGCModpack工具箱", 22, CardUi.TEXT, true);
        // 左 22dp = 内容列 18dp + pageTitle 自身 4dp，与下方「安装/地图」标题平齐
        main.setPadding(CardUi.dp(this, 22), CardUi.dp(this, 18),
                CardUi.dp(this, 18), CardUi.dp(this, 10));
        return main;
    }

    // ── 底部导航 ──────────────────────────────────────────────────
    private View buildNav() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackgroundColor(0xFFFFFFFF);
        bar.setPadding(0, CardUi.dp(this, 8), 0, CardUi.dp(this, 10));

        tabs[TAB_INSTALL] = CardUi.navItem(this, Icons.HOME, "安装");
        tabs[TAB_MAP] = CardUi.navItem(this, Icons.LIST, "地图");
        tabs[TAB_MOD] = CardUi.navItem(this, Icons.GRID, "Mod");
        tabs[TAB_SETTINGS] = CardUi.navItem(this, Icons.SLIDERS, "设置");

        for (int i = 0; i < tabs.length; i++) {
            final int idx = i;
            tabs[i].setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { selectTab(idx); }
            });
            bar.addView(tabs[i], new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
        return bar;
    }

    private void selectTab(int t) {
        tab = t;
        for (int i = 0; i < tabs.length; i++) CardUi.styleNav(tabs[i], i == tab);
        content.removeAllViews();
        ScrollView sv = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(CardUi.dp(this, 18), CardUi.dp(this, 16),
                CardUi.dp(this, 18), CardUi.dp(this, 24));

        if (tab == TAB_INSTALL) buildInstall(col);
        else if (tab == TAB_MAP) buildPackBrowser(col, false);
        else if (tab == TAB_MOD) buildPackBrowser(col, true);
        else buildSettings(col);

        sv.addView(col, new ScrollView.LayoutParams(ScrollView.LayoutParams.MATCH_PARENT,
                ScrollView.LayoutParams.WRAP_CONTENT));
        content.addView(sv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
    }

    // ── 安装 tab ──────────────────────────────────────────────────
    private void buildInstall(LinearLayout col) {
        col.addView(CardUi.pageTitle(this, "安装"));
        LinearLayout card = CardUi.card(this);
        card.addView(CardUi.groupLabel(this, "1 · 选择原版 APK（如 1.9.2 原版）"));
        baseApkLabel = CardUi.text(this, baseApk == null ? "未选择" : baseApk.getName(), 14, CardUi.SUB, false);
        card.addView(baseApkLabel);
        TextView btnBase = CardUi.button(this, "选择原版 APK", false);
        btnBase.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.setType("application/vnd.android.package-archive");
                startActivityForResult(i, REQ_BASE_APK);
            }
        });
        card.addView(btnBase);
        card.addView(CardUi.divider(this));
        card.addView(CardUi.groupLabel(this, "2 · 选择补丁 zip（GitHub 下载的 MGCModpack-*.zip）"));
        patchZipLabel = CardUi.text(this, patchZip == null ? "未选择" : patchZip.getName(), 14, CardUi.SUB, false);
        card.addView(patchZipLabel);
        TextView btnPatch = CardUi.button(this, "选择补丁 zip", false);
        btnPatch.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.setType("application/zip");
                startActivityForResult(i, REQ_PATCH_ZIP);
            }
        });
        card.addView(btnPatch);
        card.addView(CardUi.divider(this));
        TextView go = CardUi.button(this, "开始合成并签名", true);
        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { runInstall(); }
        });
        card.addView(go);
        col.addView(card, CardUi.cardLp(this));

        installLog = CardUi.mono(this, "等待操作…", 12, CardUi.SUB, false);
        LinearLayout logCard = CardUi.card(this);
        logCard.addView(CardUi.groupLabel(this, "执行日志"));
        logCard.addView(installLog);
        col.addView(logCard, CardUi.cardLp(this));
    }

    private void runInstall() {
        if (!hasManageStorage()) {
            Toast.makeText(this, "请先授予「所有文件访问权限」", Toast.LENGTH_LONG).show();
            ensurePermission();
            return;
        }
        if (baseApk == null || patchZip == null) {
            Toast.makeText(this, "请先选择原版 APK 和补丁 zip", Toast.LENGTH_SHORT).show();
            return;
        }
        final File outDir = new File(dataRoot(), "输出");
        outDir.mkdirs();
        // ★ 每次打包复制出一个新文件，不覆盖旧包、更不改动原版 APK
        String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        final File outApk = new File(outDir, "MGCModpack-" + stamp + ".apk");
        final ProgressDialog pd = new ProgressDialog(this);
        pd.setMessage("正在合并并签名…");
        pd.setIndeterminate(false);
        pd.setMax(100);
        pd.setCancelable(false);
        pd.show();

        new Thread(new Runnable() {
            @Override public void run() {
                ApkTool.Result r = ApkTool.build(MainActivity.this, baseApk, patchZip, outApk,
                        new ApkTool.Progress() {
                            @Override public void on(final String text, final float ratio) {
                                ui.post(new Runnable() {
                                    @Override public void run() {
                                        pd.setMessage(text);
                                        pd.setProgress((int) (ratio * 100));
                                        if (installLog != null) installLog.setText(text);
                                    }
                                });
                            }
                        });
                final ApkTool.Result result = r;
                ui.post(new Runnable() {
                    @Override public void run() {
                        if (pd.isShowing()) pd.dismiss();
                        if (installLog != null) installLog.setText(result.message);
                        Toast.makeText(MainActivity.this, result.ok ? "已输出: " + result.outPath : result.message,
                                Toast.LENGTH_LONG).show();
                    }
                });
            }
        }).start();
    }

    // ── 地图 / Mod tab（已安装包列表 + 开关）──────────────────────
    private void buildPackBrowser(LinearLayout col, final boolean isMod) {
        col.addView(CardUi.pageTitle(this, isMod ? "Mod" : "地图"));

        final String dirName = isMod ? "Mods" : "Maps";
        final String packExt = isMod ? ".modpack" : ".mappack";
        final String stateFile = isMod ? "Mods/ModpackState/ModpackState.xml"
                : "Maps/MapPackState/MapPackState.xml";

        // 卡片 1：整包（.modpack / .mappack）
        LinearLayout packCard = CardUi.card(this);
        packCard.addView(CardUi.groupLabel(this, "整包 (" + packExt + ")"));
        mapList = new LinearLayout(this);
        mapList.setOrientation(LinearLayout.VERTICAL);
        packCard.addView(mapList);
        col.addView(packCard, CardUi.cardLp(this));

        // 卡片 2：文件夹包（已解压的 mod / 文件夹地图）
        LinearLayout dirCard = CardUi.card(this);
        dirCard.addView(CardUi.groupLabel(this, "文件夹包"));
        modList = new LinearLayout(this);
        modList.setOrientation(LinearLayout.VERTICAL);
        dirCard.addView(modList);
        col.addView(dirCard, CardUi.cardLp(this));

        TextView refresh = CardUi.button(this, "刷新列表", false);
        refresh.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { renderPacks(isMod, dirName, packExt, stateFile); }
        });
        col.addView(refresh);

        renderPacks(isMod, dirName, packExt, stateFile);
    }

    private void renderPacks(final boolean isMod, String dirName, String packExt, String stateRel) {
        if (mapList == null || modList == null) return;
        mapList.removeAllViews();
        modList.removeAllViews();
        final File dir = new File(dataRoot(), dirName);
        final File stateXml = new File(dataRoot(), stateRel);
        final java.util.Map<String, String> state = PackState.read(stateXml);

        if (!dir.exists() || !dir.isDirectory()) {
            mapList.addView(CardUi.text(this, "目录不存在: " + dir.getAbsolutePath(), 13, CardUi.FAINT, false));
            return;
        }
        File[] files = dir.listFiles();
        if (files == null || files.length == 0) {
            mapList.addView(CardUi.text(this, "（空目录）", 13, CardUi.FAINT, false));
            return;
        }
        Arrays.sort(files, new Comparator<File>() {
            @Override public int compare(File a, File b) { return a.getName().compareTo(b.getName()); }
        });

        int packCount = 0, dirCount = 0;
        for (File f : files) {
            String name = f.getName();
            String low = name.toLowerCase();
            if (f.isFile() && low.endsWith(packExt)) {
                // 整包：读 manifest 拿显示名/版本，Key = manifest.name
                final PackInfo.Info info = PackInfo.read(f);
                final String key = info.name;
                boolean on = PackState.enabled(state, key, true);
                String sub = "v" + info.version + " · " + (f.length() / 1024) + " KB";
                LinearLayout row = CardUi.switchRow(this, name, sub, on, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        boolean now = !PackState.enabled(PackState.read(stateXml), key, true);
                        PackState.set(stateXml, key, now);
                        CardUi.styleSwitch((android.widget.TextView) ((LinearLayout) v).getTag(), now);
                    }
                });
                mapList.addView(row);
                packCount++;
            } else if (f.isDirectory()
                    && !name.equals("Cache") && !name.equals("DecryptedCache")
                    && !name.equals("ModpackState") && !name.equals("MapPackState")
                    && !name.equals("keys")) {
                // 文件夹包：读 <dir>/<name>.xml 的 WillBeEnabled
                final File selfXml = new File(f, name + ".xml");
                boolean on = PackState.enabled(PackState.read(selfXml), "WillBeEnabled", true);
                String sub = "文件夹 · " + countFiles(f) + " 项";
                LinearLayout row = CardUi.switchRow(this, name, sub, on, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        boolean now = !PackState.enabled(PackState.read(selfXml), "WillBeEnabled", true);
                        PackState.set(selfXml, "WillBeEnabled", now);
                        CardUi.styleSwitch((android.widget.TextView) ((LinearLayout) v).getTag(), now);
                    }
                });
                modList.addView(row);
                dirCount++;
            }
        }
        if (packCount == 0) mapList.addView(CardUi.text(this, "（无整包）", 13, CardUi.FAINT, false));
        if (dirCount == 0) modList.addView(CardUi.text(this, "（无文件夹包）", 13, CardUi.FAINT, false));
    }

    private int countFiles(File dir) {
        File[] fs = dir.listFiles();
        return fs == null ? 0 : fs.length;
    }

    // ── 设置 tab ──────────────────────────────────────────────────
    private void buildSettings(LinearLayout col) {
        col.addView(CardUi.pageTitle(this, "设置"));
        LinearLayout card = CardUi.card(this);
        permState = CardUi.text(this, "", 14, CardUi.TEXT, false);
        pathState = CardUi.text(this, "", 13, CardUi.SUB, false);
        card.addView(permState);
        card.addView(CardUi.divider(this));
        card.addView(pathState);
        card.addView(CardUi.divider(this));
        TextView btnPerm = CardUi.button(this, "授予所有文件访问权限", false);
        btnPerm.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { ensurePermission(); }
        });
        card.addView(btnPerm);
        col.addView(card, CardUi.cardLp(this));
        renderSettings();
    }

    private void renderSettings() {
        if (permState == null) return;
        boolean ok = hasManageStorage();
        permState.setText("全文件权限: " + (ok ? "已授予 ✓" : "未授予 ✗"));
        pathState.setText("数据根: " + dataRoot().getAbsolutePath()
                + "\n输出目录: " + new File(dataRoot(), "输出").getAbsolutePath()
                + "\n版本: 1.0 · 签名: mgc-test");
    }

    // ── 文件选择回调 ──────────────────────────────────────────────
    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null) return;
        Uri uri = data.getData();
        if (uri == null) return;
        if (req == REQ_BASE_APK) {
            baseApk = copyToCache(uri, "base.apk");
            if (baseApkLabel != null) baseApkLabel.setText(baseApk.getName());
        } else if (req == REQ_PATCH_ZIP) {
            patchZip = copyToCache(uri, "patch.zip");
            if (patchZipLabel != null) patchZipLabel.setText(patchZip.getName());
        }
    }

    private File copyToCache(Uri uri, String name) {
        File out = new File(getCacheDir(), name);
        try {
            InputStream in = getContentResolver().openInputStream(uri);
            OutputStream os = new FileOutputStream(out);
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) != -1) os.write(buf, 0, n);
            in.close(); os.close();
            return out;
        } catch (Exception e) {
            Toast.makeText(this, "读取文件失败: " + e.getMessage(), Toast.LENGTH_LONG).show();
            return null;
        }
    }
}
