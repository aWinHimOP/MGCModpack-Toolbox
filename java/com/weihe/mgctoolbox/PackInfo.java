package com.weihe.mgctoolbox;

import java.io.File;
import java.io.FileInputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** 读 .modpack / .mappack 包内 manifest.json 的关键字段（纯 JDK，MIT，无 JSON 库） */
public final class PackInfo {

    private PackInfo() {}

    public static final class Info {
        public String name = "";
        public String version = "";
        public String description = "";
        public String author = "";
    }

    /** 从包里读 manifest.json，提取 name/version/description/author */
    public static Info read(File pack) {
        Info info = new Info();
        if (pack == null || !pack.exists()) return info;
        try {
            ZipInputStream zin = new ZipInputStream(new FileInputStream(pack));
            ZipEntry e;
            byte[] buf = new byte[4096];
            while ((e = zin.getNextEntry()) != null) {
                String n = e.getName();
                String low = n.toLowerCase();
                if (low.endsWith("manifest.json") && (low.equals("manifest.json") || low.endsWith("/manifest.json"))) {
                    java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
                    int k;
                    while ((k = zin.read(buf)) != -1) bos.write(buf, 0, k);
                    String json = new String(bos.toByteArray(), "UTF-8");
                    info.name = jsonStr(json, "name");
                    info.version = jsonStr(json, "version");
                    info.description = jsonStr(json, "description");
                    info.author = jsonStr(json, "author");
                    break;
                }
            }
            zin.close();
            if (info.name == null || info.name.length() == 0) {
                // 回退：用文件名（去掉扩展名）
                String fn = pack.getName();
                int dot = fn.lastIndexOf('.');
                info.name = dot > 0 ? fn.substring(0, dot) : fn;
            }
        } catch (Exception ignored) {}
        return info;
    }

    /** 极简 JSON 字符串字段提取（只取第一个匹配的 "key" : "value"） */
    private static String jsonStr(String json, String key) {
        String needle = "\"" + key + "\"";
        int i = json.indexOf(needle);
        if (i < 0) return "";
        int c = json.indexOf(':', i + needle.length());
        if (c < 0) return "";
        i = c + 1;
        while (i < json.length() && Character.isWhitespace(json.charAt(i))) i++;
        if (i >= json.length()) return "";
        if (json.charAt(i) != '"') {
            int e = i;
            while (e < json.length() && json.charAt(e) != ',' && json.charAt(e) != '}'
                    && json.charAt(e) != '\n') e++;
            return json.substring(i, e).trim();
        }
        i++;
        StringBuilder sb = new StringBuilder();
        while (i < json.length()) {
            char ch = json.charAt(i++);
            if (ch == '"') break;
            if (ch == '\\' && i < json.length()) {
                char n = json.charAt(i++);
                if (n == 'n') sb.append('\n');
                else if (n == 'r') sb.append('\r');
                else if (n == 't') sb.append('\t');
                else sb.append(n);
            } else sb.append(ch);
        }
        return sb.toString();
    }
}
