package com.weihe.mgctoolbox;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 极简 JSON 解析器（纯 JDK 标准库，MIT，零第三方依赖）。
 * 用来读发布站点的 index.json / community/index.json / netdisk.json。
 */
public final class SimpleJson {

    private final String s;
    private int i;

    private SimpleJson(String s) {
        this.s = s;
    }

    public static Object parse(String text) {
        if (text == null) return null;
        SimpleJson p = new SimpleJson(text);
        p.ws();
        if (p.i < p.s.length() && p.s.charAt(p.i) == '\uFEFF') p.i++;
        p.ws();
        try {
            return p.value();
        } catch (Exception e) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> obj(Object o) {
        return o instanceof Map ? (Map<String, Object>) o : null;
    }

    @SuppressWarnings("unchecked")
    public static List<Object> arr(Object o) {
        return o instanceof List ? (List<Object>) o : null;
    }

    public static String str(Map<String, Object> m, String key, String def) {
        if (m == null) return def;
        Object v = m.get(key);
        return v == null ? def : String.valueOf(v);
    }

    public static long num(Map<String, Object> m, String key, long def) {
        if (m == null) return def;
        Object v = m.get(key);
        if (v instanceof Number) return ((Number) v).longValue();
        if (v instanceof String) {
            try { return Long.parseLong(((String) v).trim()); } catch (Exception ignored) { }
        }
        return def;
    }

    private Object value() throws Exception {
        ws();
        if (i >= s.length()) return null;
        char ch = s.charAt(i);
        if (ch == '{') return object();
        if (ch == '[') return array();
        if (ch == '"') return string();
        if (ch == 't') { expect("true"); return Boolean.TRUE; }
        if (ch == 'f') { expect("false"); return Boolean.FALSE; }
        if (ch == 'n') { expect("null"); return null; }
        return number();
    }

    private Map<String, Object> object() throws Exception {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        i++;
        ws();
        if (i < s.length() && s.charAt(i) == '}') { i++; return m; }
        while (i < s.length()) {
            ws();
            String k = string();
            ws();
            if (i >= s.length() || s.charAt(i) != ':') break;
            i++;
            Object v = value();
            m.put(k, v);
            ws();
            if (i < s.length() && s.charAt(i) == ',') { i++; continue; }
            if (i < s.length() && s.charAt(i) == '}') { i++; break; }
            break;
        }
        return m;
    }

    private List<Object> array() throws Exception {
        List<Object> list = new ArrayList<Object>();
        i++;
        ws();
        if (i < s.length() && s.charAt(i) == ']') { i++; return list; }
        while (i < s.length()) {
            list.add(value());
            ws();
            if (i < s.length() && s.charAt(i) == ',') { i++; continue; }
            if (i < s.length() && s.charAt(i) == ']') { i++; break; }
            break;
        }
        return list;
    }

    private String string() throws Exception {
        if (i >= s.length() || s.charAt(i) != '"') return "";
        i++;
        StringBuilder sb = new StringBuilder();
        while (i < s.length()) {
            char ch = s.charAt(i++);
            if (ch == '"') break;
            if (ch == '\\' && i < s.length()) {
                char n = s.charAt(i++);
                if (n == 'n') sb.append('\n');
                else if (n == 'r') sb.append('\r');
                else if (n == 't') sb.append('\t');
                else if (n == 'b') sb.append('\b');
                else if (n == 'f') sb.append('\f');
                else if (n == 'u' && i + 4 <= s.length()) {
                    try {
                        sb.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
                    } catch (Exception ignored) { }
                    i += 4;
                } else sb.append(n);
            } else {
                sb.append(ch);
            }
        }
        return sb.toString();
    }

    private Object number() throws Exception {
        int start = i;
        while (i < s.length()) {
            char ch = s.charAt(i);
            if ((ch >= '0' && ch <= '9') || ch == '-' || ch == '+' || ch == '.'
                    || ch == 'e' || ch == 'E') i++;
            else break;
        }
        String raw = s.substring(start, i);
        try {
            return Double.valueOf(raw);
        } catch (Exception e) {
            return null;
        }
    }

    private void expect(String word) {
        i += word.length();
    }

    private void ws() {
        while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
    }
}
