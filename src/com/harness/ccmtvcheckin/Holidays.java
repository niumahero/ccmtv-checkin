package com.harness.ccmtvcheckin;

/**
 * 中国法定节假日（内置 2026、2027 两年）。
 *
 * 数据来源：https://github.com/NateScarlet/holiday-cn
 * （按国务院办公厅发布的年度节假日安排通知整理）
 *
 *  - OFF_DAYS      放假日期（含调休连休的周末）：这一天不签到
 *  - WORK_WEEKENDS 调休上班的周末：这一天按工作日算，要签
 *
 * 每年年底国务院会公布下一年的安排；到时更新这个文件里的数组即可。
 */
public class Holidays {

    private static final String[] OFF_DAYS = {
            "2026-01-01|元旦", "2026-01-02|元旦", "2026-01-03|元旦", "2026-02-15|春节", "2026-02-16|春节", "2026-02-17|春节",
            "2026-02-18|春节", "2026-02-19|春节", "2026-02-20|春节", "2026-02-21|春节", "2026-02-22|春节", "2026-02-23|春节",
            "2026-04-04|清明节", "2026-04-05|清明节", "2026-04-06|清明节", "2026-05-01|劳动节", "2026-05-02|劳动节", "2026-05-03|劳动节",
            "2026-05-04|劳动节", "2026-05-05|劳动节", "2026-06-19|端午节", "2026-06-20|端午节", "2026-06-21|端午节", "2026-09-25|中秋节",
            "2026-09-26|中秋节", "2026-09-27|中秋节", "2026-10-01|国庆节", "2026-10-02|国庆节", "2026-10-03|国庆节", "2026-10-04|国庆节",
            "2026-10-05|国庆节", "2026-10-06|国庆节", "2026-10-07|国庆节", "2027-01-01|元旦", "2027-01-02|元旦", "2027-01-03|元旦",
            "2027-02-05|春节", "2027-02-06|春节", "2027-02-07|春节", "2027-02-08|春节", "2027-02-09|春节", "2027-02-10|春节",
            "2027-02-11|春节", "2027-02-12|春节", "2027-02-13|春节", "2027-04-03|清明节", "2027-04-04|清明节", "2027-04-05|清明节",
            "2027-05-01|劳动节", "2027-05-02|劳动节", "2027-05-03|劳动节", "2027-05-04|劳动节", "2027-05-05|劳动节", "2027-06-09|端午节",
            "2027-09-15|中秋节", "2027-10-01|国庆节", "2027-10-02|国庆节", "2027-10-03|国庆节", "2027-10-04|国庆节", "2027-10-05|国庆节",
            "2027-10-06|国庆节", "2027-10-07|国庆节",
    };

    private static final String[] WORK_WEEKENDS = {
            "2026-01-04|元旦", "2026-02-14|春节", "2026-02-28|春节", "2026-05-09|劳动节", "2026-09-20|国庆节", "2026-10-10|国庆节",
            "2027-01-31|春节", "2027-02-14|春节", "2027-05-08|劳动节", "2027-09-26|国庆节", "2027-10-09|国庆节",
    };

    /** 在线更新拉到的额外数据（由 HolidayUpdater 写入；覆盖内置年份之外的新年份 / 修正） */
    private static volatile java.util.Map<String, String> extraOff = new java.util.HashMap<String, String>();
    private static volatile java.util.Set<String> extraWork = new java.util.HashSet<String>();

    public static void setExtra(java.util.Map<String, String> off, java.util.Set<String> work) {
        extraOff = off;
        extraWork = work;
    }

    /** 是否法定节假日（放假）：内置 ∪ 在线更新缓存 */
    public static boolean isHoliday(String ymd) {
        if (ymd == null) return false;
        String p = ymd + "|";
        for (String s : OFF_DAYS) if (s.startsWith(p)) return true;
        return extraOff.containsKey(ymd);
    }

    /** 是否调休上班的周末（原本是周末，但国家安排上班）：内置 ∪ 在线更新缓存 */
    public static boolean isMakeupWorkday(String ymd) {
        if (ymd == null) return false;
        String p = ymd + "|";
        for (String s : WORK_WEEKENDS) if (s.startsWith(p)) return true;
        return extraWork.contains(ymd);
    }

    /** 节假日名称（不是节假日返回空串） */
    public static String nameOf(String ymd) {
        if (ymd == null) return "";
        String p = ymd + "|";
        for (String s : OFF_DAYS) if (s.startsWith(p)) return s.substring(p.length());
        String n = extraOff.get(ymd);
        return n == null ? "" : n;
    }

    public static String[] offDays() { return OFF_DAYS; }
    public static String[] workWeekends() { return WORK_WEEKENDS; }
}
