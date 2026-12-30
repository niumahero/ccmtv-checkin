package com.harness.ccmtvcheckin;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 节假日数据在线更新。
 *
 * 数据来源：https://github.com/NateScarlet/holiday-cn （国务院办公厅年度安排整理）
 * 每年年底会补上下一年数据；这里在 App 启动时后台拉「当年 + 次年」的 JSON：
 *
 *   - 成功：存进 SharedPreferences（ccmtv_holidays），并立刻载入 Holidays
 *   - 失败：继续用上一次的缓存 / 内置的 2026-2027 数据兜底
 *   - 最多 24 小时拉一次
 *
 * 拉取顺序：jsDelivr CDN（国内一般可达）→ raw.githubusercontent.com
 */
public class HolidayUpdater {

    private static final String SP = "ccmtv_holidays";
    private static final String KEY_JSON_PREFIX = "json_";
    private static final String KEY_LAST = "last_fetch";
    private static final long INTERVAL_MS = 24L * 3600 * 1000;

    private static volatile boolean running = false;

    private static int curYear() {
        return Integer.parseInt(new SimpleDateFormat("yyyy", Locale.CHINA).format(new Date()));
    }

    /** 把本地缓存（SharedPreferences 里存过的 JSON）载入 Holidays —— 同步、很快 */
    public static void loadCache(Context c) {
        try {
            SharedPreferences sp = c.getSharedPreferences(SP, Context.MODE_PRIVATE);
            Map<String, String> off = new HashMap<String, String>();
            Set<String> work = new HashSet<String>();
            int y = curYear();
            for (int i = 0; i <= 1; i++) {
                String json = sp.getString(KEY_JSON_PREFIX + (y + i), "");
                if (json != null && !json.isEmpty()) parseInto(json, off, work);
            }
            Holidays.setExtra(off, work);
        } catch (Throwable ignored) { }
    }

    /** 后台拉取（不阻塞 UI）；超过 24 小时才真正去拉 */
    public static void refreshAsync(final Context c) {
        if (running) return;
        running = true;
        final Context app = c.getApplicationContext();
        new Thread(new Runnable() {
            public void run() {
                try {
                    SharedPreferences sp = app.getSharedPreferences(SP, Context.MODE_PRIVATE);
                    long last = sp.getLong(KEY_LAST, 0);
                    if (System.currentTimeMillis() - last < INTERVAL_MS) return;

                    boolean any = false;
                    int year = curYear();
                    SharedPreferences.Editor ed = sp.edit();
                    for (int i = 0; i <= 1; i++) {
                        int y = year + i;
                        String json = fetchYear(y);
                        if (json != null && json.contains("\"days\"")) {
                            ed.putString(KEY_JSON_PREFIX + y, json);
                            any = true;
                        }
                    }
                    if (any) {
                        ed.putLong(KEY_LAST, System.currentTimeMillis());
                        ed.apply();
                        loadCache(app);
                        Logs.add(app, "节假日数据已更新（" + year + "–" + (year + 1) + "）");
                    }
                } catch (Throwable ignored) {
                } finally {
                    running = false;
                }
            }
        }).start();
    }

    private static String fetchYear(int year) {
        String[] urls = new String[]{
                "https://cdn.jsdelivr.net/gh/NateScarlet/holiday-cn@master/" + year + ".json",
                "https://raw.githubusercontent.com/NateScarlet/holiday-cn/master/" + year + ".json"
        };
        for (String u : urls) {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(u).openConnection();
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(15000);
                conn.setRequestProperty("Accept", "application/json");
                conn.setRequestProperty("User-Agent", "ccmtv-checkin");
                if (conn.getResponseCode() == 200) {
                    BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = br.readLine()) != null) sb.append(line).append('\n');
                    br.close();
                    return sb.toString();
                }
            } catch (Throwable ignored) {
            } finally {
                if (conn != null) conn.disconnect();
            }
        }
        return null;
    }

    /** 解析 holiday-cn 的 JSON：{"year":2027,"days":[{"name":"元旦","date":"2027-01-01","isOffDay":true}, ...]} */
    private static void parseInto(String json, Map<String, String> off, Set<String> work) {
        try {
            JSONObject o = new JSONObject(json);
            JSONArray days = o.optJSONArray("days");
            if (days == null) return;
            for (int i = 0; i < days.length(); i++) {
                JSONObject d = days.optJSONObject(i);
                if (d == null) continue;
                String date = d.optString("date", "");
                if (date.length() != 10) continue;
                if (d.optBoolean("isOffDay", false)) off.put(date, d.optString("name", ""));
                else work.add(date);
            }
        } catch (Throwable ignored) { }
    }
}
