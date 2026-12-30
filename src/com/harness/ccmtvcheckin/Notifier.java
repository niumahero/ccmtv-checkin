package com.harness.ccmtvcheckin;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.os.Build;

/**
 * 通知：把签到结果**弹出来**给用户看。
 *
 * Android 8 以后，"能不能弹出横幅"由**通知渠道的 importance** 决定：
 *   高(IMPORTANCE_HIGH) = 会弹出横幅 + 响铃 + 震动
 *   中/低             = 只在通知栏里静静躺着
 *
 * 而且渠道一旦创建，**改代码是不生效的**（系统不允许修改已存在渠道的重要性），
 * 所以这里每次都会检查一下，发现重要性不对就删掉重建。
 *
 * 另外 MIUI 还有一层自己的开关：
 *   设置 → 通知管理 → 考勤签到 → 允许「悬浮通知」
 */
public class Notifier {

    private static final String CHANNEL = "ccmtv_checkin_high";
    private static final int NOTIFY_ID = 20260919;

    public static void ensureChannel(Context c) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;

            NotificationChannel old = nm.getNotificationChannel(CHANNEL);
            if (old != null && old.getImportance() >= NotificationManager.IMPORTANCE_HIGH) {
                return;   // 已经是高重要性，不用动
            }
            if (old != null) nm.deleteNotificationChannel(CHANNEL);

            NotificationChannel ch = new NotificationChannel(
                    CHANNEL, "考勤签到（会弹出）", NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription("签到 / 签退的结果，会弹出横幅提醒");
            ch.enableLights(true);
            ch.enableVibration(true);
            ch.setShowBadge(true);
            ch.setBypassDnd(false);
            ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            try {
                ch.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                        new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build());
            } catch (Throwable ignored) { }
            nm.createNotificationChannel(ch);
        } catch (Throwable ignored) { }
    }

    public static void show(Context c, String title, String text) {
        try {
            ensureChannel(c);
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;

            PendingIntent pi = PendingIntent.getActivity(
                    c, 0,
                    new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            // 说明：这里曾经挂过 full-screen intent（锁屏全屏提醒页），
            // 但因为横幅已经能正常弹出，全屏页显得多余又打扰，已去掉。
            // 现在只发普通高重要性通知 —— 会弹横幅、有声音和震动。

            Notification.Builder b;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                b = new Notification.Builder(c, CHANNEL);
            } else {
                b = new Notification.Builder(c);
                // Android 8 以前靠这个让横幅弹出来
                b.setPriority(Notification.PRIORITY_HIGH);
                b.setDefaults(Notification.DEFAULT_ALL);
            }
            b.setSmallIcon(android.R.drawable.stat_notify_sync)
             .setContentTitle(title)
             .setContentText(text)
             .setStyle(new Notification.BigTextStyle().bigText(text))
             .setContentIntent(pi)
             .setAutoCancel(true)
             .setWhen(System.currentTimeMillis())
             .setShowWhen(true)
             .setTicker(title);

            // CATEGORY_ALARM 会让系统更倾向于把它当"重要提醒"弹出横幅
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                b.setCategory(Notification.CATEGORY_ALARM);
                b.setVisibility(Notification.VISIBILITY_PUBLIC);
                b.setColor(0xFF1976D2);
            }

            nm.notify(NOTIFY_ID, b.build());
        } catch (Throwable ignored) { }
    }
}
