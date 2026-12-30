package com.harness.ccmtvcheckin;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * 简单日志：最新在前写进 SharedPreferences（界面直接看），同时追加一份到外部文件便于 adb 排查。
 *
 * v1.3.6 起自动清理旧日志：
 *   - 界面缓存（SharedPreferences）：只保留最近 SP_MAX_LINES 条；
 *   - 外部 checkin.log：只保留最近 FILE_MAX_LINES 条，最旧的自动丢弃；
 *   - 启动时调用 trim()，会把升级前已经堆积的历史日志也裁到上限内。
 */
public class Logs {

    private static final String SP = "ccmtv_logs";
    private static final String KEY = "lines";
    private static final int SP_MAX_LINES = 60;    // 界面日志缓存上限（条）
    private static final int FILE_MAX_LINES = 200; // 外部 checkin.log 上限（条）
    private static final int MAX_LINE_CHARS = 500; // 单条日志最大长度，防止异常堆栈之类撑爆

    public static void add(Context c, String msg) {
        if (msg == null) msg = "";
        if (msg.length() > MAX_LINE_CHARS) msg = msg.substring(0, MAX_LINE_CHARS) + "…";
        String line;
        try {
            line = new SimpleDateFormat("MM-dd HH:mm:ss", Locale.CHINA).format(new Date())
                    + "  " + msg;
        } catch (Throwable t) {
            line = msg;
        }

        // 1) 存进 SharedPreferences（最新在前，只保留最近 SP_MAX_LINES 条）
        try {
            SharedPreferences p = c.getSharedPreferences(SP, Context.MODE_PRIVATE);
            String old = p.getString(KEY, "");
            String kept = keepNewest(line + "\n" + old, SP_MAX_LINES);
            p.edit().putString(KEY, kept).apply();
        } catch (Throwable ignored) { }

        // 2) 同时写一份到外部文件（按时间正序，只保留最近 FILE_MAX_LINES 条）
        //    路径：/sdcard/Android/data/<包名>/files/checkin.log
        try {
            File f = logFile(c);
            if (f != null) {
                List<String> lines = readLines(f);
                lines.add(line);
                writeTail(f, lines, FILE_MAX_LINES);
            }
        } catch (Throwable ignored) { }
    }

    /** 把界面缓存和外部文件都裁剪到各自上限；启动时调用，升级前的历史堆积也会被清掉 */
    public static void trim(Context c) {
        try {
            SharedPreferences p = c.getSharedPreferences(SP, Context.MODE_PRIVATE);
            String old = p.getString(KEY, "");
            String kept = keepNewest(old, SP_MAX_LINES);
            if (!kept.equals(old)) p.edit().putString(KEY, kept).apply();
        } catch (Throwable ignored) { }
        try {
            File f = logFile(c);
            if (f == null || !f.exists()) return;
            List<String> lines = readLines(f);
            if (lines.size() > FILE_MAX_LINES) writeTail(f, lines, FILE_MAX_LINES);
        } catch (Throwable ignored) { }
    }

    public static String tail(Context c, int n) {
        try {
            SharedPreferences p = c.getSharedPreferences(SP, Context.MODE_PRIVATE);
            String all = p.getString(KEY, "");
            if (all.isEmpty()) return "（暂无日志）";
            String[] lines = all.split("\n");
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < Math.min(n, lines.length); i++) {
                sb.append(lines[i]).append('\n');
            }
            return sb.toString().trim();
        } catch (Throwable t) {
            return "";
        }
    }

    public static void clear(Context c) {
        c.getSharedPreferences(SP, Context.MODE_PRIVATE).edit().clear().apply();
    }

    // ───────────────────────── 内部工具 ─────────────────────────

    /** 保留最新的 maxLines 条（输入：最新在前；输出同样最新在前） */
    private static String keepNewest(String text, int maxLines) {
        if (text == null || text.isEmpty()) return "";
        String[] lines = text.split("\n");
        StringBuilder sb = new StringBuilder();
        int kept = 0;
        for (String l : lines) {
            if (l == null || l.isEmpty()) continue;
            if (kept >= maxLines) break;
            if (kept > 0) sb.append('\n');
            sb.append(l);
            kept++;
        }
        return sb.toString();
    }

    private static File logFile(Context c) {
        try {
            File dir = c.getExternalFilesDir(null);
            if (dir == null) return null;
            if (!dir.exists()) dir.mkdirs();
            return new File(dir, "checkin.log");
        } catch (Throwable t) {
            return null;
        }
    }

    private static List<String> readLines(File f) {
        List<String> lines = new ArrayList<String>();
        if (f == null || !f.exists()) return lines;
        BufferedReader br = null;
        try {
            br = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
            String l;
            while ((l = br.readLine()) != null) {
                if (!l.isEmpty()) lines.add(l);
            }
        } catch (Throwable ignored) {
        } finally {
            if (br != null) try { br.close(); } catch (Throwable ignored) { }
        }
        return lines;
    }

    /** 把列表按时间正序写回文件，只保留最后（最新）的 maxLines 条 */
    private static void writeTail(File f, List<String> lines, int maxLines) {
        BufferedWriter w = null;
        try {
            int from = Math.max(0, lines.size() - maxLines);
            w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(f, false), "UTF-8"));
            for (int i = from; i < lines.size(); i++) {
                w.write(lines.get(i));
                w.newLine();
            }
        } catch (Throwable ignored) {
        } finally {
            if (w != null) try { w.close(); } catch (Throwable ignored) { }
        }
    }
}
