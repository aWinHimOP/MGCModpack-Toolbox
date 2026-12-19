package com.weihe.mgctoolbox;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 读写 MGCModpack 的开关状态 XML（纯 JDK，MIT）。
 *
 * 两种格式：
 *  1) 汇总表 ModpackState.xml / MapPackState.xml：
 *     <Config><Entry Key="MGCModpack" Value="1" /> ...</Config>
 *  2) 单个 mod/地图文件夹里的 <名称>.xml：
 *     <Config><Entry Key="WillBeEnabled" Value="0" /></Config>
 */
public final class PackState {

    private PackState() {}

    /** 读 <Entry Key=... Value=... /> 到有序 map（保留顺序，写回时不打乱） */
    public static Map<String, String> read(File f) {
        Map<String, String> out = new LinkedHashMap<String, String>();
        if (f == null || !f.exists()) return out;
        try {
            String s = new String(readAll(new FileInputStream(f)), "UTF-8");
            int pos = 0;
            while (true) {
                int k = s.indexOf("Key=", pos);
                if (k < 0) break;
                int v = s.indexOf("Value=", k);
                if (v < 0) break;
                String key = attr(s, k + 4);
                String val = attr(s, v + 6);
                if (key != null && val != null) out.put(key, val);
                pos = v + 6;
            }
        } catch (Exception ignored) {}
        return out;
    }

    private static String attr(String s, int eqPos) {
        while (eqPos < s.length() && Character.isWhitespace(s.charAt(eqPos))) eqPos++;
        if (eqPos >= s.length()) return null;
        char q = s.charAt(eqPos);
        if (q != '"' && q != '\'') {
            int e = eqPos;
            while (e < s.length() && !Character.isWhitespace(s.charAt(e)) && s.charAt(e) != '/'
                    && s.charAt(e) != '>') e++;
            return s.substring(eqPos, e).trim();
        }
        int e = s.indexOf(q, eqPos + 1);
        if (e < 0) return null;
        return s.substring(eqPos + 1, e);
    }

    public static boolean enabled(Map<String, String> state, String key, boolean def) {
        String v = state.get(key);
        if (v == null) return def;
        return "1".equals(v.trim()) || "true".equalsIgnoreCase(v.trim());
    }

    /** 设置某个 key 并写回 XML（保留其他条目） */
    public static void set(File f, String key, boolean on) {
        Map<String, String> m = read(f);
        m.put(key, on ? "1" : "0");
        write(f, m);
    }

    private static void write(File f, Map<String, String> m) {
        try {
            File parent = f.getParentFile();
            if (parent != null) parent.mkdirs();
            StringBuilder sb = new StringBuilder();
            sb.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n");
            sb.append("<Config>\n");
            for (Map.Entry<String, String> e : m.entrySet()) {
                sb.append("  <Entry Key=\"").append(escape(e.getKey()))
                        .append("\" Value=\"").append(escape(e.getValue())).append("\" />\n");
            }
            sb.append("</Config>");
            FileOutputStream out = new FileOutputStream(f);
            out.write(sb.toString().getBytes("UTF-8"));
            out.close();
        } catch (Exception ignored) {}
    }

    private static String escape(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("\"", "&quot;")
                .replace("<", "&lt;").replace(">", "&gt;");
    }

    private static byte[] readAll(java.io.InputStream in) throws java.io.IOException {
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) != -1) bos.write(buf, 0, n);
        in.close();
        return bos.toByteArray();
    }
}
