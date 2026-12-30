package com.harness.ccmtvcheckin;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 开机 / 换时区 / 重装后把闹钟重新排好（系统重启会丢掉所有闹钟） */
public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        Prefs f = Prefs.load(context);
        Scheduler.apply(context, f);
        Logs.add(context, "开机/重启后已重新安排定时");
    }
}
