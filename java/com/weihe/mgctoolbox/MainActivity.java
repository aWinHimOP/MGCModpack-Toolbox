package com.weihe.mgctoolbox;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * MGCModpack 工具箱 —— UI 参考「唯呵の星链」浅色卡片风。
 *
 * 2026-12-19 改版 3：
 *   · 新增主页：MGCModpack 最新版本、手机指令集/SoC、Android 版本、内核版本；
 *   · 顶部大标题「MGCModpack工具箱」只出现在主页，其余页面各自显示页面标题；
 *   · 云端地图 / 云端模组改为从 GitHub Pages 拉取链接列表并展示，
 *     直链条目点击直接下载（冰蓝进度条背景），外链用系统默认浏览器打开；
 *     本地地图 / 模组支持长按多选与删除；
 *   · 移除独立文件管理器，本地地图 / 模组页顶部加一个大圆角「导入文件」按键。
 */
public class MainActivity extends Activity {
    private static final int REQ_BASE_APK = 1001;
    private static final int REQ_PATCH_ZIP = 1002;
    private static final int REQ_MANAGE_STORAGE = 1003;
    private static final int REQ_IMPORT_MAP = 1004;
    private static final int REQ_IMPORT_MOD = 1005;
    private static final int REQ_INSTALL_PERMISSION = 1006;

    private static final int TAB_HOME = 0;
    private static final int TAB_INSTALL = 1;
    private static final int TAB_MAP = 2;
    private static final int TAB_MOD = 3;
    private static final int TAB_SETTINGS = 4;
    private static final int TAB_COUNT = 5;

    private static final int SUB_INDEX = 0;
    private static final int SUB_LOCAL = 1;
    private static final int SUB_CLOUD = 2;

    private LinearLayout rootView;
    private FrameLayout content;
    private final LinearLayout[] tabs = new LinearLayout[TAB_COUNT];
    private int tab = TAB_HOME;
    private int packSub = SUB_INDEX;
    private int settingsSub = 0;

    private File baseApk;
    private File patchZip;
    private TextView baseApkLabel, patchZipLabel, installLog;
    private TextView permState, pathState;
    private LinearLayout mapList, modList, cloudList;
    private TextView cloudStatus;
    private TextView homeVersion;
    private TextView connStatus, connDetail;
    private TextView relVersion, relDetail, relBtn;
    private ProgressBg relBg;
    private LinksRepo.ReleaseInfo latestRelease;
    private int releaseSeq = 0;
    private boolean releaseBusy = false;
    private boolean autoUpdateNotify = true;
    private LinksRepo.ReleaseInfo toolboxLatest;
    private boolean toolboxFetching = false;
    private boolean updateDialogShowing = false;
    private boolean updateDownloading = false;
    private File lastUpdateApk;
    private TextView updateLatestText, updateStatusText, updateManualBtn, updateRetryText;
    private File lastOutputApk;
    private TextView installBtn;
    private int homeSeq = 0;
    private int linksSeq = 0;
    private int connSeq = 0;
    private boolean connChecking = false;
    /** 本地地图/模组长按多选状态。 */
    private boolean selectMode = false;
    private final List<String> selectedPaths = new ArrayList<String>();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable connTicker = new Runnable() {
        @Override public void run() {
            if (tab == TAB_HOME && connStatus != null) checkConnection();
            ui.postDelayed(this, 60000);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        L10n.init(this);
        autoUpdateNotify = getSharedPreferences("mgctoolbox", MODE_PRIVATE)
                .getBoolean("auto_update_notify", true);
        rootView = new LinearLayout(this);
        rootView.setOrientation(LinearLayout.VERTICAL);
        rootView.setBackgroundColor(CardUi.BG);
        applySystemBars();
        migrateToolboxDirs();
        setupRoot();
        maybeCheckToolboxUpdateOnLaunch();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
    }

    private void rebuildAll() {
        L10n.init(this);
        selectMode = false;
        selectedPaths.clear();
        homeSeq++;
        linksSeq++;
        connSeq++;
        connChecking = false;
        releaseSeq++;
        releaseBusy = false;
        latestRelease = null;
        relVersion = null;
        relDetail = null;
        relBtn = null;
        relBg = null;
        installBtn = null;
        updateLatestText = null;
        updateStatusText = null;
        updateManualBtn = null;
        updateRetryText = null;
        mapList = null;
        modList = null;
        cloudList = null;
        cloudStatus = null;
        homeVersion = null;
        connStatus = null;
        connDetail = null;
        baseApkLabel = null;
        patchZipLabel = null;
        installLog = null;
        permState = null;
        pathState = null;
        rootView.removeAllViews();
        setupRoot();
    }

    private void setupRoot() {
        content = new FrameLayout(this);
        rootView.addView(content, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        rootView.addView(buildNav());
        setContentView(rootView);
        selectTab(tab);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (tab == TAB_SETTINGS && settingsSub == 2) renderSettings();
        ui.removeCallbacks(connTicker);
        ui.postDelayed(connTicker, 60000);
    }

    @Override
    protected void onPause() {
        super.onPause();
        ui.removeCallbacks(connTicker);
    }

    @Override
    public void onBackPressed() {
        if (tab == TAB_SETTINGS && settingsSub != 0) {
            settingsSub = 0;
            renderContent();
            return;
        }
        if ((tab == TAB_MAP || tab == TAB_MOD) && packSub == SUB_LOCAL && selectMode) {
            selectMode = false;
            selectedPaths.clear();
            renderContent();
            return;
        }
        if ((tab == TAB_MAP || tab == TAB_MOD) && packSub != SUB_INDEX) {
            packSub = SUB_INDEX;
            renderContent();
            return;
        }
        super.onBackPressed();
    }

    private void applySystemBars() {
        try {
            Window win = getWindow();
            win.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            win.setStatusBarColor(CardUi.BG);
            win.setNavigationBarColor(0xFFFFFFFF);
            int flags = win.getDecorView().getSystemUiVisibility();
            if (Build.VERSION.SDK_INT >= 23) flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 26) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            win.getDecorView().setSystemUiVisibility(flags);
        } catch (Throwable ignored) {
            // 系统栏着色失败不影响界面
        }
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

    /** 工具箱产物目录：MGCModpack/Toolbox/（全部英文子目录）。 */
    private File toolboxDir() {
        return new File(dataRoot(), "Toolbox");
    }

    private File downloadDir() {
        return new File(toolboxDir(), "downloads");
    }

    private File outputDir() {
        return new File(toolboxDir(), "outputs");
    }

    /** 旧版中文/大小写目录迁移：输出 → Toolbox/outputs，Toolbox/Downloads → Toolbox/downloads。 */
    private void migrateToolboxDirs() {
        try {
            File oldOut = new File(dataRoot(), "输出");
            File newOut = outputDir();
            if (oldOut.isDirectory() && !newOut.exists()) {
                newOut.getParentFile().mkdirs();
                if (!oldOut.renameTo(newOut)) {
                    // 重命名失败就保留旧目录，后续新产物仍写新目录
                }
            }
            File oldDl = new File(toolboxDir(), "Downloads");
            File newDl = downloadDir();
            if (oldDl.isDirectory() && !newDl.exists()) oldDl.renameTo(newDl);
        } catch (Throwable ignored) {
            // 迁移失败不影响新目录使用
        }
    }

    // ── 底部导航 ──────────────────────────────────────────────────
    private View buildNav() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        View bar = new View(this);
        bar.setBackgroundColor(CardUi.LINE);
        wrap.addView(bar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, CardUi.dp(this, 1))));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundColor(0xFFFFFFFF);
        row.setPadding(CardUi.dp(this, 6), CardUi.dp(this, 6),
                CardUi.dp(this, 6), CardUi.dp(this, 8));

        tabs[TAB_HOME] = CardUi.navItem(this, Icons.HOME, L10n.s("主页", "Home"));
        tabs[TAB_INSTALL] = CardUi.navItem(this, Icons.DOWNLOAD, L10n.s("安装", "Install"));
        tabs[TAB_MAP] = CardUi.navItem(this, Icons.LIST, L10n.s("地图", "Maps"));
        tabs[TAB_MOD] = CardUi.navItem(this, Icons.GRID, L10n.s("Mod", "Mods"));
        tabs[TAB_SETTINGS] = CardUi.navItem(this, Icons.SLIDERS, L10n.s("设置", "Settings"));

        for (int i = 0; i < tabs.length; i++) {
            final int idx = i;
            tabs[i].setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (tab == idx) {
                        if (idx == TAB_MAP || idx == TAB_MOD) packSub = SUB_INDEX;
                        if (idx == TAB_SETTINGS) settingsSub = 0;
                    }
                    selectTab(idx);
                }
            });
            row.addView(tabs[i], new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
        wrap.addView(row);
        return wrap;
    }

    private void selectTab(int t) {
        tab = t;
        packSub = SUB_INDEX;
        settingsSub = 0;
        for (int i = 0; i < tabs.length; i++) CardUi.styleNav(tabs[i], i == tab);
        renderContent();
    }

    private void renderContent() {
        homeSeq++;
        linksSeq++;
        connSeq++;
        connChecking = false;
        releaseSeq++;
        releaseBusy = false;
        latestRelease = null;
        relVersion = null;
        relDetail = null;
        relBtn = null;
        relBg = null;
        installBtn = null;
        mapList = null;
        modList = null;
        cloudList = null;
        cloudStatus = null;
        homeVersion = null;
        connStatus = null;
        connDetail = null;
        if (!((tab == TAB_MAP || tab == TAB_MOD) && packSub == SUB_LOCAL)) {
            selectMode = false;
            selectedPaths.clear();
        }
        content.removeAllViews();

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(CardUi.BG);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(CardUi.dp(this, 18), CardUi.dp(this, 12),
                CardUi.dp(this, 18), CardUi.dp(this, 24));

        if (tab == TAB_HOME) buildHome(col);
        else if (tab == TAB_INSTALL) buildInstall(col);
        else if (tab == TAB_MAP || tab == TAB_MOD) buildPackTab(col, tab == TAB_MOD);
        else buildSettings(col);

        sv.addView(col, new ScrollView.LayoutParams(ScrollView.LayoutParams.MATCH_PARENT,
                ScrollView.LayoutParams.WRAP_CONTENT));
        content.addView(sv, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
    }

    /** 子页头部：返回箭头 + 标题（参考星链 detailBox）。 */
    private LinearLayout buildSubHeader(String title, final Runnable onBack) {
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(0, 0, 0, CardUi.dp(this, 14));

        FrameLayout back = new FrameLayout(this);
        back.setClickable(true);
        back.setFocusable(true);
        back.setBackground(CardUi.tapBg(this, 22f));
        IconView bi = new IconView(this, Icons.BACK, CardUi.TEXT);
        bi.setBoxRatio(0.78f);
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                CardUi.dp(this, 26), CardUi.dp(this, 26));
        blp.gravity = Gravity.CENTER;
        back.addView(bi, blp);
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (onBack != null) onBack.run();
            }
        });
        head.addView(back, new LinearLayout.LayoutParams(
                CardUi.dp(this, 44), CardUi.dp(this, 44)));

        TextView t = CardUi.text(this, title, 24, CardUi.TEXT, true);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = CardUi.dp(this, 4);
        head.addView(t, tlp);
        return head;
    }

    // ── 主页 ──────────────────────────────────────────────────────
    private void buildHome(LinearLayout col) {
        col.addView(CardUi.pageTitle(this, L10n.s("MGCModpack工具箱", "MGCModpack Toolbox")));

        // 最新版本卡
        LinearLayout verCard = CardUi.card(this);
        TextView cap = CardUi.text(this, L10n.s("MGCModpack 最新版本", "Latest MGCModpack version"),
                12, CardUi.FAINT, true);
        verCard.addView(cap);
        CardUi.margin(cap, this, 18, 16, 18, 0);
        homeVersion = CardUi.text(this, L10n.s("获取中…", "Loading…"), 26, CardUi.ACCENT, true);
        verCard.addView(homeVersion);
        CardUi.margin(homeVersion, this, 18, 8, 18, 0);
        TextView src = CardUi.text(this,
                L10n.s("来自 GitHub Pages 发布站点", "From GitHub Pages release site"),
                11.5f, CardUi.FAINT, false);
        verCard.addView(src);
        CardUi.margin(src, this, 18, 6, 18, 16);
        col.addView(verCard, CardUi.cardLp(this));
        fetchLatestVersion();

        // GitHub Pages 连接状态卡（独立卡片，点击立即刷新；每 1 分钟自动刷新）
        LinearLayout connCard = CardUi.card(this);
        connCard.setClickable(true);
        connCard.setFocusable(true);
        connCard.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { checkConnection(); }
        });
        LinearLayout connHead = new LinearLayout(this);
        connHead.setOrientation(LinearLayout.HORIZONTAL);
        connHead.setGravity(Gravity.CENTER_VERTICAL);
        TextView connCap = CardUi.text(this,
                L10n.s("GitHub Pages 连接", "GitHub Pages connection"),
                12, CardUi.FAINT, true);
        connHead.addView(connCap, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView connHint = CardUi.text(this, L10n.s("点击刷新", "Tap to refresh"),
                11.5f, CardUi.ACCENT, false);
        connHead.addView(connHint);
        connCard.addView(connHead);
        CardUi.margin(connHead, this, 18, 16, 18, 0);
        connStatus = CardUi.text(this, L10n.s("检测中…", "Checking…"), 22, CardUi.ACCENT, true);
        connCard.addView(connStatus);
        CardUi.margin(connStatus, this, 18, 8, 18, 0);
        connDetail = CardUi.text(this,
                L10n.s("正在连接 GitHub Pages…", "Connecting to GitHub Pages…"),
                12.5f, CardUi.SUB, false);
        connDetail.setLineSpacing(CardUi.dp(this, 2), 1f);
        connCard.addView(connDetail);
        CardUi.margin(connDetail, this, 18, 6, 18, 16);
        col.addView(connCard, CardUi.cardLp(this));
        checkConnection();

        // 设备信息卡
        LinearLayout devCard = CardUi.card(this);
        String model = (Build.MANUFACTURER + " " + Build.MODEL).trim();
        devCard.addView(CardUi.row(this, Icons.PHONE,
                L10n.s("设备型号", "Device model"), model, false, null));
        devCard.addView(CardUi.divider(this));
        android.util.DisplayMetrics dm = new android.util.DisplayMetrics();
        android.view.Display disp = getWindowManager().getDefaultDisplay();
        disp.getRealMetrics(dm);
        devCard.addView(CardUi.row(this, Icons.MONITOR,
                L10n.s("屏幕分辨率", "Screen resolution"),
                dm.widthPixels + " × " + dm.heightPixels, false, null));
        devCard.addView(CardUi.divider(this));
        float hz = 0f;
        try {
            hz = disp.getRefreshRate();
            if (hz <= 0f) hz = disp.getMode().getRefreshRate();
        } catch (Throwable ignored) {
            // 个别设备取不到刷新率就显示未知
        }
        String hzText = hz > 0f ? String.format(Locale.US, "%.1f Hz", hz) : "—";
        devCard.addView(CardUi.row(this, Icons.CLOCK,
                L10n.s("屏幕刷新率", "Refresh rate"), hzText, false, null));
        devCard.addView(CardUi.divider(this));
        String abi = joinAbis();
        devCard.addView(CardUi.row(this, Icons.CHIP,
                L10n.s("支持指令集 (ABI)", "Supported ABIs"), abi, false, null));
        devCard.addView(CardUi.divider(this));
        devCard.addView(CardUi.row(this, Icons.PHONE,
                L10n.s("SoC 信息", "SoC"), socInfo(), false, null));
        devCard.addView(CardUi.divider(this));
        devCard.addView(CardUi.row(this, Icons.INFO,
                L10n.s("Android 系统版本", "Android version"),
                Build.VERSION.RELEASE + "  ·  API " + Build.VERSION.SDK_INT, false, null));
        devCard.addView(CardUi.divider(this));
        String kernel = System.getProperty("os.version");
        if (kernel == null || kernel.length() == 0) kernel = "—";
        devCard.addView(CardUi.row(this, Icons.CLOCK,
                L10n.s("Android 内核版本", "Android kernel"), kernel, false, null));
        col.addView(devCard, CardUi.cardLp(this));
    }

    /** 测试 GitHub Pages 连接：成功显示延迟和时间，失败显示错误；卡片点击可随时重测。 */
    private void checkConnection() {
        if (connStatus == null || connDetail == null) return;
        if (connChecking) return;
        connChecking = true;
        final int seq = connSeq;
        connStatus.setTextColor(CardUi.ACCENT);
        connStatus.setText(L10n.s("检测中…", "Checking…"));
        connDetail.setTextColor(CardUi.SUB);
        connDetail.setText(L10n.s("正在连接 GitHub Pages…", "Connecting to GitHub Pages…"));
        LinksRepo.checkSite(new LinksRepo.CheckCallback() {
            @Override public void onDone(final boolean ok, final long ms, final String detail) {
                ui.post(new Runnable() {
                    @Override public void run() {
                        if (seq != connSeq || connStatus == null) return;
                        connChecking = false;
                        String time = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
                        if (ok) {
                            connStatus.setTextColor(0xFF1A9E6B);
                            connStatus.setText(L10n.s("已连接", "Connected"));
                            connDetail.setTextColor(CardUi.SUB);
                            connDetail.setText(L10n.s("延迟 ", "Latency ") + ms + " ms  ·  "
                                    + L10n.s("更新于 ", "checked ") + time);
                        } else {
                            connStatus.setTextColor(CardUi.BAD);
                            connStatus.setText(L10n.s("连接失败", "Connection failed"));
                            connDetail.setTextColor(CardUi.BAD);
                            connDetail.setText(ms + " ms  ·  " + detail);
                        }
                    }
                });
            }
        });
    }

    private void fetchLatestVersion() {
        if (homeVersion == null) return;
        final int seq = homeSeq;
        LinksRepo.fetchLatestVersion(new LinksRepo.TextCallback() {
            @Override public void onDone(final String text, final String error) {
                ui.post(new Runnable() {
                    @Override public void run() {
                        if (seq != homeSeq || homeVersion == null) return;
                        if (text != null && text.length() > 0) {
                            homeVersion.setTextColor(CardUi.ACCENT);
                            homeVersion.setText(text);
                        } else {
                            homeVersion.setTextColor(CardUi.BAD);
                            homeVersion.setText(L10n.s("获取失败", "Failed"));
                        }
                    }
                });
            }
        });
    }

    private String joinAbis() {
        String[] abis = Build.SUPPORTED_ABIS;
        if (abis == null || abis.length == 0) return "—";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < abis.length; i++) {
            if (i > 0) sb.append(", ");
            sb.append(abis[i]);
        }
        return sb.toString();
    }

    private String socInfo() {
        String manufacturer = "";
        String model = "";
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                manufacturer = Build.SOC_MANUFACTURER == null ? "" : Build.SOC_MANUFACTURER;
                model = Build.SOC_MODEL == null ? "" : Build.SOC_MODEL;
            } catch (Throwable ignored) {
                // 个别 ROM 的 SoC 字段异常时回退 hardware/board
            }
        }
        String s = (manufacturer + " " + model).trim();
        if (s.length() == 0 || "unknown".equalsIgnoreCase(s)) {
            s = (Build.HARDWARE + " · " + Build.BOARD).trim();
        }
        return s;
    }

    // ── 安装 tab ──────────────────────────────────────────────────
    private void buildInstall(LinearLayout col) {
        col.addView(CardUi.pageTitle(this, L10n.s("安装", "Install")));

        // 顶部：GitHub Releases 最新版本 + 一键下载最新补丁 zip
        LinearLayout relCard = CardUi.card(this);
        relCard.setClickable(true);
        relCard.setFocusable(true);
        relCard.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { fetchLatestRelease(); }
        });
        LinearLayout relHead = new LinearLayout(this);
        relHead.setOrientation(LinearLayout.HORIZONTAL);
        relHead.setGravity(Gravity.CENTER_VERTICAL);
        TextView relCap = CardUi.text(this,
                L10n.s("GitHub Releases 最新版本", "Latest GitHub Releases version"),
                12, CardUi.FAINT, true);
        relHead.addView(relCap, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView relHint = CardUi.text(this, L10n.s("点击刷新", "Tap to refresh"),
                11.5f, CardUi.ACCENT, false);
        relHead.addView(relHint);
        relCard.addView(relHead);
        CardUi.margin(relHead, this, 18, 16, 18, 0);
        relVersion = CardUi.text(this, L10n.s("获取中…", "Loading…"), 24, CardUi.ACCENT, true);
        relCard.addView(relVersion);
        CardUi.margin(relVersion, this, 18, 8, 18, 0);
        relDetail = CardUi.text(this,
                L10n.s("正在获取最新 Release…", "Fetching latest release…"), 12.5f, CardUi.SUB, false);
        relDetail.setLineSpacing(CardUi.dp(this, 2), 1f);
        relCard.addView(relDetail);
        CardUi.margin(relDetail, this, 18, 6, 18, 0);
        relBg = new ProgressBg(CardUi.dp(this, 14),
                0xFFDDF2FB, 0xFF5BC8F0, 0xFFA6D9EF, CardUi.dp(this, 1));
        relBtn = CardUi.text(this, L10n.s("获取中…", "Loading…"), 14, CardUi.FAINT, true);
        relBtn.setGravity(Gravity.CENTER);
        relBtn.setPadding(CardUi.dp(this, 16), CardUi.dp(this, 13),
                CardUi.dp(this, 16), CardUi.dp(this, 13));
        relBtn.setBackground(CardUi.roundStroke(this, CardUi.SOFT, 0xFFE4E7EB, 14));
        relBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (latestRelease == null) {
                    fetchLatestRelease();
                    return;
                }
                if (releaseBusy) return;
                startReleaseDownload();
            }
        });
        relCard.addView(relBtn);
        CardUi.margin(relBtn, this, 18, 14, 18, 16);
        col.addView(relCard, CardUi.cardLp(this));
        fetchLatestRelease();

        LinearLayout card = CardUi.card(this);
        card.addView(CardUi.groupLabel(this, L10n.s("1 · 选择原版 APK（如 1.9.2 原版）",
                "1 · Pick the original APK (e.g. 1.9.2)")));
        baseApkLabel = CardUi.text(this, baseApk == null
                ? L10n.s("未选择", "Not selected") : baseApk.getName(), 14, CardUi.SUB, false);
        card.addView(baseApkLabel);
        CardUi.margin(baseApkLabel, this, 18, 0, 18, 10);
        TextView btnBase = CardUi.button(this, L10n.s("选择原版 APK", "Choose original APK"), false);
        btnBase.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.setType("application/vnd.android.package-archive");
                startActivityForResult(i, REQ_BASE_APK);
            }
        });
        card.addView(btnBase);
        CardUi.margin(btnBase, this, 18, 4, 18, 14);
        card.addView(CardUi.dividerInset(this));
        card.addView(CardUi.groupLabel(this, L10n.s("2 · 选择补丁 zip（GitHub 下载的 MGCModpack-*.zip）",
                "2 · Pick the patch zip (MGCModpack-*.zip)")));
        patchZipLabel = CardUi.text(this, patchZip == null
                ? L10n.s("未选择", "Not selected") : patchZip.getName(), 14, CardUi.SUB, false);
        card.addView(patchZipLabel);
        CardUi.margin(patchZipLabel, this, 18, 0, 18, 10);
        TextView btnPatch = CardUi.button(this, L10n.s("选择补丁 zip", "Choose patch zip"), false);
        btnPatch.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.setType("application/zip");
                startActivityForResult(i, REQ_PATCH_ZIP);
            }
        });
        card.addView(btnPatch);
        CardUi.margin(btnPatch, this, 18, 4, 18, 14);
        card.addView(CardUi.dividerInset(this));
        TextView go = CardUi.button(this, L10n.s("开始合成并签名", "Build & sign"), true);
        go.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { runInstall(); }
        });
        card.addView(go);
        CardUi.margin(go, this, 18, 14, 18, 12);
        installBtn = CardUi.button(this, L10n.s("安装产物", "Install output"), false);
        installBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { installOutput(); }
        });
        card.addView(installBtn);
        CardUi.margin(installBtn, this, 18, 0, 18, 18);
        col.addView(card, CardUi.cardLp(this));
        updateInstallButtonState();

        LinearLayout logCard = CardUi.card(this);
        logCard.addView(CardUi.groupLabel(this, L10n.s("执行日志", "Log")));
        installLog = CardUi.mono(this, L10n.s("等待操作…", "Waiting…"), 12, CardUi.SUB, false);
        installLog.setLineSpacing(CardUi.dp(this, 2), 1f);
        logCard.addView(installLog);
        CardUi.margin(installLog, this, 18, 0, 18, 16);
        col.addView(logCard, CardUi.cardLp(this));
    }

    private void fetchLatestRelease() {
        if (relVersion == null || relDetail == null || relBtn == null) return;
        final int seq = ++releaseSeq;
        releaseBusy = false;
        latestRelease = null;
        relVersion.setTextColor(CardUi.ACCENT);
        relVersion.setText(L10n.s("获取中…", "Loading…"));
        relDetail.setTextColor(CardUi.SUB);
        relDetail.setText(L10n.s("正在获取最新 Release…", "Fetching latest release…"));
        relBtn.setBackground(CardUi.roundStroke(this, CardUi.SOFT, 0xFFE4E7EB, 14));
        relBtn.setTextColor(CardUi.FAINT);
        relBtn.setText(L10n.s("获取中…", "Loading…"));
        LinksRepo.fetchLatestRelease(new LinksRepo.ReleaseCallback() {
            @Override public void onDone(final LinksRepo.ReleaseInfo info, final String error) {
                ui.post(new Runnable() {
                    @Override public void run() {
                        if (seq != releaseSeq || relVersion == null || relBtn == null) return;
                        if (error != null || info == null) {
                            relVersion.setTextColor(CardUi.BAD);
                            relVersion.setText(L10n.s("获取失败", "Failed"));
                            relDetail.setTextColor(CardUi.BAD);
                            relDetail.setText(error);
                            relBtn.setBackground(CardUi.roundStroke(MainActivity.this,
                                    CardUi.SOFT, 0xFFE4E7EB, 14));
                            relBtn.setTextColor(CardUi.BAD);
                            relBtn.setText(L10n.s("点击重试", "Tap to retry"));
                            return;
                        }
                        latestRelease = info;
                        getSharedPreferences("mgctoolbox", MODE_PRIVATE).edit()
                                .putString("last_release_tag", info.tag).apply();
                        updateInstallButtonState();
                        relVersion.setTextColor(CardUi.ACCENT);
                        relVersion.setText(info.tag);
                        relDetail.setTextColor(CardUi.SUB);
                        relDetail.setText(info.assetName + "  ·  " + fmtSize(info.assetSize)
                                + "\n" + L10n.s("点击按键下载并自动选中为补丁 zip",
                                "Tap the button to download and auto-select as patch zip"));
                        relBg.setProgress(0f);
                        relBtn.setBackground(relBg);
                        relBtn.setTextColor(0xFF0B5577);
                        relBtn.setText(L10n.s("下载最新补丁 zip", "Download latest patch zip"));
                    }
                });
            }
        });
    }

    private void startReleaseDownload() {
        if (latestRelease == null || latestRelease.assetUrl.length() == 0) return;
        if (!hasManageStorage()) {
            Toast.makeText(this, L10n.s("请先授予「所有文件访问权限」",
                    "Please grant All files access first"), Toast.LENGTH_LONG).show();
            ensurePermission();
            return;
        }
        final int seq = releaseSeq;
        releaseBusy = true;
        final File dir = downloadDir();
        dir.mkdirs();
        relBg.setProgress(0f);
        relBtn.setBackground(relBg);
        relBtn.setTextColor(0xFF0B5577);
        relBtn.setText(L10n.s("下载 0%", "Download 0%"));
        Toast.makeText(this, L10n.s("开始下载…", "Download started…"), Toast.LENGTH_SHORT).show();
        PackDownloader.download(latestRelease.assetUrl, dir, new PackDownloader.Callback() {
            @Override public void onProgress(final long done, final long total, final float fraction) {
                ui.post(new Runnable() {
                    @Override public void run() {
                        if (seq != releaseSeq || relBtn == null) return;
                        if (fraction >= 0f) {
                            relBg.setProgress(fraction);
                            relBtn.setText(L10n.s("下载 ", "Download ") + ((int) (fraction * 100)) + "%");
                        } else {
                            relBtn.setText(L10n.s("下载中…", "Downloading…"));
                        }
                    }
                });
            }

            @Override public void onDone(final boolean ok, final String message, final String path) {
                if (ok && path != null && path.length() > 0) {
                    patchZip = new File(path);
                }
                ui.post(new Runnable() {
                    @Override public void run() {
                        if (ok && patchZip != null && patchZipLabel != null) {
                            patchZipLabel.setText(patchZip.getName());
                        }
                        if (seq != releaseSeq || relBtn == null) return;
                        releaseBusy = false;
                        if (ok) {
                            relBg.setProgress(1f);
                            relBtn.setBackground(CardUi.roundStroke(MainActivity.this,
                                    CardUi.ACCENT_SOFT, CardUi.ACCENT_LINE, 14));
                            relBtn.setTextColor(CardUi.ACCENT);
                            relBtn.setText(L10n.s("已下载并选中", "Downloaded & selected"));
                            relDetail.setTextColor(CardUi.SUB);
                            relDetail.setText((patchZip == null ? "" : patchZip.getName() + "  ·  ")
                                    + L10n.s("已保存到 Toolbox/downloads，并已填入下方补丁 zip",
                                    "Saved to Toolbox/downloads and set as patch zip below"));
                        } else {
                            relBtn.setBackground(CardUi.roundStroke(MainActivity.this,
                                    CardUi.SOFT, 0xFFE4E7EB, 14));
                            relBtn.setTextColor(CardUi.BAD);
                            relBtn.setText(L10n.s("重试", "Retry"));
                        }
                        Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
                    }
                });
            }
        });
    }

    private String latestReleaseTag() {
        if (latestRelease != null && latestRelease.tag != null && latestRelease.tag.length() > 0) {
            return latestRelease.tag;
        }
        String t = getSharedPreferences("mgctoolbox", MODE_PRIVATE).getString("last_release_tag", "");
        return t == null ? "" : t;
    }

    /** 清空上一次的产物，避免重复生成/残留旧安装包。 */
    private void clearOutputDir(File dir) {
        if (dir == null) return;
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            deleteRecursive(f);
        }
    }

    /** 当前可安装的产物文件（按最新 Release 版本命名）；不存在返回 null。 */
    private File currentOutputApk() {
        if (lastOutputApk != null && lastOutputApk.exists() && lastOutputApk.isFile()) return lastOutputApk;
        String tag = latestReleaseTag();
        if (tag.length() == 0) return null;
        File f = new File(outputDir(), "MGCModpack-" + tag + ".apk");
        return f.exists() && f.isFile() ? f : null;
    }

    /** 有产物时「安装产物」按键显示冰蓝色背景，没有时恢复普通白底。 */
    private void updateInstallButtonState() {
        if (installBtn == null) return;
        boolean has = currentOutputApk() != null;
        if (has) {
            installBtn.setTextColor(0xFFFFFFFF);
            installBtn.setBackground(CardUi.round(this, CardUi.ACCENT, 16));
            installBtn.setElevation(CardUi.dp(this, 1.2f));
        } else {
            installBtn.setTextColor(CardUi.TEXT);
            installBtn.setBackground(CardUi.roundStroke(this, CardUi.CARD, 0xFFE3E7EC, 16));
            installBtn.setElevation(0f);
        }
    }

    /** 直接调用系统安装器安装 outputs/ 里最新的产物 APK。 */
    private void installOutput() {
        if (!hasManageStorage()) {
            Toast.makeText(this, L10n.s("请先授予「所有文件访问权限」",
                    "Please grant All files access first"), Toast.LENGTH_LONG).show();
            ensurePermission();
            return;
        }
        File target = currentOutputApk();
        if (target == null) {
            Toast.makeText(this, L10n.s("还没有可安装的产物，请先「开始合成并签名」",
                    "No output APK yet, build first"), Toast.LENGTH_LONG).show();
            return;
        }
        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
            new AlertDialog.Builder(this)
                    .setTitle(L10n.s("需要安装权限", "Install permission required"))
                    .setMessage(L10n.s("请允许本应用安装未知应用，然后再次点击「安装产物」。",
                            "Please allow installing unknown apps, then tap Install output again."))
                    .setPositiveButton(L10n.s("去设置", "Settings"), new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int w) {
                            try {
                                Intent i = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                        Uri.parse("package:" + getPackageName()));
                                startActivityForResult(i, REQ_INSTALL_PERMISSION);
                            } catch (Exception e) {
                                Toast.makeText(MainActivity.this, e.getMessage(), Toast.LENGTH_LONG).show();
                            }
                        }
                    })
                    .setNegativeButton(L10n.s("取消", "Cancel"), null)
                    .show();
            return;
        }
        try {
            Uri uri = ApkProvider.uriFor(this, target);
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) {
            Toast.makeText(this, L10n.s("打开安装器失败: ", "Failed to open installer: ") + e.getMessage(),
                    Toast.LENGTH_LONG).show();
        }
    }

    private void runInstall() {
        if (!hasManageStorage()) {
            Toast.makeText(this, L10n.s("请先授予「所有文件访问权限」",
                    "Please grant All files access first"), Toast.LENGTH_LONG).show();
            ensurePermission();
            return;
        }
        if (baseApk == null || patchZip == null) {
            Toast.makeText(this, L10n.s("请先选择原版 APK 和补丁 zip",
                    "Pick both the base APK and the patch zip first"), Toast.LENGTH_SHORT).show();
            return;
        }
        final String tag = latestReleaseTag();
        if (tag.length() == 0) {
            Toast.makeText(this, L10n.s("尚未获取到最新 Release 版本，请稍后重试",
                    "Latest release version not loaded yet, please try again"), Toast.LENGTH_LONG).show();
            fetchLatestRelease();
            return;
        }
        final File outDir = outputDir();
        clearOutputDir(outDir);
        outDir.mkdirs();
        // ★ 产物文件名跟随最新 Release 版本（如 MGCModpack-1.28.0-beta.5(159).apk）；每次生成前清空旧产物
        final File outApk = new File(outDir, "MGCModpack-" + tag + ".apk");
        lastOutputApk = null;
        updateInstallButtonState();
        final ProgressDialog pd = new ProgressDialog(this);
        pd.setMessage(L10n.s("正在合并并签名…", "Merging & signing…"));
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
                        if (result.ok) lastOutputApk = outApk;
                        updateInstallButtonState();
                        if (installLog != null) installLog.setText(result.message);
                        Toast.makeText(MainActivity.this, result.ok
                                        ? L10n.s("已输出: ", "Saved: ") + result.outPath
                                        : result.message,
                                Toast.LENGTH_LONG).show();
                    }
                });
            }
        }).start();
    }

    // ── 地图 / Mod tab：入口页 ──────────────────────────────────
    private void buildPackTab(LinearLayout col, final boolean isMod) {
        if (packSub == SUB_LOCAL) buildLocalPage(col, isMod);
        else if (packSub == SUB_CLOUD) buildCloudPage(col, isMod);
        else buildPackIndex(col, isMod);
    }

    private void buildPackIndex(LinearLayout col, final boolean isMod) {
        col.addView(CardUi.pageTitle(this, isMod ? L10n.s("Mod", "Mods") : L10n.s("地图", "Maps")));
        LinearLayout card = CardUi.card(this);
        final String kindName = isMod ? L10n.s("模组", "mods") : L10n.s("地图", "maps");
        LinearLayout rLocal = CardUi.row(this, Icons.FOLDER,
                isMod ? L10n.s("本地模组", "Local mods") : L10n.s("本地地图", "Local maps"),
                L10n.s("管理手机里已安装的 ", "Manage installed ") + kindName
                        + L10n.s("（开关启用状态）", " (enable / disable)"),
                true, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        packSub = SUB_LOCAL;
                        renderContent();
                    }
                });
        card.addView(rLocal);
        card.addView(CardUi.divider(this));
        LinearLayout rCloud = CardUi.row(this, Icons.CLOUD,
                isMod ? L10n.s("云端模组", "Cloud mods") : L10n.s("云端地图", "Cloud maps"),
                L10n.s("从 GitHub Pages 拉取链接列表，在线下载 ", "Link list from GitHub Pages, download ")
                        + kindName,
                true, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        packSub = SUB_CLOUD;
                        renderContent();
                    }
                });
        card.addView(rCloud);
        col.addView(card, CardUi.cardLp(this));

        TextView hint = CardUi.text(this,
                isMod ? L10n.s("提示：模组开关互相独立；修改后需重新进入游戏生效。",
                        "Mods can be toggled independently. Restart the game to apply.")
                        : L10n.s("提示：只有文件夹地图互斥，开启一个会自动关闭其它文件夹地图；地图包开关互相独立。",
                        "Only folder maps are mutually exclusive; map packages can be toggled independently."),
                12, CardUi.FAINT, false);
        hint.setLineSpacing(CardUi.dp(this, 2), 1f);
        hint.setPadding(CardUi.dp(this, 6), CardUi.dp(this, 2),
                CardUi.dp(this, 6), 0);
        col.addView(hint);
    }

    // ── 本地地图 / 本地模组页 ────────────────────────────────────
    private void buildLocalPage(LinearLayout col, final boolean isMod) {
        col.addView(buildSubHeader(
                isMod ? L10n.s("本地模组", "Local mods") : L10n.s("本地地图", "Local maps"),
                new Runnable() {
                    @Override public void run() {
                        packSub = SUB_INDEX;
                        renderContent();
                    }
                }));

        final String dirName = isMod ? "Mods" : "Maps";
        final String packExt = isMod ? ".modpack" : ".mappack";
        final String stateFile = isMod ? "Mods/ModpackState/ModpackState.xml"
                : "Maps/MapPackState/MapPackState.xml";

        if (selectMode) {
            // 多选操作条
            LinearLayout bar = new LinearLayout(this);
            bar.setOrientation(LinearLayout.HORIZONTAL);
            bar.setGravity(Gravity.CENTER_VERTICAL);
            bar.setBackground(CardUi.round(this, CardUi.CARD, 20));
            bar.setElevation(CardUi.dp(this, 1.5f));
            bar.setPadding(CardUi.dp(this, 18), CardUi.dp(this, 10),
                    CardUi.dp(this, 12), CardUi.dp(this, 10));
            TextView count = CardUi.text(this,
                    L10n.s("已选 ", "Selected ") + selectedPaths.size() + L10n.s(" 项", ""),
                    15f, CardUi.TEXT, true);
            bar.addView(count, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            TextView btnAll = CardUi.smallButton(this, L10n.s("全选", "All"), false);
            btnAll.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    selectAllInLocal(dirName, packExt);
                }
            });
            bar.addView(btnAll);
            TextView btnDel = CardUi.smallButton(this, L10n.s("删除", "Delete"), false);
            btnDel.setTextColor(CardUi.BAD);
            btnDel.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { confirmDeleteSelected(); }
            });
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            dlp.leftMargin = CardUi.dp(this, 8);
            bar.addView(btnDel, dlp);
            TextView btnCancel = CardUi.smallButton(this, L10n.s("取消", "Cancel"), false);
            btnCancel.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    selectMode = false;
                    selectedPaths.clear();
                    renderContent();
                }
            });
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            clp.leftMargin = CardUi.dp(this, 8);
            bar.addView(btnCancel, clp);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            blp.bottomMargin = CardUi.dp(this, 14);
            col.addView(bar, blp);
        } else {
            // 顶部大圆角导入按键
            TextView importBtn = CardUi.bigButton(this,
                    isMod ? L10n.s("导入模组文件（.modpack）", "Import mod file (.modpack)")
                            : L10n.s("导入地图文件（.mappack / .zip）", "Import map file (.mappack / .zip)"), true);
            importBtn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    startImportPicker(isMod);
                }
            });
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            ilp.bottomMargin = CardUi.dp(this, 14);
            col.addView(importBtn, ilp);
        }

        LinearLayout packCard = CardUi.card(this);
        packCard.addView(CardUi.groupLabel(this, L10n.s("整包 (", "Packages (") + packExt + ")"));
        mapList = new LinearLayout(this);
        mapList.setOrientation(LinearLayout.VERTICAL);
        packCard.addView(mapList);
        col.addView(packCard, CardUi.cardLp(this));

        LinearLayout dirCard = CardUi.card(this);
        dirCard.addView(CardUi.groupLabel(this, L10n.s("文件夹包", "Folder packs")));
        modList = new LinearLayout(this);
        modList.setOrientation(LinearLayout.VERTICAL);
        dirCard.addView(modList);
        col.addView(dirCard, CardUi.cardLp(this));

        TextView refresh = CardUi.button(this, L10n.s("刷新列表", "Refresh"), false);
        refresh.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { renderPacks(isMod, dirName, packExt, stateFile); }
        });
        col.addView(refresh);

        renderPacks(isMod, dirName, packExt, stateFile);
    }

    private boolean isPackEntry(File f, String packExt) {
        String name = f.getName();
        String low = name.toLowerCase(Locale.US);
        if (f.isFile() && low.endsWith(packExt)) return true;
        if (f.isDirectory() && !name.equals("Cache") && !name.equals("DecryptedCache")
                && !name.equals("ModpackState") && !name.equals("MapPackState")
                && !name.equals("keys")) return true;
        return false;
    }

    private void selectAllInLocal(String dirName, String packExt) {
        File dir = new File(dataRoot(), dirName);
        File[] files = dir.listFiles();
        selectedPaths.clear();
        if (files != null) {
            for (File f : files) {
                if (isPackEntry(f, packExt)) selectedPaths.add(f.getAbsolutePath());
            }
        }
        renderContent();
    }

    private void toggleSelected(File f) {
        String path = f.getAbsolutePath();
        if (selectedPaths.contains(path)) selectedPaths.remove(path);
        else selectedPaths.add(path);
        if (selectedPaths.isEmpty()) selectMode = false;
        renderContent();
    }

    private void confirmDeleteSelected() {
        final List<File> targets = new ArrayList<File>();
        for (String p : selectedPaths) {
            File f = new File(p);
            if (f.exists()) targets.add(f);
        }
        if (targets.isEmpty()) {
            selectMode = false;
            selectedPaths.clear();
            renderContent();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(L10n.s("删除所选", "Delete selected"))
                .setMessage(L10n.s("确定删除 ", "Delete ") + targets.size() + L10n.s(" 项？", " item(s)?"))
                .setPositiveButton(L10n.s("删除", "Delete"), new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        Toast.makeText(MainActivity.this, L10n.s("正在删除…", "Deleting…"),
                                Toast.LENGTH_SHORT).show();
                        final int[] fail = { 0 };
                        new Thread(new Runnable() {
                            public void run() {
                                for (File f : targets) {
                                    if (!deleteRecursive(f)) fail[0]++;
                                }
                                ui.post(new Runnable() {
                                    public void run() {
                                        Toast.makeText(MainActivity.this,
                                                fail[0] == 0 ? L10n.s("已删除", "Deleted")
                                                        : L10n.s("部分删除失败", "Some deletions failed"),
                                                Toast.LENGTH_LONG).show();
                                        selectMode = false;
                                        selectedPaths.clear();
                                        renderContent();
                                    }
                                });
                            }
                        }, "mgc-delete").start();
                    }
                })
                .setNegativeButton(L10n.s("取消", "Cancel"), null)
                .show();
    }

    private boolean deleteRecursive(File f) {
        if (f.isDirectory()) {
            File[] children = f.listFiles();
            if (children != null) {
                for (File c : children) {
                    if (!deleteRecursive(c)) return false;
                }
            }
        }
        return f.delete();
    }

    private void startImportPicker(boolean isMod) {
        if (!hasManageStorage()) {
            Toast.makeText(this, L10n.s("请先授予「所有文件访问权限」",
                    "Please grant All files access first"), Toast.LENGTH_LONG).show();
            ensurePermission();
            return;
        }
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        startActivityForResult(i, isMod ? REQ_IMPORT_MOD : REQ_IMPORT_MAP);
    }

    private void handleImport(Uri uri, final boolean isMod) {
        String name = displayName(uri);
        if (name == null || name.length() == 0) {
            Toast.makeText(this, L10n.s("无法读取文件名", "Cannot read file name"), Toast.LENGTH_LONG).show();
            return;
        }
        String low = name.toLowerCase(Locale.US);
        if (isMod) {
            if (!low.endsWith(".modpack")) {
                Toast.makeText(this, L10n.s("请选择 .modpack 文件", "Please choose a .modpack file"),
                        Toast.LENGTH_LONG).show();
                return;
            }
        } else {
            if (low.endsWith(".zip")) {
                importZipMap(uri, name);
                return;
            }
            if (!low.endsWith(".mappack")) {
                Toast.makeText(this, L10n.s("请选择 .mappack 或 .zip 文件",
                        "Please choose a .mappack or .zip file"), Toast.LENGTH_LONG).show();
                return;
            }
        }
        final File destDir = new File(dataRoot(), isMod ? "Mods" : "Maps");
        destDir.mkdirs();
        final File dest = new File(destDir, name);
        if (dest.exists()) {
            new AlertDialog.Builder(this)
                    .setTitle(L10n.s("目标已存在", "Already exists"))
                    .setMessage(L10n.s("覆盖 ", "Overwrite ") + name + " ?")
                    .setPositiveButton(L10n.s("覆盖", "Overwrite"), new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int w) {
                            doImportUri(uri, dest, isMod);
                        }
                    })
                    .setNegativeButton(L10n.s("取消", "Cancel"), null)
                    .show();
        } else {
            doImportUri(uri, dest, isMod);
        }
    }

    private String stripZipExt(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    private String sanitizeFolderName(String name) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < name.length(); i++) {
            char ch = name.charAt(i);
            if (ch == '/' || ch == '\\' || ch == ':' || ch == '*' || ch == '?' || ch == '"'
                    || ch == '<' || ch == '>' || ch == '|' || ch < 32) sb.append('_');
            else sb.append(ch);
        }
        String out = sb.toString().trim();
        while (out.startsWith(".")) out = out.substring(1);
        return out.length() == 0 ? "map" : out;
    }

    /** 导入地图 zip：先缓存到 cache，探测根目录，再解压到 Maps/<地图名>/（与文件夹地图一致）。 */
    private void importZipMap(final Uri uri, final String displayName) {
        Toast.makeText(this, L10n.s("正在解压地图…", "Extracting map…"), Toast.LENGTH_SHORT).show();
        final File cacheZip = new File(getCacheDir(), "import_map_" + System.currentTimeMillis() + ".zip");
        new Thread(new Runnable() {
            public void run() {
                try {
                    InputStream in = getContentResolver().openInputStream(uri);
                    if (in == null) throw new Exception("openInputStream null");
                    OutputStream os = new FileOutputStream(cacheZip);
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = in.read(buf)) != -1) os.write(buf, 0, n);
                    os.close();
                    in.close();

                    ZipFile zf = new ZipFile(cacheZip);
                    ArrayList<String> names = new ArrayList<String>();
                    java.util.Enumeration<? extends ZipEntry> en = zf.entries();
                    while (en.hasMoreElements()) {
                        ZipEntry e = en.nextElement();
                        if (e.isDirectory()) continue;
                        String ename = e.getName().replace('\\', '/');
                        if (ename.startsWith("__MACOSX/") || ename.startsWith("/") || ename.contains("..")) continue;
                        names.add(ename);
                    }
                    zf.close();
                    if (names.isEmpty()) throw new Exception(L10n.s("zip 里没有文件", "empty zip"));

                    String top = null;
                    boolean singleTop = true;
                    for (String ename : names) {
                        int slash = ename.indexOf('/');
                        if (slash <= 0) { singleTop = false; break; }
                        String t = ename.substring(0, slash);
                        if (top == null) top = t;
                        else if (!top.equals(t)) { singleTop = false; break; }
                    }
                    final String prefix = singleTop && top != null ? top + "/" : "";
                    final String folderName = sanitizeFolderName(
                            singleTop && top != null ? top : stripZipExt(displayName));
                    final File mapsDir = new File(dataRoot(), "Maps");
                    final File target = new File(mapsDir, folderName);
                    ui.post(new Runnable() {
                        public void run() {
                            if (target.exists()) {
                                new AlertDialog.Builder(MainActivity.this)
                                        .setTitle(L10n.s("地图已存在", "Map already exists"))
                                        .setMessage(L10n.s("覆盖 ", "Overwrite ") + folderName + " ?")
                                        .setPositiveButton(L10n.s("覆盖", "Overwrite"),
                                                new DialogInterface.OnClickListener() {
                                                    @Override public void onClick(DialogInterface d, int w) {
                                                        doExtractZipMap(cacheZip, prefix, target);
                                                    }
                                                })
                                        .setNegativeButton(L10n.s("取消", "Cancel"), null)
                                        .show();
                            } else {
                                doExtractZipMap(cacheZip, prefix, target);
                            }
                        }
                    });
                } catch (Exception e) {
                    cacheZip.delete();
                    final String msg = e.getMessage();
                    ui.post(new Runnable() {
                        public void run() {
                            Toast.makeText(MainActivity.this,
                                    L10n.s("解压失败: ", "Extract failed: ") + msg, Toast.LENGTH_LONG).show();
                        }
                    });
                }
            }
        }, "mgc-zip-probe").start();
    }

    private void doExtractZipMap(final File zipFile, final String prefix, final File target) {
        new Thread(new Runnable() {
            public void run() {
                boolean ok2 = false;
                String err2 = null;
                try {
                    if (target.exists()) deleteRecursive(target);
                    if (!target.mkdirs()) throw new Exception("mkdirs failed");
                    String basePath = target.getCanonicalPath();
                    ZipFile zf = new ZipFile(zipFile);
                    java.util.Enumeration<? extends ZipEntry> en = zf.entries();
                    byte[] buf = new byte[65536];
                    while (en.hasMoreElements()) {
                        ZipEntry e = en.nextElement();
                        if (e.isDirectory()) continue;
                        String ename = e.getName().replace('\\', '/');
                        if (ename.startsWith("__MACOSX/")) continue;
                        if (!ename.startsWith(prefix)) continue;
                        String rel = ename.substring(prefix.length());
                        if (rel.length() == 0 || rel.contains("..") || rel.startsWith("/")) continue;
                        File out = new File(target, rel);
                        if (!out.getCanonicalPath().startsWith(basePath)) continue;
                        File parent = out.getParentFile();
                        if (parent != null) parent.mkdirs();
                        InputStream in = zf.getInputStream(e);
                        OutputStream os = new FileOutputStream(out);
                        int n;
                        while ((n = in.read(buf)) != -1) os.write(buf, 0, n);
                        os.close();
                        in.close();
                    }
                    zf.close();
                    // 文件夹地图互斥：开启刚导入的文件夹地图，关闭其它文件夹地图
                    disableOtherFolderMaps(target);
                    PackState.set(new File(target, target.getName() + ".xml"), "WillBeEnabled", true);
                    ok2 = true;
                } catch (Exception e) {
                    ok2 = false;
                    err2 = e.getMessage();
                }
                final boolean ok = ok2;
                final String err = err2;
                zipFile.delete();
                ui.post(new Runnable() {
                    public void run() {
                        if (ok) {
                            Toast.makeText(MainActivity.this,
                                    L10n.s("已导入地图文件夹: ", "Map folder imported: ") + target.getName(),
                                    Toast.LENGTH_LONG).show();
                        } else {
                            Toast.makeText(MainActivity.this,
                                    L10n.s("解压失败: ", "Extract failed: ") + err, Toast.LENGTH_LONG).show();
                        }
                        if (tab == TAB_MAP && packSub == SUB_LOCAL) renderContent();
                    }
                });
            }
        }, "mgc-zip-extract").start();
    }

    private void doImportUri(final Uri uri, final File dest, final boolean isMod) {
        Toast.makeText(this, L10n.s("正在导入…", "Importing…"), Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            public void run() {
                boolean ok2 = false;
                String err2 = null;
                try {
                    File parent = dest.getParentFile();
                    if (parent != null) parent.mkdirs();
                    File part = new File(parent, dest.getName() + ".part");
                    InputStream in = getContentResolver().openInputStream(uri);
                    if (in == null) throw new Exception("openInputStream null");
                    OutputStream os = new FileOutputStream(part);
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = in.read(buf)) != -1) os.write(buf, 0, n);
                    os.close();
                    in.close();
                    if (dest.exists()) dest.delete();
                    if (!part.renameTo(dest)) throw new Exception("rename failed");
                    ok2 = true;
                } catch (Exception e) {
                    ok2 = false;
                    err2 = e.getMessage();
                }
                final boolean ok = ok2;
                final String err = err2;
                ui.post(new Runnable() {
                    public void run() {
                        if (ok) {
                            Toast.makeText(MainActivity.this,
                                    (isMod ? L10n.s("已导入模组: ", "Mod imported: ")
                                            : L10n.s("已导入地图: ", "Map imported: ")) + dest.getName(),
                                    Toast.LENGTH_LONG).show();
                        } else {
                            Toast.makeText(MainActivity.this,
                                    L10n.s("导入失败: ", "Import failed: ") + err, Toast.LENGTH_LONG).show();
                        }
                        if ((tab == TAB_MAP || tab == TAB_MOD) && packSub == SUB_LOCAL
                                && (tab == TAB_MOD) == isMod) {
                            renderContent();
                        }
                    }
                });
            }
        }, "mgc-import").start();
    }

    private String displayName(Uri uri) {
        Cursor c = null;
        try {
            c = getContentResolver().query(uri, new String[] { OpenableColumns.DISPLAY_NAME },
                    null, null, null);
            if (c != null && c.moveToFirst()) {
                int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) {
                    String n = c.getString(idx);
                    if (n != null && n.length() > 0) return n;
                }
            }
        } catch (Exception ignored) {
            // 查询失败退回 URI 路径
        } finally {
            if (c != null) c.close();
        }
        String p = uri.getLastPathSegment();
        if (p == null) return null;
        int slash = p.lastIndexOf('/');
        return slash >= 0 ? p.substring(slash + 1) : p;
    }

    private void renderPacks(final boolean isMod, final String dirName, final String packExt,
                             final String stateRel) {
        if (mapList == null || modList == null) return;
        mapList.removeAllViews();
        modList.removeAllViews();
        final File dir = new File(dataRoot(), dirName);
        final File stateXml = new File(dataRoot(), stateRel);
        final Map<String, String> state = PackState.read(stateXml);

        if (!dir.exists() || !dir.isDirectory()) {
            TextView empty = CardUi.text(this,
                    L10n.s("目录不存在: ", "Directory not found: ") + dir.getAbsolutePath(),
                    13, CardUi.FAINT, false);
            empty.setPadding(CardUi.dp(this, 18), CardUi.dp(this, 4),
                    CardUi.dp(this, 18), CardUi.dp(this, 16));
            mapList.addView(empty);
            return;
        }
        File[] files = dir.listFiles();
        if (files == null || files.length == 0) {
            mapList.addView(emptyText(L10n.s("（空目录）", "(empty)")));
            return;
        }
        Arrays.sort(files, new Comparator<File>() {
            @Override public int compare(File a, File b) { return a.getName().compareTo(b.getName()); }
        });

        int packCount = 0, dirCount = 0;
        for (final File f : files) {
            String name = f.getName();
            String low = name.toLowerCase(Locale.US);
            if (f.isFile() && low.endsWith(packExt)) {
                final PackInfo.Info info = PackInfo.read(f);
                final String key = info.name;
                boolean on = PackState.enabled(state, key, true);
                String sub = "v" + info.version + " · " + (f.length() / 1024) + " KB";
                final LinearLayout row = CardUi.switchRow(this, name, sub, on, null);
                Runnable action;
                if (isMod) {
                    action = new Runnable() {
                        public void run() {
                            boolean now = !PackState.enabled(PackState.read(stateXml), key, true);
                            PackState.set(stateXml, key, now);
                            CardUi.styleSwitch((TextView) row.getTag(), now);
                        }
                    };
                } else {
                    action = new Runnable() {
                        public void run() {
                            boolean now = !PackState.enabled(PackState.read(stateXml), key, true);
                            PackState.set(stateXml, key, now);
                            renderPacks(false, "Maps", ".mappack",
                                    "Maps/MapPackState/MapPackState.xml");
                        }
                    };
                }
                attachPackRow(row, f, action);
                if (packCount > 0) mapList.addView(CardUi.dividerInset(this));
                mapList.addView(row);
                packCount++;
            } else if (f.isDirectory()
                    && !name.equals("Cache") && !name.equals("DecryptedCache")
                    && !name.equals("ModpackState") && !name.equals("MapPackState")
                    && !name.equals("keys")) {
                final File selfXml = new File(f, name + ".xml");
                boolean on = PackState.enabled(PackState.read(selfXml), "WillBeEnabled", true);
                String sub = L10n.s("文件夹 · ", "Folder · ") + countFiles(f) + L10n.s(" 项", " items");
                final LinearLayout row = CardUi.switchRow(this, name, sub, on, null);
                Runnable action;
                if (isMod) {
                    action = new Runnable() {
                        public void run() {
                            boolean now = !PackState.enabled(PackState.read(selfXml), "WillBeEnabled", true);
                            PackState.set(selfXml, "WillBeEnabled", now);
                            CardUi.styleSwitch((TextView) row.getTag(), now);
                        }
                    };
                } else {
                    action = new Runnable() {
                        public void run() {
                            boolean now = !PackState.enabled(PackState.read(selfXml),
                                    "WillBeEnabled", true);
                            if (now) disableOtherFolderMaps(f);
                            PackState.set(selfXml, "WillBeEnabled", now);
                            renderPacks(false, "Maps", ".mappack",
                                    "Maps/MapPackState/MapPackState.xml");
                        }
                    };
                }
                attachPackRow(row, f, action);
                if (dirCount > 0) modList.addView(CardUi.dividerInset(this));
                modList.addView(row);
                dirCount++;
            }
        }
        if (packCount == 0) mapList.addView(emptyText(L10n.s("（无整包）", "(no packages)")));
        if (dirCount == 0) modList.addView(emptyText(L10n.s("（无文件夹包）", "(no folder packs)")));
    }

    /** 行点击：普通模式切换开关/选择开关；多选模式切换勾选。长按进入/退出多选。 */
    private void attachPackRow(final LinearLayout row, final File f, final Runnable toggleAction) {
        final String path = f.getAbsolutePath();
        boolean selected = selectMode && selectedPaths.contains(path);
        if (selected) {
            row.setBackground(CardUi.round(this, 0xFFDFF3FC, 0f));
        } else {
            row.setBackground(CardUi.tapBg(this, 0f));
        }
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (selectMode) {
                    toggleSelected(f);
                    return;
                }
                toggleAction.run();
            }
        });
        row.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                if (!selectMode) {
                    selectMode = true;
                    selectedPaths.clear();
                    selectedPaths.add(path);
                    renderContent();
                } else {
                    toggleSelected(f);
                }
                return true;
            }
        });
    }

    private TextView emptyText(String s) {
        TextView empty = CardUi.text(this, s, 13, CardUi.FAINT, false);
        empty.setPadding(CardUi.dp(this, 18), CardUi.dp(this, 4),
                CardUi.dp(this, 18), CardUi.dp(this, 16));
        return empty;
    }

    /** 文件夹地图互斥：开启目标文件夹地图前，把其它文件夹地图置 0（整包地图不互斥）。 */
    private void disableOtherFolderMaps(File target) {
        File mapsDir = new File(dataRoot(), "Maps");
        File[] dirs = mapsDir.listFiles();
        if (dirs == null) return;
        for (File d : dirs) {
            if (!d.isDirectory() || d.equals(target)) continue;
            String n = d.getName();
            if (n.equals("Cache") || n.equals("DecryptedCache")
                    || n.equals("ModpackState") || n.equals("MapPackState")
                    || n.equals("keys")) continue;
            File selfXml = new File(d, n + ".xml");
            if (selfXml.exists()) PackState.set(selfXml, "WillBeEnabled", false);
        }
    }

    private int countFiles(File dir) {
        File[] fs = dir.listFiles();
        return fs == null ? 0 : fs.length;
    }

    // ── 云端地图 / 云端模组：GitHub Pages 链接列表 ───────────────
    private void buildCloudPage(LinearLayout col, final boolean isMod) {
        col.addView(buildSubHeader(
                isMod ? L10n.s("云端模组", "Cloud mods") : L10n.s("云端地图", "Cloud maps"),
                new Runnable() {
                    @Override public void run() {
                        packSub = SUB_INDEX;
                        renderContent();
                    }
                }));

        LinearLayout card = CardUi.card(this);
        card.addView(CardUi.groupLabel(this,
                L10n.s("GitHub Pages 链接列表", "GitHub Pages links")));
        cloudList = new LinearLayout(this);
        cloudList.setOrientation(LinearLayout.VERTICAL);
        card.addView(cloudList);
        cloudStatus = statusText(L10n.s("正在获取链接列表…", "Loading links…"), CardUi.SUB);
        cloudList.addView(cloudStatus);
        col.addView(card, CardUi.cardLp(this));

        TextView refresh = CardUi.button(this, L10n.s("刷新链接列表", "Refresh links"), false);
        refresh.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { loadLinks(isMod); }
        });
        col.addView(refresh);

        loadLinks(isMod);
    }

    private TextView statusText(String s, int color) {
        TextView t = CardUi.text(this, s, 13, color, false);
        t.setLineSpacing(CardUi.dp(this, 2), 1f);
        t.setPadding(CardUi.dp(this, 18), CardUi.dp(this, 4),
                CardUi.dp(this, 18), CardUi.dp(this, 16));
        return t;
    }

    private void loadLinks(final boolean isMod) {
        if (cloudList == null) return;
        final int seq = ++linksSeq;
        cloudList.removeAllViews();
        cloudStatus = statusText(L10n.s("正在获取链接列表…", "Loading links…"), CardUi.SUB);
        cloudList.addView(cloudStatus);
        LinksRepo.fetchLinks(isMod ? "mod" : "map", new LinksRepo.ListCallback() {
            @Override public void onDone(final List<LinksRepo.Link> list, final String error) {
                ui.post(new Runnable() {
                    @Override public void run() {
                        if (seq != linksSeq || cloudList == null) return;
                        cloudList.removeAllViews();
                        if (error != null || list == null) {
                            cloudStatus = statusText(L10n.s("获取失败: ", "Failed: ") + error, CardUi.BAD);
                            cloudList.addView(cloudStatus);
                            return;
                        }
                        if (list.isEmpty()) {
                            cloudStatus = statusText(L10n.s("暂无云端链接", "No cloud links"), CardUi.FAINT);
                            cloudList.addView(cloudStatus);
                            return;
                        }
                        for (int i = 0; i < list.size(); i++) {
                            if (i > 0) cloudList.addView(CardUi.divider(MainActivity.this));
                            cloudList.addView(buildLinkRow(list.get(i)));
                        }
                    }
                });
            }
        });
    }

    private LinearLayout buildLinkRow(final LinksRepo.Link l) {
        boolean netdisk = "netdisk".equals(l.category);
        int icon = netdisk ? Icons.GLOBE : Icons.CLOUD;
        String title = l.title;
        if (l.version != null && l.version.length() > 0) title += "  v" + l.version;
        StringBuilder sub = new StringBuilder();
        String tag;
        if (netdisk) tag = L10n.s("网盘链接", "Netdisk link");
        else if ("community".equals(l.category)) tag = L10n.s("社区", "Community");
        else tag = L10n.s("官方", "Official");
        sub.append(tag);
        if (l.author != null && l.author.length() > 0) sub.append(" · ").append(l.author);
        if (l.sizeText != null && l.sizeText.length() > 0) sub.append(" · ").append(l.sizeText);
        else if (l.size > 0) sub.append(" · ").append(fmtSize(l.size));
        if (l.code != null && l.code.length() > 0) {
            sub.append("\n").append(L10n.s("提取码: ", "Code: ")).append(l.code);
        }
        if (l.desc != null && l.desc.length() > 0) {
            sub.append("\n").append(l.desc);
        }

        final LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(CardUi.dp(this, 18), CardUi.dp(this, 14),
                CardUi.dp(this, 14), CardUi.dp(this, 14));

        IconView ic = new IconView(this, icon, CardUi.ICON);
        ic.setBoxRatio(0.78f);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                CardUi.dp(this, 24), CardUi.dp(this, 24));
        ilp.rightMargin = CardUi.dp(this, 14);
        row.addView(ic, ilp);

        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.VERTICAL);
        mid.addView(CardUi.text(this, title, 15.5f, CardUi.TEXT, true));
        TextView s = CardUi.text(this, sub.toString(), 12.5f, CardUi.SUB, false);
        s.setPadding(0, CardUi.dp(this, 3), 0, 0);
        s.setLineSpacing(CardUi.dp(this, 2), 1f);
        mid.addView(s);
        row.addView(mid, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        final String url = l.url;
        final TextView action = new TextView(this);
        action.setTextSize(13);
        action.setTypeface(Typeface.DEFAULT_BOLD);
        action.setGravity(Gravity.CENTER);
        action.setPadding(CardUi.dp(this, 12), CardUi.dp(this, 9),
                CardUi.dp(this, 12), CardUi.dp(this, 9));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        alp.leftMargin = CardUi.dp(this, 10);
        row.addView(action, alp);

        boolean direct = isDirectDownload(url);
        if (direct) {
            final ProgressBg bg = new ProgressBg(CardUi.dp(this, 14),
                    0xFFDDF2FB, 0xFF5BC8F0, 0xFFA6D9EF, CardUi.dp(this, 1));
            action.setText(L10n.s("下载", "Download"));
            action.setTextColor(0xFF0B5577);
            action.setBackground(bg);
            View.OnClickListener click = new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (Boolean.TRUE.equals(action.getTag())) return;
                    startDirectDownload(url, action, bg);
                }
            };
            action.setOnClickListener(click);
            row.setOnClickListener(click);
        } else {
            action.setText(L10n.s("浏览器", "Browser"));
            action.setTextColor(CardUi.TEXT);
            action.setBackground(CardUi.roundStroke(this, CardUi.CARD, 0xFFE3E7EC, 14));
            View.OnClickListener click = new View.OnClickListener() {
                @Override public void onClick(View v) { openInBrowser(url); }
            };
            action.setOnClickListener(click);
            row.setOnClickListener(click);
        }
        row.setBackground(CardUi.tapBg(this, 0f));
        row.setClickable(true);
        row.setFocusable(true);
        return row;
    }

    /** 根据 URL 后缀判断是否可直接下载（否则交给系统浏览器打开）。 */
    private boolean isDirectDownload(String url) {
        if (url == null) return false;
        String u = url;
        int q = u.indexOf('?');
        if (q >= 0) u = u.substring(0, q);
        int h = u.indexOf('#');
        if (h >= 0) u = u.substring(0, h);
        u = u.toLowerCase(Locale.US);
        return u.endsWith(".modpack") || u.endsWith(".mappack") || u.endsWith(".zip")
                || u.endsWith(".apk") || u.endsWith(".rar") || u.endsWith(".7z");
    }

    private void openInBrowser(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            Toast.makeText(this, L10n.s("没有可用的浏览器", "No browser available"),
                    Toast.LENGTH_LONG).show();
        }
    }

    /** 直链下载：按键背景作为从左到右的冰蓝进度条，下载保存到 Toolbox/downloads。 */
    private void startDirectDownload(final String url, final TextView btn, final ProgressBg bg) {
        if (!hasManageStorage()) {
            Toast.makeText(this, L10n.s("请先授予「所有文件访问权限」",
                    "Please grant All files access first"), Toast.LENGTH_LONG).show();
            ensurePermission();
            return;
        }
        final File dir = downloadDir();
        dir.mkdirs();
        btn.setTag(Boolean.TRUE);
        bg.setProgress(0f);
        btn.setBackground(bg);
        btn.setTextColor(0xFF0B5577);
        btn.setText(L10n.s("下载 0%", "0%"));
        Toast.makeText(this, L10n.s("开始下载…", "Download started…"), Toast.LENGTH_SHORT).show();
        PackDownloader.download(url, dir, new PackDownloader.Callback() {
            @Override public void onProgress(final long done, final long total, final float fraction) {
                ui.post(new Runnable() {
                    @Override public void run() {
                        if (!Boolean.TRUE.equals(btn.getTag())) return;
                        if (fraction >= 0f) {
                            bg.setProgress(fraction);
                            btn.setText(L10n.s("下载 ", "Download ") + ((int) (fraction * 100)) + "%");
                        } else {
                            btn.setText(L10n.s("下载中…", "Downloading…"));
                        }
                    }
                });
            }

            @Override public void onDone(final boolean ok, final String message, final String path) {
                ui.post(new Runnable() {
                    @Override public void run() {
                        btn.setTag(null);
                        if (ok) {
                            bg.setProgress(1f);
                            btn.setBackground(CardUi.roundStroke(MainActivity.this,
                                    CardUi.ACCENT_SOFT, CardUi.ACCENT_LINE, 14));
                            btn.setTextColor(CardUi.ACCENT);
                            btn.setText(L10n.s("已下载", "Downloaded"));
                        } else {
                            btn.setBackground(CardUi.roundStroke(MainActivity.this,
                                    CardUi.SOFT, 0xFFE4E7EB, 14));
                            btn.setTextColor(CardUi.BAD);
                            btn.setText(L10n.s("重试", "Retry"));
                        }
                        Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
                    }
                });
            }
        });
    }

    private String fmtSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        double k = bytes / 1024.0;
        if (k < 1024) return String.format(Locale.US, "%.1f KB", k);
        return String.format(Locale.US, "%.2f MB", k / 1024.0);
    }

    // ── 设置 tab ──────────────────────────────────────────────────
    private void buildSettings(LinearLayout col) {
        if (settingsSub == 1) buildLanguagePage(col);
        else if (settingsSub == 2) buildFilesPage(col);
        else if (settingsSub == 3) buildAboutPage(col);
        else if (settingsSub == 4) buildUpdatePage(col);
        else buildSettingsIndex(col);
    }

    private void buildSettingsIndex(LinearLayout col) {
        col.addView(CardUi.pageTitle(this, L10n.s("设置", "Settings")));
        LinearLayout card = CardUi.card(this);
        LinearLayout fileRow = CardUi.row(this, Icons.FOLDER,
                L10n.s("文件", "Files"),
                fileSummary(), true, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        settingsSub = 2;
                        renderContent();
                    }
                });
        card.addView(fileRow);
        card.addView(CardUi.divider(this));
        LinearLayout langRow = CardUi.row(this, Icons.GLOBE,
                L10n.s("语言 · Language", "Language"),
                languageSummary(), true, new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        settingsSub = 1;
                        renderContent();
                    }
                });
        card.addView(langRow);
        card.addView(CardUi.divider(this));
        LinearLayout updateRow = CardUi.row(this, Icons.DOWNLOAD,
                L10n.s("更新", "Update"),
                L10n.s("自动更新提醒与手动更新", "Auto update reminder & manual update"), true,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        settingsSub = 4;
                        renderContent();
                    }
                });
        card.addView(updateRow);
        card.addView(CardUi.divider(this));
        LinearLayout aboutRow = CardUi.row(this, Icons.INFO,
                L10n.s("关于", "About"),
                L10n.s("版本信息与 GitHub 仓库", "Version info & GitHub repository"), true,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        settingsSub = 3;
                        renderContent();
                    }
                });
        card.addView(aboutRow);
        col.addView(card, CardUi.cardLp(this));
    }

    private String fileSummary() {
        if (hasManageStorage()) {
            return L10n.s("已授予所有文件访问权限", "All files access granted");
        }
        return L10n.s("未授予所有文件访问权限（点击申请）",
                "All files access not granted (tap to request)");
    }

    private void buildFilesPage(LinearLayout col) {
        col.addView(buildSubHeader(L10n.s("文件", "Files"), new Runnable() {
            @Override public void run() {
                settingsSub = 0;
                renderContent();
            }
        }));
        LinearLayout card = CardUi.card(this);
        permState = CardUi.text(this, "", 14, CardUi.TEXT, false);
        pathState = CardUi.text(this, "", 13, CardUi.SUB, false);
        pathState.setLineSpacing(CardUi.dp(this, 2), 1f);
        card.addView(permState);
        CardUi.margin(permState, this, 18, 16, 18, 0);
        card.addView(CardUi.dividerInset(this));
        CardUi.margin(card.getChildAt(card.getChildCount() - 1), this, 0, 14, 0, 0);
        card.addView(pathState);
        CardUi.margin(pathState, this, 18, 14, 18, 4);
        card.addView(CardUi.dividerInset(this));
        CardUi.margin(card.getChildAt(card.getChildCount() - 1), this, 0, 10, 0, 0);
        TextView btnPerm = CardUi.button(this,
                L10n.s("申请所有文件访问权限", "Request all files access"), true);
        btnPerm.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { ensurePermission(); }
        });
        card.addView(btnPerm);
        CardUi.margin(btnPerm, this, 18, 14, 18, 18);
        col.addView(card, CardUi.cardLp(this));

        TextView hint = CardUi.text(this,
                L10n.s("权限用于读写 MGCModpack 目录，导入地图/模组与工具箱写回开关状态都需要它。",
                        "Used to read/write the MGCModpack folder for importing and toggling packs."),
                12, CardUi.FAINT, false);
        hint.setLineSpacing(CardUi.dp(this, 2), 1f);
        hint.setPadding(CardUi.dp(this, 6), 0, CardUi.dp(this, 6), 0);
        col.addView(hint);
        renderSettings();
    }

    private String languageSummary() {
        String mode = L10n.getMode();
        if (L10n.MODE_ZH.equals(mode)) return L10n.s("简体中文", "简体中文");
        if (L10n.MODE_EN.equals(mode)) return "English";
        String resolved = L10n.isZh() ? "简体中文" : "English";
        return L10n.s("跟随系统", "Follow system") + " (" + resolved + ")";
    }

    // ── 更新页 / 工具箱自更新 ─────────────────────────────────────

    private void buildUpdatePage(LinearLayout col) {
        col.addView(buildSubHeader(L10n.s("更新", "Update"), new Runnable() {
            @Override public void run() {
                settingsSub = 0;
                renderContent();
            }
        }));

        // 最上方：最新 Releases 版本卡片
        LinearLayout versionCard = CardUi.card(this);
        TextView g = CardUi.groupLabel(this, L10n.s("最新 Releases 版本", "Latest Releases version"));
        versionCard.addView(g);
        CardUi.margin(g, this, 18, 16, 18, 0);
        updateLatestText = CardUi.text(this, L10n.s("获取中…", "Loading…"), 26, CardUi.ACCENT, true);
        versionCard.addView(updateLatestText);
        CardUi.margin(updateLatestText, this, 18, 10, 18, 0);
        updateStatusText = CardUi.text(this, L10n.s("正在获取最新 Release…", "Fetching latest release…"),
                13, CardUi.SUB, false);
        versionCard.addView(updateStatusText);
        CardUi.margin(updateStatusText, this, 18, 6, 18, 16);
        col.addView(versionCard, CardUi.cardLp(this));

        // 自动更新提醒开关
        LinearLayout swCard = CardUi.card(this);
        final LinearLayout swRow = CardUi.switchRow(this,
                L10n.s("自动更新提醒", "Auto update reminder"),
                L10n.s("启动时后台检测工具箱新版本，有更新时弹出提示", "Check for Toolbox updates in background on launch and show a prompt"),
                autoUpdateNotify, null);
        swRow.setClickable(true);
        swRow.setFocusable(true);
        swRow.setBackground(CardUi.tapBg(this, 0f));
        swRow.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                autoUpdateNotify = !autoUpdateNotify;
                getSharedPreferences("mgctoolbox", MODE_PRIVATE).edit()
                        .putBoolean("auto_update_notify", autoUpdateNotify).apply();
                CardUi.styleSwitch((TextView) swRow.getTag(), autoUpdateNotify);
            }
        });
        swCard.addView(swRow);
        col.addView(swCard, CardUi.cardLp(this));

        // 手动更新 + 灰色小字「重新尝试安装」
        LinearLayout manualCard = CardUi.card(this);
        updateManualBtn = CardUi.button(this, L10n.s("手动更新", "Manual update"), true);
        updateManualBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                fetchToolboxLatest(true, true);
            }
        });
        manualCard.addView(updateManualBtn);
        CardUi.margin(updateManualBtn, this, 18, 18, 18, 0);
        updateRetryText = CardUi.text(this, L10n.s("重新尝试安装", "Retry install"), 12, CardUi.SUB, false);
        updateRetryText.setGravity(Gravity.CENTER);
        updateRetryText.setPadding(CardUi.dp(this, 8), CardUi.dp(this, 10),
                CardUi.dp(this, 8), CardUi.dp(this, 10));
        updateRetryText.setClickable(true);
        updateRetryText.setFocusable(true);
        updateRetryText.setBackground(CardUi.tapBg(this, 10f));
        updateRetryText.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                installDownloadedToolboxUpdate();
            }
        });
        manualCard.addView(updateRetryText);
        CardUi.margin(updateRetryText, this, 18, 2, 18, 14);
        col.addView(manualCard, CardUi.cardLp(this));

        if (toolboxLatest != null) {
            updateUpdatePageUi();
        } else {
            fetchToolboxLatest(false, false);
        }
    }

    private void updateUpdatePageUi() {
        if (updateLatestText == null) return;
        if (toolboxLatest == null) {
            updateLatestText.setText("—");
            updateStatusText.setText(L10n.s("尚未获取到最新 Release，可点击「手动更新」重试",
                    "Latest release not loaded yet; tap Manual update to retry"));
            return;
        }
        updateLatestText.setText("v" + toolboxLatest.tag);
        boolean newer = isNewerVersion(toolboxLatest.tag, verName());
        if (newer) {
            updateStatusText.setText(L10n.s("当前 v" + verName() + "，发现新版本 v" + toolboxLatest.tag,
                    "Current v" + verName() + ", new version v" + toolboxLatest.tag + " available"));
        } else {
            updateStatusText.setText(L10n.s("当前已是最新版本 v" + verName(),
                    "You are on the latest version v" + verName()));
        }
    }

    private void maybeCheckToolboxUpdateOnLaunch() {
        if (!autoUpdateNotify) return;
        fetchToolboxLatest(true, false);
    }

    /** 获取工具箱自身最新 Release；popupIfNewer=true 且发现新版本时弹更新弹窗。 */
    private void fetchToolboxLatest(final boolean popupIfNewer, final boolean toastResult) {
        if (toolboxFetching) {
            if (toastResult) {
                Toast.makeText(this, L10n.s("正在检查更新…", "Checking for updates…"),
                        Toast.LENGTH_SHORT).show();
            }
            return;
        }
        toolboxFetching = true;
        if (updateLatestText != null) {
            updateLatestText.setText(L10n.s("获取中…", "Loading…"));
            updateStatusText.setText(L10n.s("正在获取最新 Release…", "Fetching latest release…"));
        }
        LinksRepo.fetchLatestToolboxRelease(new LinksRepo.ReleaseCallback() {
            @Override public void onDone(final LinksRepo.ReleaseInfo info, final String error) {
                ui.post(new Runnable() {
                    @Override public void run() {
                        toolboxFetching = false;
                        if (info != null) toolboxLatest = info;
                        updateUpdatePageUi();
                        boolean newer = info != null && isNewerVersion(info.tag, verName());
                        if (popupIfNewer && newer) {
                            showToolboxUpdateDialog(info);
                        }
                        if (toastResult) {
                            if (info == null) {
                                Toast.makeText(MainActivity.this,
                                        L10n.s("检查更新失败：", "Check failed: ") + (error == null ? "" : error),
                                        Toast.LENGTH_LONG).show();
                            } else if (newer) {
                                showToolboxUpdateDialog(info);
                            } else {
                                Toast.makeText(MainActivity.this,
                                        L10n.s("当前已是最新版本", "Already on the latest version"),
                                        Toast.LENGTH_SHORT).show();
                            }
                        }
                    }
                });
            }
        });
    }

    private static String normalizeVersion(String v) {
        if (v == null) return "";
        v = v.trim().toLowerCase(Locale.US);
        if (v.startsWith("v")) v = v.substring(1);
        int cut = v.length();
        int a = v.indexOf('-');
        if (a >= 0 && a < cut) cut = a;
        int b = v.indexOf('+');
        if (b >= 0 && b < cut) cut = b;
        int c = v.indexOf(' ');
        if (c >= 0 && c < cut) cut = c;
        return v.substring(0, cut).trim();
    }

    private static boolean isNewerVersion(String remote, String local) {
        String r = normalizeVersion(remote);
        String l = normalizeVersion(local);
        if (r.length() == 0) return false;
        if (l.length() == 0) return true;
        if (r.equals(l)) return false;
        try {
            String[] ra = r.split("\\.");
            String[] la = l.split("\\.");
            int n = Math.max(ra.length, la.length);
            for (int i = 0; i < n; i++) {
                int rv = i < ra.length ? Integer.parseInt(ra[i].replaceAll("[^0-9]", "")) : 0;
                int lv = i < la.length ? Integer.parseInt(la[i].replaceAll("[^0-9]", "")) : 0;
                if (rv != lv) return rv > lv;
            }
            return false;
        } catch (Exception e) {
            return !r.equals(l);
        }
    }

    private void showToolboxUpdateDialog(final LinksRepo.ReleaseInfo info) {
        if (info == null || updateDialogShowing || isFinishing()) return;
        updateDialogShowing = true;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(CardUi.dp(this, 22), CardUi.dp(this, 20),
                CardUi.dp(this, 22), CardUi.dp(this, 10));

        TextView title = CardUi.text(this,
                L10n.s("发现新版本", "Update available") + "  v" + info.tag,
                17, CardUi.TEXT, true);
        box.addView(title);

        TextView msg = CardUi.text(this,
                L10n.s("当前版本 v" + verName() + "，是否下载并安装最新版本？",
                        "Current version v" + verName() + ". Download and install the latest version?"),
                13.5f, CardUi.SUB, false);
        msg.setLineSpacing(CardUi.dp(this, 3), 1f);
        box.addView(msg);
        CardUi.margin(msg, this, 0, 10, 0, 0);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        final TextView upd = CardUi.button(this, L10n.s("更新", "Update"), true);
        final TextView cancel = CardUi.button(this, L10n.s("取消", "Cancel"), false);
        LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        l1.rightMargin = CardUi.dp(this, 6);
        btnRow.addView(upd, l1);
        LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        l2.leftMargin = CardUi.dp(this, 6);
        btnRow.addView(cancel, l2);
        box.addView(btnRow);
        CardUi.margin(btnRow, this, 0, 18, 0, 0);

        TextView retry = CardUi.text(this, L10n.s("重新尝试安装", "Retry install"), 12, CardUi.SUB, false);
        retry.setGravity(Gravity.CENTER);
        retry.setPadding(CardUi.dp(this, 6), CardUi.dp(this, 8),
                CardUi.dp(this, 6), CardUi.dp(this, 2));
        box.addView(retry);
        CardUi.margin(retry, this, 0, 4, 0, 0);

        final AlertDialog dlg = new AlertDialog.Builder(this).setView(box).create();
        upd.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                dlg.dismiss();
                startToolboxUpdateDownload(info);
            }
        });
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dlg.dismiss(); }
        });
        retry.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                dlg.dismiss();
                installDownloadedToolboxUpdate();
            }
        });
        dlg.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface d) { updateDialogShowing = false; }
        });
        dlg.show();
    }

    private void startToolboxUpdateDownload(final LinksRepo.ReleaseInfo info) {
        if (info == null || info.assetUrl == null || info.assetUrl.length() == 0) {
            Toast.makeText(this, L10n.s("没有可下载的更新包", "No update package to download"),
                    Toast.LENGTH_LONG).show();
            return;
        }
        if (updateDownloading) {
            Toast.makeText(this, L10n.s("正在下载更新…", "Update download already running…"),
                    Toast.LENGTH_SHORT).show();
            return;
        }
        if (!hasManageStorage()) {
            Toast.makeText(this, L10n.s("请先授予「所有文件访问权限」",
                    "Please grant All files access first"), Toast.LENGTH_LONG).show();
            ensurePermission();
            return;
        }
        updateDownloading = true;
        final File dir = downloadDir();
        dir.mkdirs();
        final ProgressDialog pd = new ProgressDialog(this);
        pd.setMessage(L10n.s("正在下载更新…", "Downloading update…"));
        pd.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        pd.setMax(100);
        pd.setCancelable(false);
        pd.show();
        PackDownloader.download(info.assetUrl, dir, new PackDownloader.Callback() {
            @Override public void onProgress(final long done, final long total, final float fraction) {
                ui.post(new Runnable() {
                    @Override public void run() {
                        if (!pd.isShowing()) return;
                        if (fraction >= 0f) {
                            pd.setProgress((int) (fraction * 100));
                            pd.setMessage(L10n.s("正在下载更新… ", "Downloading update… ")
                                    + (int) (fraction * 100) + "%");
                        }
                    }
                });
            }

            @Override public void onDone(final boolean ok, final String message, final String path) {
                ui.post(new Runnable() {
                    @Override public void run() {
                        updateDownloading = false;
                        if (pd.isShowing()) pd.dismiss();
                        if (ok && path != null) {
                            lastUpdateApk = new File(path);
                            getSharedPreferences("mgctoolbox", MODE_PRIVATE).edit()
                                    .putString("update_apk_path", path).apply();
                            Toast.makeText(MainActivity.this,
                                    L10n.s("下载完成，正在打开安装器…", "Download complete, opening installer…"),
                                    Toast.LENGTH_SHORT).show();
                            installToolboxApk(lastUpdateApk);
                        } else {
                            Toast.makeText(MainActivity.this, message == null ? "" : message,
                                    Toast.LENGTH_LONG).show();
                        }
                        updateUpdatePageUi();
                    }
                });
            }
        });
    }

    private File findDownloadedToolboxUpdate() {
        if (lastUpdateApk != null && lastUpdateApk.exists() && lastUpdateApk.isFile()) return lastUpdateApk;
        String saved = getSharedPreferences("mgctoolbox", MODE_PRIVATE)
                .getString("update_apk_path", "");
        if (saved != null && saved.length() > 0) {
            File f = new File(saved);
            if (f.exists() && f.isFile()) return f;
        }
        File dir = downloadDir();
        File best = null;
        if (dir.isDirectory()) {
            File[] fs = dir.listFiles();
            if (fs != null) {
                for (int i = 0; i < fs.length; i++) {
                    File f = fs[i];
                    if (!f.isFile()) continue;
                    String n = f.getName().toLowerCase(Locale.US);
                    if (n.startsWith("mgctoolbox-") && n.endsWith(".apk")) {
                        if (best == null || f.lastModified() > best.lastModified()) best = f;
                    }
                }
            }
        }
        return best;
    }

    private void installDownloadedToolboxUpdate() {
        File f = findDownloadedToolboxUpdate();
        if (f == null) {
            Toast.makeText(this, L10n.s("还没有下载好的更新包", "No downloaded update package yet"),
                    Toast.LENGTH_LONG).show();
            return;
        }
        installToolboxApk(f);
    }

    private void installToolboxApk(File apk) {
        if (apk == null || !apk.exists()) {
            Toast.makeText(this, L10n.s("更新包不存在", "Update package not found"),
                    Toast.LENGTH_LONG).show();
            return;
        }
        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
            new AlertDialog.Builder(this)
                    .setTitle(L10n.s("需要安装权限", "Install permission required"))
                    .setMessage(L10n.s("请允许本应用安装未知应用，然后回来点击「重新尝试安装」。",
                            "Please allow installing unknown apps, then tap Retry install again."))
                    .setPositiveButton(L10n.s("去设置", "Settings"), new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int w) {
                            try {
                                Intent i = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                        Uri.parse("package:" + getPackageName()));
                                startActivityForResult(i, REQ_INSTALL_PERMISSION);
                            } catch (Exception e) {
                                Toast.makeText(MainActivity.this, e.getMessage(), Toast.LENGTH_LONG).show();
                            }
                        }
                    })
                    .setNegativeButton(L10n.s("取消", "Cancel"), null)
                    .show();
            return;
        }
        try {
            Uri uri = ApkProvider.uriFor(this, apk);
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) {
            Toast.makeText(this, L10n.s("打开安装器失败: ", "Failed to open installer: ") + e.getMessage(),
                    Toast.LENGTH_LONG).show();
        }
    }

    /** 关于页（参考星链）：应用图标 + 名称/版本 + 说明 + GitHub 仓库（SVG 图标，点击跳转）。 */
    private void buildAboutPage(LinearLayout col) {
        col.addView(buildSubHeader(L10n.s("关于", "About"), new Runnable() {
            @Override public void run() {
                settingsSub = 0;
                renderContent();
            }
        }));

        LinearLayout card = CardUi.card(this);
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(CardUi.dp(this, 18), CardUi.dp(this, 18),
                CardUi.dp(this, 18), CardUi.dp(this, 18));
        ImageView ico = new ImageView(this);
        Drawable icon = CardUi.appIcon(this);
        if (icon != null) ico.setImageDrawable(icon);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                CardUi.dp(this, 48), CardUi.dp(this, 48));
        ilp.rightMargin = CardUi.dp(this, 14);
        top.addView(ico, ilp);
        LinearLayout nameBox = new LinearLayout(this);
        nameBox.setOrientation(LinearLayout.VERTICAL);
        nameBox.addView(CardUi.text(this, L10n.s("MGCModpack工具箱", "MGCModpack Toolbox"),
                18, CardUi.TEXT, true));
        TextView ver = CardUi.text(this,
                L10n.s("版本 v", "Version v") + verName(), 12.5f, CardUi.SUB, false);
        ver.setPadding(0, CardUi.dp(this, 3), 0, 0);
        nameBox.addView(ver);
        top.addView(nameBox);
        card.addView(top);
        card.addView(CardUi.dividerFull(this));

        TextView desc = CardUi.text(this, L10n.s(
                "在手机上把 1.9.2 原版 APK 与补丁 zip 合成签名、管理本地地图/Mod 开关、"
                        + "从 GitHub Pages 拉取云端链接与下载补丁 zip，以及查看主页设备信息。"
                        + "纯 Java 自研，MIT 协议，零第三方依赖。",
                "Merge & sign the 1.9.2 base APK with a patch zip on-device, toggle local "
                        + "maps/mods, browse GitHub Pages cloud links & download patch zips, "
                        + "and view device info. Pure Java, MIT, zero third-party dependencies."),
                13, CardUi.SUB, false);
        desc.setLineSpacing(CardUi.dp(this, 3), 1f);
        desc.setPadding(CardUi.dp(this, 18), CardUi.dp(this, 14),
                CardUi.dp(this, 18), CardUi.dp(this, 18));
        card.addView(desc);
        card.addView(CardUi.dividerFull(this));

        LinearLayout gh = new LinearLayout(this);
        gh.setOrientation(LinearLayout.HORIZONTAL);
        gh.setGravity(Gravity.CENTER_VERTICAL);
        gh.setPadding(CardUi.dp(this, 18), CardUi.dp(this, 14),
                CardUi.dp(this, 14), CardUi.dp(this, 14));
        IconView gi = new IconView(this, Icons.GITHUB, CardUi.TEXT);
        gi.setBoxRatio(0.82f);
        LinearLayout.LayoutParams gilp = new LinearLayout.LayoutParams(
                CardUi.dp(this, 24), CardUi.dp(this, 24));
        gilp.rightMargin = CardUi.dp(this, 14);
        gh.addView(gi, gilp);
        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.VERTICAL);
        mid.addView(CardUi.text(this, L10n.s("GitHub 仓库", "GitHub repository"),
                15.5f, CardUi.TEXT, true));
        TextView url = CardUi.text(this, "github.com/aWinHimOP/MGCModpack-Toolbox",
                12.5f, CardUi.SUB, false);
        url.setPadding(0, CardUi.dp(this, 3), 0, 0);
        mid.addView(url);
        gh.addView(mid, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        IconView ch = new IconView(this, Icons.CHEVRON_RIGHT, 0xFFB4BAC4);
        ch.setBoxRatio(0.72f);
        LinearLayout.LayoutParams chlp = new LinearLayout.LayoutParams(
                CardUi.dp(this, 20), CardUi.dp(this, 20));
        chlp.leftMargin = CardUi.dp(this, 8);
        gh.addView(ch, chlp);
        gh.setBackground(CardUi.tapBg(this, 0f));
        gh.setClickable(true);
        gh.setFocusable(true);
        gh.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openGitHubRepo(); }
        });
        card.addView(gh);
        col.addView(card, CardUi.cardLp(this));
    }

    private String verName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable t) {
            return "?";
        }
    }

    private void openGitHubRepo() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW,
                    Uri.parse("https://github.com/aWinHimOP/MGCModpack-Toolbox")));
        } catch (Exception e) {
            Toast.makeText(this, L10n.s("没有可用的浏览器", "No browser available"),
                    Toast.LENGTH_LONG).show();
        }
    }

    private void buildLanguagePage(LinearLayout col) {
        col.addView(buildSubHeader(L10n.s("语言 · Language", "Language"), new Runnable() {
            @Override public void run() {
                settingsSub = 0;
                renderContent();
            }
        }));

        LinearLayout card = CardUi.card(this);
        final String[] modes = { L10n.MODE_SYSTEM, L10n.MODE_ZH, L10n.MODE_EN };
        final String[] titles = {
                L10n.s("跟随系统", "Follow system"),
                L10n.s("简体中文", "简体中文"),
                "English"
        };
        final String[] descs = {
                L10n.s("跟随系统语言；非中文系统语言直接显示英文",
                        "Use system language; non-Chinese falls back to English"),
                L10n.s("使用简体中文界面", "Use Simplified Chinese"),
                L10n.s("使用英文界面", "Use English interface")
        };
        for (int i = 0; i < modes.length; i++) {
            if (i > 0) card.addView(CardUi.dividerInset(this));
            final String mode = modes[i];
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(CardUi.dp(this, 18), CardUi.dp(this, 14),
                    CardUi.dp(this, 18), CardUi.dp(this, 14));
            LinearLayout mid = new LinearLayout(this);
            mid.setOrientation(LinearLayout.VERTICAL);
            mid.addView(CardUi.text(this, titles[i], 15.5f, CardUi.TEXT, true));
            TextView ds = CardUi.text(this, descs[i], 12.5f, CardUi.SUB, false);
            ds.setPadding(0, CardUi.dp(this, 3), 0, 0);
            ds.setLineSpacing(CardUi.dp(this, 2), 1f);
            mid.addView(ds);
            row.addView(mid, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            final TextView pill = new TextView(this);
            pill.setTextSize(12);
            pill.setTypeface(Typeface.DEFAULT_BOLD);
            pill.setGravity(Gravity.CENTER);
            pill.setMinWidth(CardUi.dp(this, 56));
            pill.setPadding(CardUi.dp(this, 10), CardUi.dp(this, 5),
                    CardUi.dp(this, 10), CardUi.dp(this, 5));
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            plp.leftMargin = CardUi.dp(this, 12);
            row.addView(pill, plp);
            boolean selected = mode.equals(L10n.getMode());
            if (selected) {
                pill.setText(L10n.s("使用中", "Active"));
                pill.setTextColor(0xFFFFFFFF);
                pill.setBackground(CardUi.round(this, CardUi.ACCENT, 20));
            } else {
                pill.setText(L10n.s("切换", "Switch"));
                pill.setTextColor(CardUi.NAV_OFF);
                pill.setBackground(CardUi.roundStroke(this, CardUi.SOFT, 0xFFE4E7EB, 20));
            }
            row.setBackground(CardUi.tapBg(this, 0f));
            row.setClickable(true);
            row.setFocusable(true);
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (mode.equals(L10n.getMode())) return;
                    L10n.setMode(MainActivity.this, mode);
                    rebuildAll();
                }
            });
            card.addView(row);
        }
        col.addView(card, CardUi.cardLp(this));

        TextView hint = CardUi.text(this,
                L10n.s("默认跟随系统；除中文外的系统语言都会使用英文。",
                        "Default follows system; any non-Chinese system language uses English."),
                12, CardUi.FAINT, false);
        hint.setLineSpacing(CardUi.dp(this, 2), 1f);
        hint.setPadding(CardUi.dp(this, 6), 0, CardUi.dp(this, 6), 0);
        col.addView(hint);
    }

    private void renderSettings() {
        if (permState == null) return;
        boolean ok = hasManageStorage();
        permState.setText(L10n.s("全文件权限: ", "All files access: ")
                + (ok ? L10n.s("已授予 ✓", "Granted ✓") : L10n.s("未授予 ✗", "Not granted ✗")));
        pathState.setText(L10n.s("数据根: ", "Data root: ") + dataRoot().getAbsolutePath()
                + "\n" + L10n.s("输出目录: ", "Output dir: ")
                + outputDir().getAbsolutePath()
                + "\n" + L10n.s("版本: 1.0 · 签名: mgc-test", "Version: 1.0 · Signing: mgc-test"));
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
        } else if (req == REQ_IMPORT_MAP) {
            handleImport(uri, false);
        } else if (req == REQ_IMPORT_MOD) {
            handleImport(uri, true);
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
            Toast.makeText(this, L10n.s("读取文件失败: ", "Read failed: ") + e.getMessage(),
                    Toast.LENGTH_LONG).show();
            return null;
        }
    }
}
