package com.weihe.mgctoolbox;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * 端上 APK 工具：补丁合并 + v1(JAR) 签名（MT管理器同类做法，纯 Java，不需要 root/shell）。
 * 签名由 V1Signer 用 JDK 标准库实现（纯 MIT，零第三方依赖）。
 * 签名密钥从 assets/signing/private.pem + cert.pem 读取。
 */
public final class ApkTool {

    public static final class Result {
        public boolean ok;
        public String message;
        public String outPath;
        Result(boolean ok, String message) { this.ok = ok; this.message = message; }
    }

    private ApkTool() {}

    /** 读 assets 里的密钥与证书字节 */
    private static byte[] readAsset(Context c, String path) throws IOException {
        InputStream in = c.getAssets().open(path);
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) != -1) bos.write(buf, 0, n);
        in.close();
        return bos.toByteArray();
    }

    /**
     * 主入口：原版 APK + 补丁 zip → 合并 → 签名 → 输出。
     * 回调 progress 在调用线程执行（调用方负责切到 UI 线程显示）。
     */
    public static Result build(Context c, File baseApk, File patchZip, File outApk, Progress progress) {
        try {
            if (!baseApk.exists()) return new Result(false, L10n.s("找不到原版 APK: ", "Base APK not found: ") + baseApk.getAbsolutePath());
            if (!patchZip.exists()) return new Result(false, L10n.s("找不到补丁 zip: ", "Patch zip not found: ") + patchZip.getAbsolutePath());

            // 1) 读补丁包到内存映射（条目相对路径 → 字节）
            Map<String, byte[]> patch = new HashMap<String, byte[]>();
            ZipInputStream zin = new ZipInputStream(new FileInputStream(patchZip));
            ZipEntry e;
            byte[] buf = new byte[65536];
            while ((e = zin.getNextEntry()) != null) {
                if (e.isDirectory()) continue;
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                int n;
                while ((n = zin.read(buf)) != -1) bos.write(buf, 0, n);
                patch.put(e.getName(), bos.toByteArray());
            }
            zin.close();
            if (progress != null) progress.on(L10n.s("已读取补丁 ", "Loaded patch entries: ") + patch.size(), 0.15f);

            // 2) 合并：遍历原版 APK 的每个条目，命中补丁就用补丁字节；最后追加原版没有的补丁条目
            File merged = new File(c.getCacheDir(), "merged_unsigned.apk");
            ZipOutputStream zout = new ZipOutputStream(new FileOutputStream(merged));
            ZipInputStream bin = new ZipInputStream(new FileInputStream(baseApk));
            int replaced = 0, total = patch.size();
            java.util.Set<String> baseNames = new java.util.HashSet<String>();
            while ((e = bin.getNextEntry()) != null) {
                String name = e.getName();
                baseNames.add(name);
                // 去旧签名：META-INF 下的签名文件不保留
                if (name.toUpperCase(Locale.US).startsWith("META-INF/") &&
                    (name.toUpperCase(Locale.US).endsWith(".SF") ||
                     name.toUpperCase(Locale.US).endsWith(".RSA") ||
                     name.toUpperCase(Locale.US).endsWith(".DSA") ||
                     name.toUpperCase(Locale.US).endsWith(".EC") ||
                     name.toUpperCase(Locale.US).endsWith("MANIFEST.MF"))) {
                    continue;
                }
                byte[] data = patch.containsKey(name) ? patch.get(name) : readAll(bin);
                if (patch.containsKey(name)) replaced++;
                ZipEntry ne = new ZipEntry(name);
                // 保持原压缩方式；AndroidManifest/resources.arsc 等通常 STORED
                ne.setMethod(e.getMethod() == ZipEntry.STORED ? ZipEntry.STORED : ZipEntry.DEFLATED);
                if (ne.getMethod() == ZipEntry.STORED) {
                    ne.setSize(data.length);
                    ne.setCompressedSize(data.length);
                    java.util.zip.CRC32 crc = new java.util.zip.CRC32();
                    crc.update(data);
                    ne.setCrc(crc.getValue());
                }
                zout.putNextEntry(ne);
                zout.write(data);
                zout.closeEntry();
                if (progress != null && total > 0) {
                    progress.on(L10n.s("合并中 ", "Merging ") + replaced + "/" + total, 0.15f + 0.45f * replaced / total);
                }
            }
            bin.close();
            // 追加原版没有的条目（补丁新增文件）
            for (Map.Entry<String, byte[]> kv : patch.entrySet()) {
                // 已在上面命中写入的不再重复：原版有同名条目时已处理过
                if (baseNames.contains(kv.getKey())) continue;
                ZipEntry ne = new ZipEntry(kv.getKey());
                ne.setMethod(ZipEntry.DEFLATED);
                zout.putNextEntry(ne);
                zout.write(kv.getValue());
                zout.closeEntry();
            }
            zout.close();
            if (progress != null) progress.on(L10n.s("合并完成，开始签名", "Merge done, signing…"), 0.6f);

            // 3) v1(JAR) 签名（纯 JDK 标准库，密钥来自 assets）
            byte[] keyPem = readAsset(c, "signing/private.pem");
            byte[] certPem = readAsset(c, "signing/cert.pem");
            V1Signer.sign(merged, outApk, keyPem, certPem);
            if (progress != null) progress.on(L10n.s("签名完成", "Signed"), 0.9f);

            Result r = new Result(true, L10n.s("完成：替换 ", "Done: replaced ") + replaced + L10n.s(" 个文件，v1 签名完成（targetSdk=28 可安装）", " files, v1 signed (installable on targetSdk=28)"));
            r.outPath = outApk.getAbsolutePath();
            return r;
        } catch (Throwable t) {
            return new Result(false, L10n.s("失败: ", "Failed: ") + t.getClass().getSimpleName() + ": " + t.getMessage());
        }
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[65536];
        int n;
        while ((n = in.read(buf)) != -1) bos.write(buf, 0, n);
        return bos.toByteArray();
    }

    public interface Progress {
        void on(String text, float ratio);
    }
}
