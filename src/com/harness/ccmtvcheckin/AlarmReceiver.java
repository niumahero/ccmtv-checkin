package com.harness.ccmtvcheckin;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.wifi.WifiManager;
import android.os.PowerManager;

import java.util.Calendar;

/**
 * 闹钟到点：在后台线程跑签到/签退，然后把结果弹成通知。
 *
 * 注意 onReceive 是在主线程上的，网络请求必须另开线程。
 *
 * ★ 这里会主动申请两种锁：
 *   - WakeLock：闹钟只保证把 CPU 唤醒一瞬间，锁能保证整个网络流程跑完
 *   - WifiLock：实测踩过 —— 平板在深度待机时 WiFi 会被关掉，闹钟响了
 *     但网络是断的（日志里连续三档都是「连不上网络」）。持有 WifiLock
 *     会告诉系统"别关 WiFi 无线电"，给它一个恢复的机会。
 *   两个锁都在流程结束后释放，不会常驻耗电。
 *
 * ★ v1.1 起：
 *   - 周六、周日直接跳过（不签到、不签退）
 *   - 一次执行完之后：
 *       成功 → 取消今天剩下的后备档位，安排下一次（明天，自动跳过周末）
 *       失败 → 还有后备档位就等它，最后一档也失败就安排下一次
 */
public class AlarmReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(final Context context, Intent intent) {
        if (intent == null || !Scheduler.ACTION.equals(intent.getAction())) return;

        final String slot = intent.getStringExtra(Scheduler.EXTRA_SLOT);
        final boolean isMorning = !"evening".equals(slot);
        final String label = isMorning ? "签到" : "签退";
        final int idx = intent.getIntExtra("idx", 0);
        final int total = intent.getIntExtra("total", Scheduler.tierCount(slot));
        final boolean isLast = idx >= total - 1;

        final Prefs f = Prefs.load(context);
        final Calendar now = Calendar.getInstance();

        // ── 法定节假日 / 周末 / 请假日期 守卫 ──
        final String todayYmd = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.CHINA).format(now.getTime());
        int dow = now.get(Calendar.DAY_OF_WEEK);
        boolean weekend = (dow == Calendar.SATURDAY || dow == Calendar.SUNDAY);
        String reason = null;
        if (f.skipHolidays && Holidays.isHoliday(todayYmd)) {
            reason = "今天是法定节假日「" + Holidays.nameOf(todayYmd) + "」（" + todayYmd + "）";
        } else if (f.skipWeekends && weekend && !Holidays.isMakeupWorkday(todayYmd)) {
            reason = "今天是周" + (dow == Calendar.SATURDAY ? "六" : "日") + "（" + todayYmd + "）";
        } else if (f.isSkippedDate(todayYmd)) {
            reason = "今天是请假日期（" + todayYmd + "）";
        }
        if (reason != null) {
            Logs.add(context, reason + "，跳过" + label);
            // 别让今天的档位白占着 —— 直接安排到下一个工作日
            if (isMorning && f.morningEnabled) Scheduler.scheduleNext(context, "morning", f);
            if (!isMorning && f.eveningEnabled) Scheduler.scheduleNext(context, "evening", f);
            return;
        }

        // ── 时间窗口守卫（阈值可配置，默认：签到 08:00 截止、签退 16:00 起） ──
        int hour = now.get(Calendar.HOUR_OF_DAY);
        int nowMin = hour * 60 + now.get(Calendar.MINUTE);
        if (isMorning && nowMin >= f.morningDeadlineMin()) {
            Logs.add(context, "已过签到截止时间（现在 " + String.format("%02d:%02d", hour, now.get(Calendar.MINUTE)) + "），跳过");
            if (isLast && f.morningEnabled) Scheduler.scheduleNext(context, "morning", f);
            return;
        }
        if (!isMorning && nowMin < f.eveningEarliestMin()) {
            Logs.add(context, "还没到签退时间（现在 " + String.format("%02d:%02d", hour, now.get(Calendar.MINUTE)) + "），跳过");
            if (isLast && f.eveningEnabled) Scheduler.scheduleNext(context, "evening", f);
            return;
        }

        // 申请锁（失败也不影响主流程）
        final PowerManager.WakeLock wake = acquireWake(context);
        final WifiManager.WifiLock wifi = acquireWifi(context);

        Logs.add(context, "开始执行" + label + "（第 " + (idx + 1) + "/" + total + " 档）");
        final PendingResult pr = goAsync();
        new Thread(new Runnable() {
            @Override
            public void run() {
                Checkin.Result r = null;
                boolean done = false;
                try {
                    // wantCheckout = 这次想要的是不是签退。
                    // 服务端会根据当前状态自己决定做签到还是签退，
                    // 如果它做的不是我们想要的，Checkin 里会再补交一次。
                    r = Checkin.run(f, false, !isMorning);
                    done = r.ok;

                    if (r.ok) {
                        String msg = r.message == null ? "" : r.message;
                        if (msg.contains("已经完成了")) {
                            // 之前某一档（或手动）已经做过了 —— 只记日志，不再弹通知打扰
                            State.setDone(context, slot, State.today());
                            Logs.add(context, "⏭ " + label + "今天已经完成过，本次跳过");
                        } else {
                            State.setDone(context, slot, State.today());
                            String title = "✅ 自动" + label;
                            Logs.add(context, title + "：" + r.message);
                            Notifier.show(context, title, r.message);
                        }
                    } else {
                        String title = "❌ 自动" + label;
                        Logs.add(context, title + "：" + r.message);
                        Notifier.show(context, title, r.message);
                    }
                } catch (Throwable t) {
                    Logs.add(context, "执行异常：" + t);
                    Notifier.show(context, "❌ 自动" + label + " 出错", String.valueOf(t));
                } finally {
                    try {
                        Prefs f2 = Prefs.load(context);
                        if (done) {
                            // 做完了：今天剩下的后备档位取消，直接安排下一次
                            Scheduler.cancelFrom(context, slot, idx + 1);
                            if (isMorning && f2.morningEnabled) Scheduler.scheduleNext(context, "morning", f2);
                            if (!isMorning && f2.eveningEnabled) Scheduler.scheduleNext(context, "evening", f2);
                        } else if (isLast) {
                            // 最后一档也失败了：安排下一次
                            if (isMorning && f2.morningEnabled) Scheduler.scheduleNext(context, "morning", f2);
                            if (!isMorning && f2.eveningEnabled) Scheduler.scheduleNext(context, "evening", f2);
                        }
                    } catch (Throwable ignored) { }
                    release(wake);
                    releaseWifi(wifi);
                    try { pr.finish(); } catch (Throwable ignored) { }
                }
            }
        }).start();
    }

    private PowerManager.WakeLock acquireWake(Context c) {
        try {
            PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
            if (pm == null) return null;
            PowerManager.WakeLock wl = pm.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK, "ccmtv:checkin");
            wl.setReferenceCounted(false);
            wl.acquire(4 * 60 * 1000L);   // 最多持 4 分钟，防泄漏
            return wl;
        } catch (Throwable t) {
            return null;
        }
    }

    private void release(PowerManager.WakeLock wl) {
        try { if (wl != null && wl.isHeld()) wl.release(); } catch (Throwable ignored) { }
    }

    private WifiManager.WifiLock acquireWifi(Context c) {
        try {
            WifiManager wm = (WifiManager) c.getApplicationContext()
                    .getSystemService(Context.WIFI_SERVICE);
            if (wm == null) return null;
            int mode = WifiManager.WIFI_MODE_FULL_HIGH_PERF;
            WifiManager.WifiLock lock = wm.createWifiLock(mode, "ccmtv:checkin");
            lock.setReferenceCounted(false);
            lock.acquire();
            return lock;
        } catch (Throwable t) {
            return null;
        }
    }

    private void releaseWifi(WifiManager.WifiLock lock) {
        try { if (lock != null && lock.isHeld()) lock.release(); } catch (Throwable ignored) { }
    }
}
