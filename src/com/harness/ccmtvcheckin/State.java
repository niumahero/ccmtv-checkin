package com.harness.ccmtvcheckin;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 运行状态：记录每个时段「最近一次成功完成的日期」（yyyy-MM-dd）。
 *
 * 用来做两件事：
 *   1. 今天已经做完了 → 重排闹钟时直接排到下一个工作日，不会在同一天再折腾一遍
 *   2. 早上签到成功之后，后面的后备档位就知道该让位了
 */
public class State {

    private static final String SP = "ccmtv_state";

    public static String doneDate(Context c, String slot) {
        return c.getSharedPreferences(SP, Context.MODE_PRIVATE).getString("done_" + slot, "");
    }

    public static void setDone(Context c, String slot, String date) {
        c.getSharedPreferences(SP, Context.MODE_PRIVATE).edit()
                .putString("done_" + slot, date).apply();
    }

    public static void clearDone(Context c, String slot) {
        c.getSharedPreferences(SP, Context.MODE_PRIVATE).edit()
                .remove("done_" + slot).apply();
    }

    public static String today() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(new Date());
    }
}
