package com.weihe.mgctoolbox;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 从 GitHub Pages 发布站点拉取链接列表：
 *   netdisk.json            网盘链接（kind = map / mod / apk）
 *   index.json              artifacts[]（官方/社区包的最新版本直链）
 *   community/index.json    packs[]（社区包补充）
 * 结果按 URL/名称去重，供「云端地图 / 云端模组」列表展示。
 */
public final class LinksRepo {

    public static final String ROOT = "https://awinhimop.github.io/GettingOverIt-MGCModpack";

    public static final class Link {
        public String title = "";
        public String desc = "";
        public String url = "";
        public String version = "";
        public String author = "";
        public String category = "";   // official / community / netdisk
        public long size = 0;
        public String sizeText = "";
        public String code = "";
    }

    public interface ListCallback {
        void onDone(List<Link> list, String error);
    }

    public interface TextCallback {
        void onDone(String text, String error);
    }

    public interface CheckCallback {
        /** ok=能连上；ms=往返毫秒；detail=HTTP 状态或错误。回调在后台线程。 */
        void onDone(boolean ok, long ms, String detail);
    }

    public static final class ReleaseInfo {
        public String tag = "";
        public String name = "";
        public String assetName = "";
        public String assetUrl = "";
        public long assetSize = 0;
    }

    public interface ReleaseCallback {
        void onDone(ReleaseInfo info, String error);
    }

    private LinksRepo() { }

    /** 获取 MGCModpack 仓库最新 Release 及其补丁 zip 资产下载链接。 */
    public static void fetchLatestRelease(final ReleaseCallback cb) {
        new Thread(new Runnable() {
            public void run() {
                try {
                    String json = httpGet("https://api.github.com/repos/aWinHimOP/GettingOverIt-MGCModpack/releases/latest");
                    Map<String, Object> root = SimpleJson.obj(SimpleJson.parse(json));
                    if (root == null) {
                        cb.onDone(null, L10n.s("返回内容解析失败", "Bad release response"));
                        return;
                    }
                    ReleaseInfo info = new ReleaseInfo();
                    info.tag = SimpleJson.str(root, "tag_name", "");
                    info.name = SimpleJson.str(root, "name", "");
                    List<Object> assets = SimpleJson.arr(root.get("assets"));
                    if (assets != null) {
                        Map<String, Object> pick = null;
                        for (int i = 0; i < assets.size(); i++) {
                            Map<String, Object> a = SimpleJson.obj(assets.get(i));
                            if (a == null) continue;
                            String an = SimpleJson.str(a, "name", "");
                            if (an.toLowerCase(Locale.US).endsWith(".zip")) {
                                pick = a;
                                break;
                            }
                            if (pick == null) pick = a;
                        }
                        if (pick != null) {
                            info.assetName = SimpleJson.str(pick, "name", "");
                            info.assetUrl = SimpleJson.str(pick, "browser_download_url", "");
                            info.assetSize = SimpleJson.num(pick, "size", 0);
                        }
                    }
                    if (info.tag.length() == 0 || info.assetUrl.length() == 0) {
                        cb.onDone(null, L10n.s("最新 Release 没有找到补丁 zip", "No patch zip in latest release"));
                    } else {
                        cb.onDone(info, null);
                    }
                } catch (Exception e) {
                    cb.onDone(null, e.getClass().getSimpleName() + ": " + e.getMessage());
                }
            }
        }, "mgc-latest-release").start();
    }

    /** 获取工具箱子仓库（MGCModpack-Toolbox）最新 Release 及其 APK 资产链接。 */
    public static void fetchLatestToolboxRelease(final ReleaseCallback cb) {
        new Thread(new Runnable() {
            public void run() {
                try {
                    String json = httpGet("https://api.github.com/repos/aWinHimOP/MGCModpack-Toolbox/releases/latest");
                    Map<String, Object> root = SimpleJson.obj(SimpleJson.parse(json));
                    if (root == null) {
                        cb.onDone(null, L10n.s("返回内容解析失败", "Bad release response"));
                        return;
                    }
                    ReleaseInfo info = new ReleaseInfo();
                    info.tag = SimpleJson.str(root, "tag_name", "");
                    info.name = SimpleJson.str(root, "name", "");
                    List<Object> assets = SimpleJson.arr(root.get("assets"));
                    if (assets != null) {
                        Map<String, Object> pick = null;
                        for (int i = 0; i < assets.size(); i++) {
                            Map<String, Object> a = SimpleJson.obj(assets.get(i));
                            if (a == null) continue;
                            String an = SimpleJson.str(a, "name", "");
                            if (an.toLowerCase(Locale.US).endsWith(".apk")) {
                                pick = a;
                                break;
                            }
                        }
                        if (pick != null) {
                            info.assetName = SimpleJson.str(pick, "name", "");
                            info.assetUrl = SimpleJson.str(pick, "browser_download_url", "");
                            info.assetSize = SimpleJson.num(pick, "size", 0);
                        }
                    }
                    if (info.tag.length() == 0 || info.assetUrl.length() == 0) {
                        cb.onDone(null, L10n.s("最新 Release 没有找到 APK 资产", "No APK asset in latest release"));
                    } else {
                        cb.onDone(info, null);
                    }
                } catch (Exception e) {
                    cb.onDone(null, e.getClass().getSimpleName() + ": " + e.getMessage());
                }
            }
        }, "mgc-toolbox-release").start();
    }

    /** 测试 GitHub Pages 连通性：请求 index.json，返回耗时与结果。 */
    public static void checkSite(final CheckCallback cb) {
        new Thread(new Runnable() {
            public void run() {
                final long t0 = System.currentTimeMillis();
                HttpURLConnection conn = null;
                try {
                    URL u = new URL(ROOT + "/index.json?t=" + t0);
                    conn = (HttpURLConnection) u.openConnection();
                    conn.setConnectTimeout(8000);
                    conn.setReadTimeout(8000);
                    conn.setRequestMethod("GET");
                    conn.setRequestProperty("User-Agent", "MGCToolbox");
                    conn.setRequestProperty("Cache-Control", "no-cache");
                    int code = conn.getResponseCode();
                    long ms = System.currentTimeMillis() - t0;
                    if (code / 100 != 2) {
                        cb.onDone(false, ms, "HTTP " + code);
                        return;
                    }
                    InputStream in = conn.getInputStream();
                    byte[] buf = new byte[4096];
                    int total = 0, n;
                    while ((n = in.read(buf)) != -1 && total < 65536) total += n;
                    in.close();
                    cb.onDone(true, ms, "HTTP " + code);
                } catch (Exception e) {
                    long ms = System.currentTimeMillis() - t0;
                    cb.onDone(false, ms, e.getClass().getSimpleName() + ": " + e.getMessage());
                } finally {
                    if (conn != null) conn.disconnect();
                }
            }
        }, "mgc-conn-check").start();
    }

    public static void fetchLinks(final String kind, final ListCallback cb) {
        new Thread(new Runnable() {
            public void run() {
                Map<String, Link> map = new LinkedHashMap<String, Link>();
                String lastError = null;
                // 1) 网盘链接
                try {
                    String json = httpGet(ROOT + "/netdisk.json");
                    Map<String, Object> root = SimpleJson.obj(SimpleJson.parse(json));
                    List<Object> items = SimpleJson.arr(root == null ? null : root.get("items"));
                    if (items != null) {
                        for (int i = 0; i < items.size(); i++) {
                            Map<String, Object> m = SimpleJson.obj(items.get(i));
                            if (m == null) continue;
                            String k = SimpleJson.str(m, "kind", "").toLowerCase(Locale.US);
                            if (!kind.equals(k)) continue;
                            Link l = new Link();
                            l.title = SimpleJson.str(m, "name", "");
                            l.desc = SimpleJson.str(m, "desc", "");
                            l.url = SimpleJson.str(m, "url", "");
                            l.sizeText = SimpleJson.str(m, "size", "");
                            l.code = SimpleJson.str(m, "code", "");
                            l.category = "netdisk";
                            if (l.title.length() > 0 && l.url.length() > 0) {
                                map.put("url:" + l.url, l);
                            }
                        }
                    }
                } catch (Exception e) {
                    lastError = e.getClass().getSimpleName() + ": " + e.getMessage();
                }
                // 2) index.json artifacts（直接文件链接）
                try {
                    String json = httpGet(ROOT + "/index.json");
                    Map<String, Object> root = SimpleJson.obj(SimpleJson.parse(json));
                    List<Object> arts = SimpleJson.arr(root == null ? null : root.get("artifacts"));
                    if (arts != null) {
                        for (int i = 0; i < arts.size(); i++) {
                            Map<String, Object> a = SimpleJson.obj(arts.get(i));
                            if (a == null) continue;
                            if (!kind.equals(SimpleJson.str(a, "kind", ""))) continue;
                            List<Object> vers = SimpleJson.arr(a.get("versions"));
                            if (vers == null || vers.isEmpty()) continue;
                            Map<String, Object> v = SimpleJson.obj(vers.get(vers.size() - 1));
                            if (v == null) continue;
                            String file = SimpleJson.str(v, "file", "");
                            if (file.length() == 0) continue;
                            Link l = new Link();
                            l.title = SimpleJson.str(a, "name", "");
                            l.desc = SimpleJson.str(a, "description", "");
                            l.author = SimpleJson.str(a, "author", "");
                            l.version = SimpleJson.str(v, "version", "");
                            l.category = SimpleJson.str(v, "category",
                                    SimpleJson.str(a, "category", "official"));
                            l.url = file.startsWith("http") ? file : ROOT + "/" + file;
                            l.size = SimpleJson.num(v, "size", 0);
                            if (l.title.length() > 0) map.put("file:" + file, l);
                        }
                    }
                    lastError = null;
                } catch (Exception e) {
                    if (lastError == null) lastError = e.getClass().getSimpleName() + ": " + e.getMessage();
                }
                // 3) community/index.json 补充
                try {
                    String json = httpGet(ROOT + "/community/index.json");
                    Map<String, Object> root = SimpleJson.obj(SimpleJson.parse(json));
                    List<Object> packs = SimpleJson.arr(root == null ? null : root.get("packs"));
                    if (packs != null) {
                        for (int i = 0; i < packs.size(); i++) {
                            Map<String, Object> m = SimpleJson.obj(packs.get(i));
                            if (m == null) continue;
                            if (!kind.equals(SimpleJson.str(m, "kind", ""))) continue;
                            String file = SimpleJson.str(m, "file", "");
                            if (file.length() == 0) continue;
                            String key = "file:" + file;
                            if (map.containsKey(key)) continue;
                            Link l = new Link();
                            l.title = SimpleJson.str(m, "name", "");
                            l.desc = SimpleJson.str(m, "description", "");
                            l.author = SimpleJson.str(m, "author", "");
                            l.version = SimpleJson.str(m, "version", "");
                            l.category = "community";
                            l.url = file.startsWith("http") ? file : ROOT + "/" + file;
                            l.size = SimpleJson.num(m, "size", 0);
                            if (l.title.length() > 0) map.put(key, l);
                        }
                    }
                } catch (Exception ignored) {
                    // 社区清单可选
                }
                List<Link> out = new ArrayList<Link>(map.values());
                if (out.isEmpty() && lastError != null) cb.onDone(null, lastError);
                else cb.onDone(out, null);
            }
        }, "mgc-links").start();
    }

    /** 最新稳定版版本号：读 index.json 的 channels.stable.release。 */
    public static void fetchLatestVersion(final TextCallback cb) {
        new Thread(new Runnable() {
            public void run() {
                try {
                    String json = httpGet(ROOT + "/index.json");
                    Map<String, Object> root = SimpleJson.obj(SimpleJson.parse(json));
                    String ver = "";
                    Map<String, Object> ch = SimpleJson.obj(root == null ? null : root.get("channels"));
                    Map<String, Object> stable = SimpleJson.obj(ch == null ? null : ch.get("stable"));
                    if (stable != null) ver = SimpleJson.str(stable, "release", "");
                    if (ver.length() == 0) {
                        Map<String, Object> test = SimpleJson.obj(ch == null ? null : ch.get("test"));
                        if (test != null) ver = SimpleJson.str(test, "release", "");
                    }
                    if (ver.length() == 0) cb.onDone(null, L10n.s("未找到版本信息", "No version info"));
                    else cb.onDone(ver, null);
                } catch (Exception e) {
                    cb.onDone(null, e.getClass().getSimpleName() + ": " + e.getMessage());
                }
            }
        }, "mgc-version").start();
    }

    private static String httpGet(String url) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setInstanceFollowRedirects(true);
        conn.setRequestProperty("User-Agent", "MGCToolbox");
        int code = conn.getResponseCode();
        if (code / 100 != 2) {
            conn.disconnect();
            throw new Exception("HTTP " + code);
        }
        InputStream in = conn.getInputStream();
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) != -1) bos.write(buf, 0, n);
        in.close();
        conn.disconnect();
        return new String(bos.toByteArray(), "UTF-8");
    }
}
