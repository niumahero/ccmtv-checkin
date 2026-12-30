package com.harness.ccmtvcheckin;

import android.content.Context;
import android.content.SharedPreferences;

/** 配置存储 */
public class Prefs {

    private static final String SP = "ccmtv_checkin";

    public String username = "";
    public String password = "";
    public String groupName = "正常班";
    /** 坐标与地址由使用者自己填（高德 GCJ-02 经纬度），源码里不预置任何地点 */
    public String lng = "";
    public String lat = "";
    public String address = "";
    public boolean morningEnabled = true;
    public boolean eveningEnabled = true;

    /** ★ 周六、周日不签到（默认开） */
    public boolean skipWeekends = true;

    /** ★ 是否已经看过「首次启动权限引导」 */
    public boolean onboarded = false;

    /** ★ 法定节假日自动跳过（默认关；打开后才跳过，内置 2026-2027 年数据） */
    public boolean skipHolidays = false;

    /** ★ 请假日期：这些日期不打卡，格式 "2027-01-05,2027-01-06" */
    public String skipDates = "";

    /** 这个 yyyy-MM-dd 是否是节假日（不打卡） */
    public boolean isSkippedDate(String ymd) {
        if (skipDates == null || skipDates.isEmpty() || ymd == null) return false;
        for (String s : skipDates.split(",")) {
            if (s.trim().equals(ymd)) return true;
        }
        return false;
    }

    /** ★ 签到：07:40 ~ 07:55 之间随机 */
    public int morningStartH = 7, morningStartM = 40;
    public int morningEndH = 7, morningEndM = 55;

    /** ★ 签退：16:00 ~ 16:30 之间随机 */
    public int eveningStartH = 16, eveningStartM = 0;
    public int eveningEndH = 16, eveningEndM = 30;

    /** ★ 签到截止时间：到点之后就不再提交（默认 08:00，各单位可自行改） */
    public int morningDeadlineH = 8, morningDeadlineM = 0;

    /** ★ 签退最早时间：到之前不提交（默认 16:00，各单位可自行改） */
    public int eveningEarliestH = 16, eveningEarliestM = 0;

    public int morningDeadlineMin() { return morningDeadlineH * 60 + morningDeadlineM; }
    public int eveningEarliestMin() { return eveningEarliestH * 60 + eveningEarliestM; }

    public static Prefs load(Context c) {
        SharedPreferences p = c.getSharedPreferences(SP, Context.MODE_PRIVATE);
        Prefs f = new Prefs();
        f.username = p.getString("username", "");
        f.password = p.getString("password", "");
        f.groupName = p.getString("groupName", f.groupName);
        f.lng = p.getString("lng", f.lng);
        f.lat = p.getString("lat", f.lat);
        f.address = p.getString("address", f.address);
        f.morningEnabled = p.getBoolean("morningEnabled", true);
        f.eveningEnabled = p.getBoolean("eveningEnabled", true);
        f.skipWeekends = p.getBoolean("skipWeekends", true);
        f.skipDates = p.getString("skipDates", "");
        f.skipHolidays = p.getBoolean("skipHolidays", false);
        f.onboarded = p.getBoolean("onboarded", false);
        f.morningStartH = p.getInt("morningStartH", 7);
        f.morningStartM = p.getInt("morningStartM", 40);
        f.morningEndH = p.getInt("morningEndH", 7);
        f.morningEndM = p.getInt("morningEndM", 55);
        f.eveningStartH = p.getInt("eveningStartH", 16);
        f.eveningStartM = p.getInt("eveningStartM", 0);
        f.eveningEndH = p.getInt("eveningEndH", 16);
        f.eveningEndM = p.getInt("eveningEndM", 30);
        f.morningDeadlineH = p.getInt("morningDeadlineH", 8);
        f.morningDeadlineM = p.getInt("morningDeadlineM", 0);
        f.eveningEarliestH = p.getInt("eveningEarliestH", 16);
        f.eveningEarliestM = p.getInt("eveningEarliestM", 0);
        return f;
    }

    public void save(Context c) {
        c.getSharedPreferences(SP, Context.MODE_PRIVATE).edit()
                .putString("username", username)
                .putString("password", password)
                .putString("groupName", groupName)
                .putString("lng", lng)
                .putString("lat", lat)
                .putString("address", address)
                .putBoolean("morningEnabled", morningEnabled)
                .putBoolean("eveningEnabled", eveningEnabled)
                .putBoolean("skipWeekends", skipWeekends)
                .putString("skipDates", skipDates)
                .putBoolean("skipHolidays", skipHolidays)
                .putBoolean("onboarded", onboarded)
                .putInt("morningStartH", morningStartH)
                .putInt("morningStartM", morningStartM)
                .putInt("morningEndH", morningEndH)
                .putInt("morningEndM", morningEndM)
                .putInt("eveningStartH", eveningStartH)
                .putInt("eveningStartM", eveningStartM)
                .putInt("eveningEndH", eveningEndH)
                .putInt("eveningEndM", eveningEndM)
                .putInt("morningDeadlineH", morningDeadlineH)
                .putInt("morningDeadlineM", morningDeadlineM)
                .putInt("eveningEarliestH", eveningEarliestH)
                .putInt("eveningEarliestM", eveningEarliestM)
                .apply();
    }
}
