package com.harness.ccmtvcheckin;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import java.util.Calendar;
import java.util.Random;

/**
 * 定时任务安排。
 *
 * ★ 为什么用 setAlarmClock 而不是 setExactAndAllowWhileIdle：
 *
 *   实测踩过 —— iQOO 手机上闹钟排好了（日志里"已安排签到 07:30"），
 *   但整夜 18 小时一次都没触发，直到第二天 11:01 被别的广播唤醒。
 *   也就是被厂商的省电/深度待机策略吞掉了。
 *
 *   setAlarmClock() 是 Android 里**权限最高**的定时 API —— 它被系统当作
 *   "用户的闹钟"对待：免疫 Doze、免疫绝大多数厂商省电策略。
 *   代价是状态栏会显示一个小闹钟图标 ⏰（为了准点，这个代价可以接受）。
 *
 * ★ 随机时间（v1.1 起）：
 *   签到在 7:40 ~ 7:55 之间随机挑一个时刻；
 *   签退在 16:00 ~ 16:30 之间随机挑一个时刻。
 *   每次重排都重新摇一次，不再固定。
 *
 * ★ 多档后备：一次不够就多来几次。
 *   随机目标之后，再按偏移排几档后备（签到最多撑到 7:59:30，8:00 是硬死线）。
 *   每次执行前都会先查服务端状态，已经做过了就跳过，不会重复提交。
 *
 * ★ 周末：周六、周日不排闹钟。
 */
public class Scheduler {

    public static final String ACTION = "com.harness.ccmtvcheckin.ALARM";
    public static final String EXTRA_SLOT = "slot";     // "morning" | "evening"

    /** 每个时段的后备档位（相对随机目标的分钟偏移） */
    private static final int[] MORNING_OFFSETS = { 0, 5, 10 };
    private static final int[] EVENING_OFFSETS = { 0, 15, 30 };

    // 签到截止时间不写死了 —— 从 Prefs.morningDeadlineH/M 读（默认 08:00），各单位可自己改

    private static PendingIntent pi(Context c, String slot, int idx, int total) {
        boolean morning = "morning".equals(slot);
        Intent i = new Intent(c, AlarmReceiver.class)
                .setAction(ACTION)
                .putExtra(EXTRA_SLOT, slot)
                .putExtra("idx", idx)
                .putExtra("total", total);
        return PendingIntent.getBroadcast(
                c,
                (morning ? 1000 : 2000) + idx,
                i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static int[] offsets(String slot) {
        return "morning".equals(slot) ? MORNING_OFFSETS : EVENING_OFFSETS;
    }

    public static int tierCount(String slot) { return offsets(slot).length; }

    /** 这个时段的随机窗口（自 0 点起的分钟数）[start, end] */
    private static int[] window(Prefs f, boolean morning) {
        if (morning) {
            return new int[]{ f.morningStartH * 60 + f.morningStartM,
                              f.morningEndH * 60 + f.morningEndM };
        }
        return new int[]{ f.eveningStartH * 60 + f.eveningStartM,
                          f.eveningEndH * 60 + f.eveningEndM };
    }

    private static String dateKey(Calendar c) {
        return String.format("%04d-%02d-%02d",
                c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    private static String fmt(int minutes) {
        return String.format("%02d:%02d", minutes / 60, minutes % 60);
    }

    /** 窗口的文字形式，比如 "07:40~07:55" */
    public static String windowText(Prefs f, boolean morning) {
        int[] w = window(f, morning);
        return fmt(w[0]) + "~" + fmt(w[1]);
    }

    private static String timeText(Calendar t) {
        return String.format("%02d-%02d %02d:%02d:%02d",
                t.get(Calendar.MONTH) + 1, t.get(Calendar.DAY_OF_MONTH),
                t.get(Calendar.HOUR_OF_DAY), t.get(Calendar.MINUTE), t.get(Calendar.SECOND));
    }

    /**
     * 找出下一次该执行的那一天（返回当天 0 点的 Calendar）。
     *
     * @param fromTomorrow true = 从明天开始找（今天的档位已经用完了）
     *
     * 跳过规则：
     *   - skipWeekends 开着时跳过周六、周日
     *   - 这一天已经在 State 里记为「已完成」→ 跳过
     *   - 是今天且窗口已经结束 → 跳过
     */
    private static Calendar pickDay(Context c, String slot, Prefs f, boolean fromTomorrow) {
        Calendar now = Calendar.getInstance();
        Calendar day = (Calendar) now.clone();
        day.set(Calendar.HOUR_OF_DAY, 0);
        day.set(Calendar.MINUTE, 0);
        day.set(Calendar.SECOND, 0);
        day.set(Calendar.MILLISECOND, 0);
        if (fromTomorrow) day.add(Calendar.DAY_OF_YEAR, 1);

        String done = State.doneDate(c, slot);
        int[] win = window(f, "morning".equals(slot));

        for (int i = 0; i < 30; i++) {
            int dow = day.get(Calendar.DAY_OF_WEEK);
            String key = dateKey(day);
            boolean weekend = (dow == Calendar.SATURDAY || dow == Calendar.SUNDAY);
            // 法定节假日：永远跳过（含调休连休的周末）
            if (f.skipHolidays && Holidays.isHoliday(key)) {
                day.add(Calendar.DAY_OF_YEAR, 1);
                continue;
            }
            // 周末跳过；但调休上班的周末按工作日算，要打卡
            if (f.skipWeekends && weekend && !Holidays.isMakeupWorkday(key)) {
                day.add(Calendar.DAY_OF_YEAR, 1);
                continue;
            }
            if (f.isSkippedDate(key)) {                    // 请假日期：不排闹钟
                day.add(Calendar.DAY_OF_YEAR, 1);
                continue;
            }
            if (key.equals(done)) {
                day.add(Calendar.DAY_OF_YEAR, 1);
                continue;
            }
            if (i == 0) {
                // 今天：窗口已经过了就不能再排今天
                Calendar end = (Calendar) day.clone();
                end.set(Calendar.HOUR_OF_DAY, win[1] / 60);
                end.set(Calendar.MINUTE, win[1] % 60);
                end.set(Calendar.SECOND, 59);
                end.set(Calendar.MILLISECOND, 999);
                if (end.getTimeInMillis() <= System.currentTimeMillis()) {
                    day.add(Calendar.DAY_OF_YEAR, 1);
                    continue;
                }
            }
            return day;
        }
        return day;
    }

    /** 在给定那一天里，从窗口里摇一个随机时刻 */
    private static Calendar pickTime(Calendar day, Prefs f, boolean morning) {
        int[] win = window(f, morning);
        int startMin = win[0], endMin = win[1];
        if (endMin < startMin) endMin = startMin;

        Calendar now = Calendar.getInstance();
        boolean isToday = dateKey(day).equals(dateKey(now));
        if (isToday) {
            int nowMin = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
            if (startMin < nowMin + 1) startMin = nowMin + 1;
            if (startMin > endMin) startMin = endMin;
        }

        Random rnd = new Random(System.nanoTime() ^ (long) (Math.random() * 1e9));
        int minute = startMin + (endMin > startMin ? rnd.nextInt(endMin - startMin + 1) : 0);

        Calendar t = (Calendar) day.clone();
        t.set(Calendar.HOUR_OF_DAY, minute / 60);
        t.set(Calendar.MINUTE, minute % 60);
        t.set(Calendar.SECOND, rnd.nextInt(50));
        t.set(Calendar.MILLISECOND, 0);

        // 摇出来的时刻已经过去了（今天且很接近）→ 往后挪一点
        if (t.getTimeInMillis() <= System.currentTimeMillis()) {
            t.setTimeInMillis(System.currentTimeMillis() + 20000L);
        }
        return t;
    }

    private static void setTier(Context c, String slot, int idx, int total, long at) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent p = pi(c, slot, idx, total);
        try {
            Intent show = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            PendingIntent showPi = PendingIntent.getActivity(
                    c, 900 + idx, show,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            am.setAlarmClock(new AlarmManager.AlarmClockInfo(at, showPi), p);
        } catch (Throwable t) {
            try { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p); }
            catch (Throwable ignored) { }
        }
    }

    /** 按随机目标排好各个档位（最后一档由 total 告诉接收器） */
    private static void scheduleTiers(Context c, String slot, Prefs f, Calendar target) {
        boolean morning = "morning".equals(slot);
        int[] offs = offsets(slot);
        long base = target.getTimeInMillis();

        long deadline = Long.MAX_VALUE;
        if (morning) {
            int dlMin = f.morningDeadlineMin();                       // 默认 08:00，可配置
            Calendar d = (Calendar) target.clone();
            d.set(Calendar.HOUR_OF_DAY, dlMin / 60);
            d.set(Calendar.MINUTE, dlMin % 60);
            d.set(Calendar.SECOND, 0);
            d.set(Calendar.MILLISECOND, 0);
            deadline = d.getTimeInMillis() - 30000L;                  // 最多到截止前 30 秒
            if (deadline <= base) deadline = base;                    // 目标本身就很晚 → 至少保住主档
        }

        long[] times = new long[offs.length];
        int n = 0;
        long prev = -1;
        for (int i = 0; i < offs.length; i++) {
            long at = base + offs[i] * 60000L;
            if (at > deadline) at = deadline;
            if (at <= prev) continue;
            if (at <= System.currentTimeMillis()) continue;
            times[n++] = at;
            prev = at;
        }

        for (int i = 0; i < n; i++) setTier(c, slot, i, n, times[i]);

        // 多余的老档位清掉
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am != null) {
            for (int j = n; j < offs.length; j++) am.cancel(pi(c, slot, j, 0));
        }

        if (n == 0) {
            Logs.add(c, "⚠️ " + (morning ? "签到" : "签退") + " 没有可用的档位（都过期了）");
        }
    }

    /** 排好下一次（从今天开始找） */
    public static void schedule(Context c, String slot, Prefs f) {
        boolean morning = "morning".equals(slot);
        Calendar day = pickDay(c, slot, f, false);
        Calendar t = pickTime(day, f, morning);
        scheduleTiers(c, slot, f, t);
        Logs.add(c, "已安排" + (morning ? "签到" : "签退") + " " + timeText(t)
                + "（随机窗口 " + windowText(f, morning) + "）");
    }

    /** 排好下一次（从明天开始找）—— 当天的档位已经用完时调用 */
    public static void scheduleNext(Context c, String slot, Prefs f) {
        boolean morning = "morning".equals(slot);
        Calendar day = pickDay(c, slot, f, true);
        Calendar t = pickTime(day, f, morning);
        scheduleTiers(c, slot, f, t);
        Logs.add(c, "已安排下次" + (morning ? "签到" : "签退") + " " + timeText(t)
                + "（随机窗口 " + windowText(f, morning) + "）");
    }

    public static void cancel(Context c, String slot) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        for (int i = 0; i < tierCount(slot); i++) am.cancel(pi(c, slot, i, 0));
    }

    /** 取消 fromIdx 及之后的后备档位（任务已经完成时用） */
    public static void cancelFrom(Context c, String slot, int fromIdx) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        for (int i = Math.max(0, fromIdx); i < tierCount(slot); i++) am.cancel(pi(c, slot, i, 0));
    }

    /** 按当前配置把所有闹钟排好 */
    public static void apply(Context c, Prefs f) {
        if (f.morningEnabled) schedule(c, "morning", f);
        else cancel(c, "morning");
        if (f.eveningEnabled) schedule(c, "evening", f);
        else cancel(c, "evening");
    }
}
