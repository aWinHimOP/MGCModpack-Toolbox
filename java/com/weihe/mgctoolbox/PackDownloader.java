package com.weihe.mgctoolbox;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLDecoder;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 云端直链下载（纯 JDK 标准库，不依赖 WebView/浏览器）。
 * 保存到工具箱专用目录，带下载进度回调（0..1，未知总长传 -1）。
 * .part 中转，下完再改名；同名文件不覆盖，自动加时间戳后缀。
 */
public final class PackDownloader {

    public interface Callback {
        /** total&lt;=0 时 fraction = -1（长度未知）。回调在后台线程。 */
        void onProgress(long done, long total, float fraction);
        void onDone(boolean ok, String message, String path);
    }

    private PackDownloader() { }

    public static void download(final String url, final File destDir, final Callback cb) {
        new Thread(new Runnable() {
            public void run() {
                File part = null;
                try {
                    if (url == null || !(url.startsWith("http://") || url.startsWith("https://"))) {
                        cb.onDone(false, L10n.s("不支持的下载链接", "Unsupported download link"), null);
                        return;
                    }
                    destDir.mkdirs();
                    HttpURLConnection conn = open(url);
                    if (conn == null) {
                        cb.onDone(false, L10n.s("下载失败：重定向过多", "Download failed: too many redirects"), null);
                        return;
                    }
                    int code = conn.getResponseCode();
                    if (code / 100 != 2) {
                        conn.disconnect();
                        cb.onDone(false, L10n.s("下载失败 HTTP ", "Download failed HTTP ") + code, null);
                        return;
                    }
                    long total = conn.getContentLengthLong();
                    String disposition = conn.getHeaderField("Content-Disposition");
                    String name = fileName(url, disposition);
                    File out = uniqueFile(destDir, name);
                    part = new File(destDir, out.getName() + ".part");

                    InputStream in = conn.getInputStream();
                    OutputStream os = new FileOutputStream(part);
                    byte[] buf = new byte[65536];
                    long done = 0;
                    long lastReport = 0;
                    int n;
                    while ((n = in.read(buf)) != -1) {
                        os.write(buf, 0, n);
                        done += n;
                        long now = System.currentTimeMillis();
                        if (now - lastReport >= 80) {
                            lastReport = now;
                            float frac = total > 0 ? Math.min(1f, (float) done / (float) total) : -1f;
                            cb.onProgress(done, total, frac);
                        }
                    }
                    os.close();
                    in.close();
                    conn.disconnect();
                    if (out.exists()) out.delete();
                    if (!part.renameTo(out)) {
                        throw new Exception("rename failed");
                    }
                    part = null;
                    cb.onProgress(done, done, 1f);
                    cb.onDone(true, L10n.s("已保存: ", "Saved: ") + out.getAbsolutePath(),
                            out.getAbsolutePath());
                } catch (Exception e) {
                    if (part != null) part.delete();
                    cb.onDone(false, L10n.s("下载失败: ", "Download failed: ")
                            + e.getClass().getSimpleName() + ": " + e.getMessage(), null);
                }
            }
        }, "mgc-pack-download").start();
    }

    private static HttpURLConnection open(String url) throws Exception {
        String current = url;
        for (int hop = 0; hop < 6; hop++) {
            HttpURLConnection conn = (HttpURLConnection) new URL(current).openConnection();
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(60000);
            conn.setInstanceFollowRedirects(false);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) MGCToolbox");
            int code = conn.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null || loc.length() == 0) return null;
                current = new URL(new URL(current), loc).toString();
                continue;
            }
            return conn;
        }
        return null;
    }

    public static String fileName(String url, String contentDisposition) {
        String raw = null;
        if (contentDisposition != null) {
            String lower = contentDisposition.toLowerCase(Locale.US);
            int idx = lower.indexOf("filename*=");
            if (idx >= 0) {
                String v = contentDisposition.substring(idx + 10).trim();
                int semi = v.indexOf(';');
                if (semi >= 0) v = v.substring(0, semi);
                int q1 = v.indexOf("''");
                if (q1 >= 0) v = v.substring(q1 + 2);
                raw = decode(v.trim().replace("\"", ""));
            }
            if (raw == null) {
                idx = lower.indexOf("filename=");
                if (idx >= 0) {
                    String v = contentDisposition.substring(idx + 9).trim();
                    int semi = v.indexOf(';');
                    if (semi >= 0) v = v.substring(0, semi);
                    raw = decode(v.trim().replace("\"", ""));
                }
            }
        }
        if (raw == null || raw.length() == 0) {
            String path = url;
            int q = path.indexOf('?');
            if (q >= 0) path = path.substring(0, q);
            int h = path.indexOf('#');
            if (h >= 0) path = path.substring(0, h);
            int slash = path.lastIndexOf('/');
            if (slash >= 0) path = path.substring(slash + 1);
            raw = decode(path);
        }
        raw = sanitize(raw);
        if (raw.length() == 0) {
            raw = "download_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        }
        return raw;
    }

    private static String decode(String s) {
        try {
            return URLDecoder.decode(s, "UTF-8");
        } catch (Exception e) {
            return s;
        }
    }

    private static String sanitize(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '/' || ch == '\\' || ch == ':' || ch == '*' || ch == '?'
                    || ch == '"' || ch == '<' || ch == '>' || ch == '|' || ch < 32) {
                sb.append('_');
            } else {
                sb.append(ch);
            }
        }
        String out = sb.toString().trim();
        while (out.startsWith(".")) out = out.substring(1);
        return out;
    }

    private static File uniqueFile(File dir, String name) {
        File f = new File(dir, name);
        if (!f.exists()) return f;
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String ext = dot > 0 ? name.substring(dot) : "";
        String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        File n = new File(dir, base + "_" + stamp + ext);
        int i = 1;
        while (n.exists()) {
            n = new File(dir, base + "_" + stamp + "_" + i + ext);
            i++;
        }
        return n;
    }
}
