package com.weihe.mgctoolbox;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigInteger;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * APK v1 (JAR) 签名器 —— 纯 JDK 标准库实现，零第三方依赖，MIT 协议。
 *
 * 原理：
 *   1) MANIFEST.MF : 每个条目解压后字节的 SHA-256 摘要
 *   2) CERT.SF     : 整个 MANIFEST.MF 的 SHA-256 + 每个 section 的 SHA-256
 *   3) CERT.RSA    : 对 CERT.SF 的 PKCS#7 SignedData 签名（SHA256withRSA）
 *   4) 三者写入 META-INF/
 *
 * 目标 APK targetSdk=28，v1 签名即可安装（无需 v2/v3，也不需要 zipalign 对齐，
 * 因为 so 是 deflate 压缩、extractNativeLibs 默认 true）。
 */
public final class V1Signer {

    private V1Signer() {}

    private static final char[] B64 =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/".toCharArray();

    /** 自包含 Base64 编码（避免依赖 android.util.Base64 或 java.util.Base64 的 API 级别限制） */
    static String b64(byte[] d) {
        StringBuilder sb = new StringBuilder((d.length + 2) / 3 * 4);
        int i = 0;
        while (i + 3 <= d.length) {
            int v = ((d[i] & 0xFF) << 16) | ((d[i + 1] & 0xFF) << 8) | (d[i + 2] & 0xFF);
            sb.append(B64[(v >> 18) & 63]).append(B64[(v >> 12) & 63])
                    .append(B64[(v >> 6) & 63]).append(B64[v & 63]);
            i += 3;
        }
        int rem = d.length - i;
        if (rem == 1) {
            int v = (d[i] & 0xFF) << 16;
            sb.append(B64[(v >> 18) & 63]).append(B64[(v >> 12) & 63]).append("==");
        } else if (rem == 2) {
            int v = ((d[i] & 0xFF) << 16) | ((d[i + 1] & 0xFF) << 8);
            sb.append(B64[(v >> 18) & 63]).append(B64[(v >> 12) & 63])
                    .append(B64[(v >> 6) & 63]).append('=');
        }
        return sb.toString();
    }

    static byte[] sha256(byte[] d) throws Exception {
        return MessageDigest.getInstance("SHA-256").digest(d);
    }

    // ── DER 编码工具 ─────────────────────────────────────────────
    private static byte[] tlv(int tag, byte[] v) {
        byte[] len = derLen(v.length);
        byte[] out = new byte[1 + len.length + v.length];
        out[0] = (byte) tag;
        System.arraycopy(len, 0, out, 1, len.length);
        System.arraycopy(v, 0, out, 1 + len.length, v.length);
        return out;
    }

    private static byte[] derLen(int n) {
        if (n < 128) return new byte[]{(byte) n};
        int bytes = 0, t = n;
        while (t > 0) { bytes++; t >>>= 8; }
        byte[] out = new byte[bytes + 1];
        out[0] = (byte) (0x80 | bytes);
        for (int i = 0; i < bytes; i++) out[1 + i] = (byte) (n >>> (8 * (bytes - 1 - i)));
        return out;
    }

    private static byte[] cat(byte[]... parts) {
        int n = 0;
        for (byte[] p : parts) n += p.length;
        byte[] out = new byte[n];
        int o = 0;
        for (byte[] p : parts) { System.arraycopy(p, 0, out, o, p.length); o += p.length; }
        return out;
    }

    private static byte[] seq(byte[]... parts) { return tlv(0x30, cat(parts)); }
    private static byte[] setOf(byte[]... parts) { return tlv(0x31, cat(parts)); }
    private static byte[] octet(byte[] v) { return tlv(0x04, v); }
    private static byte[] nul() { return new byte[]{0x05, 0x00}; }
    private static byte[] ctx(int n, byte[] v) { return tlv(0xA0 | n, v); }

    private static byte[] integer(byte[] v) {
        int i = 0;
        while (i < v.length - 1 && v[i] == 0) i++;
        byte[] t = new byte[v.length - i];
        System.arraycopy(v, i, t, 0, t.length);
        if ((t[0] & 0x80) != 0) {
            byte[] p = new byte[t.length + 1];
            System.arraycopy(t, 0, p, 1, t.length);
            t = p;
        }
        return tlv(0x02, t);
    }

    private static void writeBase128(ByteArrayOutputStream out, int v) {
        if (v < 128) { out.write(v); return; }
        int bytes = 0, t = v;
        while (t > 0) { bytes++; t >>>= 7; }
        for (int i = bytes - 1; i >= 0; i--) {
            int part = (v >>> (7 * i)) & 0x7F;
            if (i > 0) part |= 0x80;
            out.write(part);
        }
    }

    private static byte[] oid(String s) {
        String[] ps = s.split("\\.");
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        writeBase128(b, Integer.parseInt(ps[0]) * 40 + Integer.parseInt(ps[1]));
        for (int i = 2; i < ps.length; i++) writeBase128(b, Integer.parseInt(ps[i]));
        return tlv(0x06, b.toByteArray());
    }

    /** PKCS#7 SignedData（detached），对 CERT.SF 字节签名 */
    private static byte[] pkcs7(byte[] sfBytes, PrivateKey priv, X509Certificate cert) throws Exception {
        byte[] sfDigest = sha256(sfBytes);

        // signedAttrs (先按 SET OF 编码用于签名，再换成 [0] IMPLICIT 放进 SignerInfo)
        byte[] attrContentType = seq(
                oid("1.2.840.113549.1.9.3"),           // contentType
                setOf(oid("1.2.840.113549.1.7.1")));   // data
        byte[] attrMessageDigest = seq(
                oid("1.2.840.113549.1.9.4"),           // messageDigest
                setOf(octet(sfDigest)));
        byte[] signedAttrs = cat(attrContentType, attrMessageDigest);
        byte[] signedAttrsForSign = tlv(0x31, signedAttrs); // 签名时 tag 必须是 SET (0x31)

        Signature sig = Signature.getInstance("SHA256withRSA");
        sig.initSign(priv);
        sig.update(signedAttrsForSign);
        byte[] signature = sig.sign();

        byte[] algSha256 = seq(oid("2.16.840.1.101.3.4.2.1"), nul());
        byte[] algRsa = seq(oid("1.2.840.113549.1.1.1"), nul());

        byte[] sid = seq(
                cert.getIssuerX500Principal().getEncoded(),
                integer(cert.getSerialNumber().toByteArray()));
        byte[] signerInfo = seq(
                integer(new byte[]{1}),
                sid,
                algSha256,
                ctx(0, signedAttrs),        // signedAttrs [0] IMPLICIT
                algRsa,
                octet(signature));

        byte[] signedData = seq(
                integer(new byte[]{1}),
                setOf(algSha256),           // digestAlgorithms
                seq(oid("1.2.840.113549.1.7.1")), // encapContentInfo (content 缺省)
                ctx(0, cert.getEncoded()),  // certificates [0] IMPLICIT
                setOf(signerInfo));

        return seq(oid("1.2.840.113549.1.7.2"), ctx(0, signedData)); // signedData OID
    }

    private static PrivateKey loadPrivateKey(byte[] pem) throws Exception {
        String s = new String(pem);
        int a = s.indexOf("-----BEGIN");
        byte[] der = pem;
        if (a >= 0) {
            int nl = s.indexOf('\n', a);
            int b = s.indexOf("-----END", nl);
            if (nl >= 0 && b > nl) {
                String body = s.substring(nl + 1, b).replaceAll("\\s", "");
                der = unb64(body);
            }
        }
        PKCS8EncodedKeySpec spec = new PKCS8EncodedKeySpec(der);
        try { return KeyFactory.getInstance("RSA").generatePrivate(spec); }
        catch (Exception ignored) { return KeyFactory.getInstance("EC").generatePrivate(spec); }
    }

    private static byte[] unb64(String s) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(s.length() * 3 / 4);
        int acc = 0, bits = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '=') break;
            int v = -1;
            for (int j = 0; j < B64.length; j++) if (B64[j] == c) { v = j; break; }
            if (v < 0) continue;
            acc = (acc << 6) | v;
            bits += 6;
            if (bits >= 8) { bits -= 8; out.write((acc >> bits) & 0xFF); }
        }
        return out.toByteArray();
    }

    private static X509Certificate loadCert(byte[] pem) throws Exception {
        String s = new String(pem);
        int a = s.indexOf("-----BEGIN");
        byte[] der = pem;
        if (a >= 0) {
            int nl = s.indexOf('\n', a);
            int b = s.indexOf("-----END", nl);
            if (nl >= 0 && b > nl) {
                String body = s.substring(nl + 1, b).replaceAll("\\s", "");
                der = unb64(body);
            }
        }
        CertificateFactory cf = CertificateFactory.getInstance("X.509");
        return (X509Certificate) cf.generateCertificate(new java.io.ByteArrayInputStream(der));
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[65536];
        int n;
        while ((n = in.read(buf)) != -1) bos.write(buf, 0, n);
        return bos.toByteArray();
    }

    private static final class Entry {
        String name;
        String digest;      // 条目解压后字节的 SHA-256 (base64)
        int method;
        Entry(String name, String digest, int method) {
            this.name = name; this.digest = digest; this.method = method;
        }
    }

    /**
     * 对已去掉旧签名的 unsigned APK 做 v1 签名，输出到 outApk。
     * keyPem / certPem 为 PEM 或 DER 字节。
     * 两遍流式处理：第一遍只算摘要（不驻留大文件），第二遍复制字节，避免 OOM。
     */
    public static void sign(File unsignedApk, File outApk, byte[] keyPem, byte[] certPem) throws Exception {
        PrivateKey priv = loadPrivateKey(keyPem);
        X509Certificate cert = loadCert(certPem);

        // 第一遍：流式算每个条目摘要（不驻留内容）
        List<Entry> entries = new ArrayList<Entry>();
        ZipInputStream zin = new ZipInputStream(new FileInputStream(unsignedApk));
        ZipEntry ze;
        byte[] buf = new byte[65536];
        while ((ze = zin.getNextEntry()) != null) {
            if (ze.isDirectory()) continue;
            String name = ze.getName();
            String up = name.toUpperCase(Locale.US);
            if (up.startsWith("META-INF/") &&
                    (up.endsWith(".SF") || up.endsWith(".RSA") || up.endsWith(".DSA")
                            || up.endsWith(".EC") || up.endsWith("MANIFEST.MF"))) continue;
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            int n;
            while ((n = zin.read(buf)) != -1) md.update(buf, 0, n);
            entries.add(new Entry(name, b64(md.digest()), ze.getMethod()));
        }
        zin.close();

        // 1) MANIFEST.MF
        StringBuilder mf = new StringBuilder();
        mf.append("Manifest-Version: 1.0\r\n");
        mf.append("Created-By: MGCModpack Toolbox (MIT)\r\n");
        mf.append("\r\n");
        List<String> sectionDigests = new ArrayList<String>();
        for (Entry e : entries) {
            String section = "Name: " + e.name + "\r\nSHA-256-Digest: " + e.digest + "\r\n\r\n";
            sectionDigests.add(b64(sha256(section.getBytes("UTF-8"))));
            mf.append(section);
        }
        byte[] mfBytes = mf.toString().getBytes("UTF-8");

        // 2) CERT.SF
        StringBuilder sf = new StringBuilder();
        sf.append("Signature-Version: 1.0\r\n");
        sf.append("Created-By: MGCModpack Toolbox (MIT)\r\n");
        sf.append("SHA-256-Digest-Manifest: ").append(b64(sha256(mfBytes))).append("\r\n");
        sf.append("\r\n");
        for (int i = 0; i < entries.size(); i++) {
            sf.append("Name: ").append(entries.get(i).name).append("\r\n");
            sf.append("SHA-256-Digest: ").append(sectionDigests.get(i)).append("\r\n");
            sf.append("\r\n");
        }
        byte[] sfBytes = sf.toString().getBytes("UTF-8");

        // 3) CERT.RSA (PKCS#7) —— 文件名用 MGCTEST.RSA（与 alias 对应即可，验签不依赖文件名）
        byte[] rsaBytes = pkcs7(sfBytes, priv, cert);

        // 4) 第二遍流式写出新 APK：原条目内容 + 三个签名文件
        OutputStream fos = new FileOutputStream(outApk);
        ZipOutputStream zout = new ZipOutputStream(fos);
        ZipInputStream bin = new ZipInputStream(new FileInputStream(unsignedApk));
        byte[] rbuf = new byte[65536];
        while ((ze = bin.getNextEntry()) != null) {
            if (ze.isDirectory()) continue;
            String name = ze.getName();
            String up = name.toUpperCase(Locale.US);
            if (up.startsWith("META-INF/") &&
                    (up.endsWith(".SF") || up.endsWith(".RSA") || up.endsWith(".DSA")
                            || up.endsWith(".EC") || up.endsWith("MANIFEST.MF"))) continue;
            ZipEntry ne = new ZipEntry(name);
            ne.setMethod(ze.getMethod() == ZipEntry.STORED ? ZipEntry.STORED : ZipEntry.DEFLATED);
            if (ne.getMethod() == ZipEntry.STORED) {
                // STORED 需要预先知道 size/crc，流式下先收集该条目字节（通常只有少量小文件）
                byte[] small = readAll(bin);
                ne.setSize(small.length);
                ne.setCompressedSize(small.length);
                CRC32 crc = new CRC32();
                crc.update(small);
                ne.setCrc(crc.getValue());
                zout.putNextEntry(ne);
                zout.write(small);
            } else {
                zout.putNextEntry(ne);
                int n;
                while ((n = bin.read(rbuf)) != -1) zout.write(rbuf, 0, n);
            }
            zout.closeEntry();
        }
        bin.close();
        addStored(zout, "META-INF/MANIFEST.MF", mfBytes);
        addStored(zout, "META-INF/CERT.SF", sfBytes);
        addStored(zout, "META-INF/CERT.RSA", rsaBytes);
        zout.close();
    }

    private static void addStored(ZipOutputStream zout, String name, byte[] data) throws IOException {
        ZipEntry e = new ZipEntry(name);
        e.setMethod(ZipEntry.STORED);
        e.setSize(data.length);
        e.setCompressedSize(data.length);
        CRC32 crc = new CRC32();
        crc.update(data);
        e.setCrc(crc.getValue());
        zout.putNextEntry(e);
        zout.write(data);
        zout.closeEntry();
    }

    /** PC 端自测入口（不参与 Android 构建） */
    public static void main(String[] args) throws Exception {
        if (args.length < 4) {
            System.out.println("usage: V1Signer <unsigned.apk> <out.apk> <key.pem> <cert.pem>");
            return;
        }
        sign(new File(args[0]), new File(args[1]),
                readAll(new FileInputStream(args[2])), readAll(new FileInputStream(args[3])));
        System.out.println("signed -> " + args[1]);
    }
}
