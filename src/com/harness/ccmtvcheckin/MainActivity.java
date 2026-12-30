package com.harness.ccmtvcheckin;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.TimePicker;
import android.widget.Toast;

import java.util.Calendar;

/**
 * 界面（全部用代码构建，不依赖任何 XML 布局和 AndroidX）。
 *
 * 这个 App **完全不需要无障碍、不需要解锁、不需要模拟定位** ——
 * 它只是到点发两个 HTTP 请求，锁屏状态下照样能跑。
 *
 * v1.2：界面美化（海蓝渐变 + 白色圆角卡片 + 更清晰的排版）。
 */
public class MainActivity extends Activity {

    private static final int REQ_PICK_MAP = 4101;
    private static final String REPO_URL = "https://github.com/niumahero/ccmtv-checkin";

    private EditText etUser, etPass, etLng, etLat, etAddr, etGroup;
    private CheckBox cbMorning, cbEvening, cbWeekend, cbHoliday;
    private Button btnMorningTime, btnEveningTime;
    private Button btnMorningDeadline, btnEveningEarliest;
    private Button btnSkipDates;
    private TextView tvStatus;
    private TextView tvLog;
    private ScrollView logScroll;
    private FrameLayout contentArea;
    private ScrollView[] pageViews;
    private LinearLayout[] tabItems;
    private FrameLayout[] tabIconBoxes;
    private ImageView[] tabIcons;
    private TextView[] tabLabels;
    private int currentTab = 0;

    // ───────────────────────── 小工具 ─────────────────────────

    private int dp(float v) {
        return Math.round(getResources().getDisplayMetrics().density * v);
    }

    private int col(int resId) {
        return getColor(resId);
    }

    private LinearLayout card() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackgroundResource(R.drawable.card);
        l.setElevation(dp(2));
        l.setPadding(dp(18), dp(18), dp(18), dp(18));
        return l;
    }

    private LinearLayout.LayoutParams cardLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(16);
        return lp;
    }

    /** 分区标题：左侧一条蓝色渐变短竖条 + 深色加粗标题 */
    private LinearLayout sectionTitle(String t) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        View bar = new View(this);
        bar.setBackgroundResource(R.drawable.section_accent);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(4), dp(15));
        blp.rightMargin = dp(9);
        row.addView(bar, blp);

        TextView tv = new TextView(this);
        tv.setText(t);
        tv.setTextSize(15);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setTextColor(col(R.color.text_primary));
        tv.setLetterSpacing(0.03f);
        row.addView(tv);
        return row;
    }

    private CheckBox makeCheck(String text) {
        CheckBox cb = new CheckBox(this);
        cb.setText(text);
        cb.setTextSize(15);
        cb.setTextColor(col(R.color.text_primary));
        cb.setButtonTintList(ColorStateList.valueOf(col(R.color.primary)));
        return cb;
    }

    private Button makeButton(String text, boolean primary) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setLetterSpacing(0.02f);
        b.setBackgroundResource(primary ? R.drawable.btn_primary : R.drawable.btn_outline);
        b.setTextColor(primary ? Color.WHITE : col(R.color.primary));
        b.setPadding(dp(6), 0, dp(6), 0);
        try { b.setStateListAnimator(null); } catch (Throwable ignored) { }
        return b;
    }

    private Button makeChip() {
        Button b = new Button(this);
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setBackgroundResource(R.drawable.btn_chip);
        b.setTextColor(col(R.color.primary));
        b.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        b.setPadding(dp(16), 0, dp(16), 0);
        try { b.setStateListAnimator(null); } catch (Throwable ignored) { }
        return b;
    }

    private EditText addField(LinearLayout card, String labelText, String hint, boolean password) {
        return addField(card, labelText, hint, password, 14);
    }

    private EditText addField(LinearLayout card, String labelText, String hint, boolean password, int topMarginDp) {
        TextView label = new TextView(this);
        label.setText(labelText);
        label.setTextSize(12);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        label.setTextColor(col(R.color.text_secondary));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(topMarginDp);
        card.addView(label, lp);

        EditText e = new EditText(this);
        e.setHint(hint);
        e.setTextSize(16);
        e.setTextColor(col(R.color.text_primary));
        e.setHintTextColor(col(R.color.text_hint));
        e.setBackgroundResource(R.drawable.field_bg);
        e.setPadding(dp(14), dp(12), dp(14), dp(12));
        if (password) e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ep.topMargin = dp(6);
        card.addView(e, ep);
        return e;
    }

    /** 两列并排表单里的一个字段：纵向 = 标签 + 输入框，横向权重平分 */
    private EditText addFieldCol(LinearLayout row, String labelText, String hint, boolean password, float weight, int leftMarginDp) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, weight);
        if (leftMarginDp > 0) clp.leftMargin = dp(leftMarginDp);
        row.addView(col, clp);
        return addField(col, labelText, hint, password, 0);
    }

    /** 新建一个 Tab 页（ScrollView + 纵向容器），放进指定下标的页面槽位；由 selectTab 决定显示哪个 */
    private LinearLayout newPage(int idx) {
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setClipToPadding(false);
        sv.setVerticalScrollBarEnabled(false);
        sv.setVisibility(View.GONE);
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.VERTICAL);
        r.setPadding(dp(18), dp(16), dp(18), dp(28));
        sv.addView(r);
        contentArea.addView(sv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        pageViews[idx] = sv;
        return r;
    }

    /** 二级页面顶部的大标题 + 一句说明 */
    private LinearLayout pageHeader(String title, String subtitle) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(4), dp(6), dp(4), dp(2));

        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(24);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(col(R.color.text_primary));
        t.setLetterSpacing(0.02f);
        box.addView(t);

        TextView s = new TextView(this);
        s.setText(subtitle);
        s.setTextSize(12.5f);
        s.setTextColor(col(R.color.text_secondary));
        s.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(4);
        box.addView(s, slp);
        return box;
    }

    /** 「我的」页的设置行：圆角图标 + 标题/副标题 + 右箭头 */
    private LinearLayout settingsRow(int iconRes, String title, String subtitle) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundResource(R.drawable.row_bg);
        row.setClickable(true);
        row.setPadding(dp(4), dp(12), dp(4), dp(12));

        FrameLayout ibox = new FrameLayout(this);
        ibox.setBackgroundResource(R.drawable.row_icon_bg);
        ImageView iv = new ImageView(this);
        iv.setImageResource(iconRes);
        iv.setColorFilter(col(R.color.primary));
        ibox.addView(iv, new FrameLayout.LayoutParams(dp(21), dp(21), Gravity.CENTER));
        row.addView(ibox, new LinearLayout.LayoutParams(dp(40), dp(40)));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = dp(12);
        row.addView(texts, tlp);

        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextSize(15);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setTextColor(col(R.color.text_primary));
        texts.addView(tv);

        TextView sub = new TextView(this);
        sub.setText(subtitle);
        sub.setTextSize(12);
        sub.setTextColor(col(R.color.text_secondary));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(2);
        texts.addView(sub, slp);

        TextView arrow = new TextView(this);
        arrow.setText("›");
        arrow.setTextSize(24);
        arrow.setTextColor(col(R.color.text_hint));
        arrow.setPadding(dp(6), 0, dp(2), 0);
        row.addView(arrow);
        return row;
    }

    private View makeDivider() {
        View v = new View(this);
        v.setBackgroundColor(col(R.color.card_stroke));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        lp.leftMargin = dp(6);
        lp.rightMargin = dp(6);
        v.setLayoutParams(lp);
        return v;
    }

    /** 底部导航切换：显示对应页面并更新选中态 */
    private void selectTab(int idx) {
        if (pageViews == null || idx < 0 || idx >= pageViews.length) return;
        currentTab = idx;
        for (int i = 0; i < pageViews.length; i++) {
            pageViews[i].setVisibility(i == idx ? View.VISIBLE : View.GONE);
            boolean on = (i == idx);
            tabIconBoxes[i].setBackgroundResource(on ? R.drawable.nav_pill_bg : 0);
            tabIcons[i].setColorFilter(col(on ? R.color.primary : R.color.text_hint));
            tabLabels[i].setTextColor(col(on ? R.color.primary : R.color.text_secondary));
            tabLabels[i].setTypeface(on ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        }
    }

    @Override
    public void onBackPressed() {
        // 二级 Tab 上按返回先回首页；首页再按返回才退出
        if (currentTab != 0) { selectTab(0); return; }
        super.onBackPressed();
    }

    // ───────────────────────── 生命周期 ─────────────────────────

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Notifier.ensureChannel(this);
        // 启动先把历史日志裁到上限内（界面缓存 60 条 / checkin.log 200 条）
        Logs.trim(this);

        // 节假日数据：先载入本地缓存，再后台拉一次（>24h 才真的联网）
        HolidayUpdater.loadCache(this);
        HolidayUpdater.refreshAsync(this);

        // 现代应用外壳：上方内容区（4 个独立滚动页）+ 底部导航栏
        pageViews = new ScrollView[4];
        contentArea = new FrameLayout(this);
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundResource(R.drawable.bg_page);
        outer.addView(contentArea, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(outer);

        // ══ Tab 0：首页（Hero + 使用说明 + 当前状态） ══
        LinearLayout root = newPage(0);
        final LinearLayout homeRoot = root;

        // ── 顶部 Hero 区：深蓝渐变大卡片 + 圆角图标 + 版本胶囊 ──
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackgroundResource(R.drawable.hero_bg);
        header.setElevation(dp(5));
        header.setPadding(dp(16), dp(16), dp(16), dp(16));

        ImageView icon = new ImageView(this);
        icon.setImageResource(R.mipmap.ic_launcher);
        icon.setScaleType(ImageView.ScaleType.CENTER_CROP);
        icon.setBackgroundResource(R.drawable.icon_bg);
        icon.setClipToOutline(true);
        icon.setElevation(dp(2));
        header.addView(icon, new LinearLayout.LayoutParams(dp(62), dp(62)));

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = dp(14);
        header.addView(titles, tlp);

        String verNow = appVersion();

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvTitle = new TextView(this);
        tvTitle.setText("考勤助手");
        tvTitle.setTextSize(24);
        tvTitle.setTypeface(Typeface.DEFAULT_BOLD);
        tvTitle.setTextColor(Color.WHITE);
        tvTitle.setLetterSpacing(0.02f);
        titleRow.addView(tvTitle);

        if (!verNow.isEmpty()) {
            TextView tvVer = new TextView(this);
            tvVer.setText("v" + verNow);
            tvVer.setTextSize(11);
            tvVer.setTypeface(Typeface.DEFAULT_BOLD);
            tvVer.setTextColor(Color.WHITE);
            tvVer.setLetterSpacing(0.02f);
            tvVer.setBackgroundResource(R.drawable.pill_version);
            tvVer.setPadding(dp(9), dp(3), dp(9), dp(3));
            LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            vlp.leftMargin = dp(9);
            titleRow.addView(tvVer, vlp);
        }
        titles.addView(titleRow);

        TextView tvSub = new TextView(this);
        tvSub.setText("CCMTV 实习考勤 · 自动签到 / 签退");
        tvSub.setTextSize(12);
        tvSub.setTextColor(col(R.color.hero_text));
        tvSub.setLetterSpacing(0.02f);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(3);
        titles.addView(tvSub, subLp);

        root.addView(header);

        // ── 使用说明：三条要点 + 一个坐标小贴士（替代原来的大段文字墙） ──
        LinearLayout introCard = card();
        introCard.addView(sectionTitle("使用说明"));

        TextView intro = new TextView(this);
        intro.setText("· 到点由系统闹钟唤醒，纯后台完成签到 / 签退\n"
                + "· 不用无障碍、不用解锁、不用模拟定位\n"
                + "· 在设定窗口内随机时间提交，完成后发通知\n"
                + "· 时间窗口、周末 / 节假日、请假在「考勤」里调\n"
                + "· 首次使用：先到「我的 → 权限自检」确认权限，\n"
                + "  再到「账号」填好账号和地点，点「保存并启用」\n"
                + "· 「测试接口」只读不打卡；「立即执行」会真实提交");
        intro.setTextSize(12.5f);
        intro.setTextColor(col(R.color.text_secondary));
        intro.setLineSpacing(dp(4), 1f);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ilp.topMargin = dp(10);
        introCard.addView(intro, ilp);

        root.addView(introCard, cardLp());

        // ══ Tab 2：账号与位置 ══
        root = newPage(2);
        root.addView(pageHeader("账号与位置", "登录信息与打卡地点，只保存在本机"));
        LinearLayout accountCard = card();
        accountCard.addView(sectionTitle("登录与地点"));
        etUser = addField(accountCard, "登录用户名", "网页版登录用的账号", false);

        // 两列并排：密码 + 班次名
        LinearLayout rowPwd = new LinearLayout(this);
        rowPwd.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams pwdLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pwdLp.topMargin = dp(14);
        accountCard.addView(rowPwd, pwdLp);
        etPass = addFieldCol(rowPwd, "密码", "密码", true, 1f, 0);
        etGroup = addFieldCol(rowPwd, "班次名", "正常班", false, 1f, 12);

        // 两列并排：经度 + 纬度（GCJ-02）
        LinearLayout rowCoord = new LinearLayout(this);
        rowCoord.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams coordLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        coordLp.topMargin = dp(14);
        accountCard.addView(rowCoord, coordLp);
        etLng = addFieldCol(rowCoord, "经度（GCJ-02）", "例如 116.397128", false, 1f, 0);
        etLat = addFieldCol(rowCoord, "纬度（GCJ-02）", "例如 39.916527", false, 1f, 12);

        etAddr = addField(accountCard, "提交时携带的地址文本", "考勤记录里显示的地址文字", false);

        Button btnPickMap = makeButton("地图选点（自动填经纬度）", false);
        LinearLayout.LayoutParams pickLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46));
        pickLp.topMargin = dp(10);
        accountCard.addView(btnPickMap, pickLp);

        // 坐标小贴士：从首页挪到账号页，贴近地图选点按钮
        LinearLayout tip = new LinearLayout(this);
        tip.setOrientation(LinearLayout.VERTICAL);
        tip.setBackgroundResource(R.drawable.tip_bg);
        tip.setPadding(dp(13), dp(11), dp(13), dp(11));
        TextView tipTitle = new TextView(this);
        tipTitle.setText("坐标怎么填");
        tipTitle.setTextSize(12);
        tipTitle.setTypeface(Typeface.DEFAULT_BOLD);
        tipTitle.setTextColor(col(R.color.primary));
        tip.addView(tipTitle);
        TextView tipBody = new TextView(this);
        tipBody.setText("地图选点支持搜地名、定位当前位置或直接点选，底图坐标会自动换算成 GCJ-02；也可以手填（经度在前、纬度在后）。地址文本不会自动带出，沿用原值或手改。");
        tipBody.setTextSize(12);
        tipBody.setTextColor(col(R.color.text_secondary));
        tipBody.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams tblp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tblp.topMargin = dp(3);
        tip.addView(tipBody, tblp);
        LinearLayout.LayoutParams tiplp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tiplp.topMargin = dp(12);
        accountCard.addView(tip, tiplp);
        root.addView(accountCard, cardLp());

        Button btnSaveAccount = makeButton("保存并启用", true);
        LinearLayout.LayoutParams saLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(52));
        saLp.topMargin = dp(16);
        root.addView(btnSaveAccount, saLp);

        // ══ Tab 1：自动考勤 ══
        root = newPage(1);
        root.addView(pageHeader("自动考勤", "随机时间窗口与跳过规则；改完记得保存"));
        LinearLayout schedCard = card();
        schedCard.addView(sectionTitle("时间与跳过规则"));

        cbMorning = makeCheck("每天自动签到");
        LinearLayout.LayoutParams m1 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        m1.topMargin = dp(10);
        schedCard.addView(cbMorning, m1);

        btnMorningTime = makeChip();
        LinearLayout.LayoutParams m2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        m2.topMargin = dp(8);
        schedCard.addView(btnMorningTime, m2);

        btnMorningDeadline = makeChip();
        LinearLayout.LayoutParams m2b = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        m2b.topMargin = dp(6);
        schedCard.addView(btnMorningDeadline, m2b);

        cbEvening = makeCheck("每天自动签退");
        LinearLayout.LayoutParams m3 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        m3.topMargin = dp(16);
        schedCard.addView(cbEvening, m3);

        btnEveningTime = makeChip();
        LinearLayout.LayoutParams m4 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        m4.topMargin = dp(8);
        schedCard.addView(btnEveningTime, m4);

        btnEveningEarliest = makeChip();
        LinearLayout.LayoutParams m4b = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        m4b.topMargin = dp(6);
        schedCard.addView(btnEveningEarliest, m4b);

        View divider = new View(this);
        divider.setBackgroundColor(col(R.color.card_stroke));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        dlp.topMargin = dp(16);
        schedCard.addView(divider, dlp);

        cbWeekend = makeCheck("周末（周六、周日）不签到 / 不签退");
        LinearLayout.LayoutParams m5 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        m5.topMargin = dp(8);
        schedCard.addView(cbWeekend, m5);

        cbHoliday = makeCheck("法定节假日自动跳过（内置 2026–2027 年）");
        LinearLayout.LayoutParams m5a = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        m5a.topMargin = dp(8);
        schedCard.addView(cbHoliday, m5a);

        TextView tvHoliday = new TextView(this);
        tvHoliday.setText("内置 " + Holidays.offDays().length
                + " 天法定节假日；调休上班的周末按工作日算，要打卡。启动时自动在线更新（来源 holiday-cn）");
        tvHoliday.setTextSize(12);
        tvHoliday.setTextColor(col(R.color.text_secondary));
        LinearLayout.LayoutParams m5c = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        m5c.topMargin = dp(4);
        schedCard.addView(tvHoliday, m5c);

        btnSkipDates = makeChip();
        LinearLayout.LayoutParams m5b = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        m5b.topMargin = dp(6);
        schedCard.addView(btnSkipDates, m5b);

        root.addView(schedCard, cardLp());

        // ── 操作按钮 ──
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(16);
        root.addView(row, rlp);

        Button btnSave = makeButton("保存并启用", true);
        row.addView(btnSave, new LinearLayout.LayoutParams(0, dp(50), 1.2f));

        Button btnProbe = makeButton("测试接口", false);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, dp(50), 1f);
        plp.leftMargin = dp(8);
        row.addView(btnProbe, plp);

        Button btnRun = makeButton("立即执行", false);
        LinearLayout.LayoutParams runlp = new LinearLayout.LayoutParams(0, dp(50), 1f);
        runlp.leftMargin = dp(8);
        row.addView(btnRun, runlp);

        TextView runHint = new TextView(this);
        runHint.setText("测试接口只读，不产生考勤记录 · 立即执行会真实提交");
        runHint.setTextSize(11.5f);
        runHint.setTextColor(col(R.color.text_hint));
        runHint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams rhLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rhLp.topMargin = dp(8);
        root.addView(runHint, rhLp);

        // ══ Tab 3：我的（工具 / 关于） ══
        root = newPage(3);
        root.addView(pageHeader("我的", "工具、权限与关于"));

        LinearLayout toolsCard = card();
        toolsCard.addView(sectionTitle("工具与关于"));

        LinearLayout rowLogs = settingsRow(R.drawable.ic_row_log, "查看日志", "最近 25 条排程与执行记录，可清空");
        toolsCard.addView(rowLogs);
        toolsCard.addView(makeDivider());

        LinearLayout rowPerm = settingsRow(R.drawable.ic_row_perm, "权限自检", "通知权限 / 电池优化 / 精确闹钟");
        toolsCard.addView(rowPerm);
        toolsCard.addView(makeDivider());

        LinearLayout rowAbout = settingsRow(R.drawable.ic_row_info, "关于考勤助手", "作者 niumahero · 开源许可与数据署名");
        toolsCard.addView(rowAbout);

        root.addView(toolsCard, cardLp());

        TextView tvFooter = new TextView(this);
        tvFooter.setText("考勤助手" + (verNow.isEmpty() ? "" : " v" + verNow) + " · 作者 niumahero · MIT License");
        tvFooter.setTextSize(11);
        tvFooter.setTextColor(col(R.color.text_hint));
        tvFooter.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams footerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        footerLp.topMargin = dp(16);
        footerLp.bottomMargin = dp(4);
        root.addView(tvFooter, footerLp);

        // ── 状态卡片放在首页（此刻 root 指向「我的」页，所以显式加到 homeRoot） ──
        LinearLayout statusCard = card();
        statusCard.addView(sectionTitle("当前状态"));
        tvStatus = new TextView(this);
        tvStatus.setTextSize(12.5f);
        tvStatus.setTextColor(col(R.color.text_secondary));
        tvStatus.setLineSpacing(dp(3), 1.06f);
        LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stlp.topMargin = dp(8);
        statusCard.addView(tvStatus, stlp);

        // 最近日志：只展示最近 3 条，放在固定高度的圆角框里滚动，首页卡片高度恒定不随日志变长
        LinearLayout logHead = new LinearLayout(this);
        logHead.setOrientation(LinearLayout.HORIZONTAL);
        logHead.setGravity(Gravity.CENTER_VERTICAL);
        TextView logTitle = new TextView(this);
        logTitle.setText("最近日志");
        logTitle.setTextSize(12.5f);
        logTitle.setTypeface(Typeface.DEFAULT_BOLD);
        logTitle.setTextColor(col(R.color.text_primary));
        logHead.addView(logTitle);
        View logSpacer = new View(this);
        logHead.addView(logSpacer, new LinearLayout.LayoutParams(0, 1, 1f));
        TextView logMore = new TextView(this);
        logMore.setText("查看全部 ›");
        logMore.setTextSize(12);
        logMore.setTypeface(Typeface.DEFAULT_BOLD);
        logMore.setTextColor(col(R.color.primary));
        logMore.setPadding(dp(8), dp(4), dp(2), dp(4));
        logMore.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { showLogsDialog(); }
        });
        logHead.addView(logMore);
        LinearLayout.LayoutParams lhlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lhlp.topMargin = dp(14);
        statusCard.addView(logHead, lhlp);

        logScroll = new ScrollView(this);
        logScroll.setBackgroundResource(R.drawable.tip_bg);
        logScroll.setVerticalScrollBarEnabled(false);
        logScroll.setFillViewport(false);
        LinearLayout.LayoutParams logBoxLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(108));
        logBoxLp.topMargin = dp(6);
        statusCard.addView(logScroll, logBoxLp);

        tvLog = new TextView(this);
        tvLog.setTextSize(12);
        tvLog.setTextColor(col(R.color.text_secondary));
        tvLog.setLineSpacing(dp(3), 1f);
        tvLog.setPadding(dp(12), dp(10), dp(12), dp(10));
        logScroll.addView(tvLog, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        homeRoot.addView(statusCard, cardLp());

        // ── 底部导航栏（4 个 Tab：首页 / 考勤 / 账号 / 我的） ──
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setBackgroundColor(Color.WHITE);
        nav.setElevation(dp(14));
        nav.setPadding(dp(6), dp(6), dp(6), dp(6));
        outer.addView(nav, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(64)));

        int[] tabIconsRes = { R.drawable.ic_tab_home, R.drawable.ic_tab_schedule,
                R.drawable.ic_tab_account, R.drawable.ic_tab_more };
        String[] tabNames = { "首页", "考勤", "账号", "我的" };
        tabItems = new LinearLayout[4];
        tabIconBoxes = new FrameLayout[4];
        tabIcons = new ImageView[4];
        tabLabels = new TextView[4];
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setClickable(true);
            item.setPadding(0, dp(1), 0, dp(1));

            FrameLayout ibox = new FrameLayout(this);
            ImageView iv = new ImageView(this);
            iv.setImageResource(tabIconsRes[i]);
            iv.setColorFilter(col(R.color.text_hint));
            ibox.addView(iv, new FrameLayout.LayoutParams(dp(23), dp(23), Gravity.CENTER));
            item.addView(ibox, new LinearLayout.LayoutParams(dp(52), dp(30)));

            TextView tv = new TextView(this);
            tv.setText(tabNames[i]);
            tv.setTextSize(11);
            tv.setGravity(Gravity.CENTER);
            tv.setTextColor(col(R.color.text_secondary));
            item.addView(tv);

            item.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { selectTab(idx); }
            });
            nav.addView(item, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
            tabItems[i] = item;
            tabIconBoxes[i] = ibox;
            tabIcons[i] = iv;
            tabLabels[i] = tv;
        }
        selectTab(0);

        // 防止一打开就自动聚焦到第一个输入框、弹出键盘（还把列表滚歪了）：
        // 让首页根布局抢占「初始焦点」。只有在触摸模式下被点到的子控件才会拿焦点。
        homeRoot.setFocusableInTouchMode(true);
        homeRoot.requestFocus();
        getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);

        pageViews[0].post(new Runnable() {
            public void run() { pageViews[0].scrollTo(0, 0); }
        });

        final Prefs f = Prefs.load(this);
        etUser.setText(f.username);
        etPass.setText(f.password);
        etGroup.setText(f.groupName);
        etLng.setText(f.lng);
        etLat.setText(f.lat);
        etAddr.setText(f.address);
        cbMorning.setChecked(f.morningEnabled);
        cbEvening.setChecked(f.eveningEnabled);
        cbWeekend.setChecked(f.skipWeekends);
        cbHoliday.setChecked(f.skipHolidays);
        updateTimeButtons(f);

        if (Build.VERSION.SDK_INT >= 33) {
            try { requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1); }
            catch (Throwable ignored) { }
        }

        btnMorningTime.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { pick(true); }
        });
        btnEveningTime.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { pick(false); }
        });
        btnMorningDeadline.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { pickDeadline(); }
        });
        btnEveningEarliest.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { pickEarliest(); }
        });
        btnSave.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Prefs cur = read();
                cur.save(MainActivity.this);
                Scheduler.apply(MainActivity.this, cur);
                Toast.makeText(MainActivity.this, "已保存并安排好闹钟", Toast.LENGTH_SHORT).show();
                refresh();
            }
        });
        // 账号页的「保存并启用」与考勤页走同一套保存逻辑
        btnSaveAccount.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Prefs cur = read();
                cur.save(MainActivity.this);
                Scheduler.apply(MainActivity.this, cur);
                Toast.makeText(MainActivity.this, "已保存并安排好闹钟", Toast.LENGTH_SHORT).show();
                refresh();
            }
        });
        btnProbe.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { runAsync(true); }
        });
        btnRun.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { runAsync(false); }
        });
        rowLogs.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { showLogsDialog(); }
        });
        btnSkipDates.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { editSkipDates(); }
        });
        btnPickMap.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { openMapPicker(); }
        });
        rowPerm.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { checkPermissions(); }
        });
        rowAbout.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { showAbout(); }
        });

        refresh();

        // 第一次安装启动：自动检测权限，缺哪项就弹引导提示去开启
        if (!f.onboarded) firstRunPermissionCheck();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 每次回到界面都把闹钟按当前配置重排一遍，防止系统清掉后没人管
        Prefs f = Prefs.load(this);
        Scheduler.apply(this, f);
        refresh();
    }

    /** 打开内置地图选点页；把当前输入框里的坐标带过去做初始居中 */
    private void openMapPicker() {
        Intent it = new Intent(MainActivity.this, MapPickerActivity.class);
        it.putExtra(MapPickerActivity.EXTRA_LNG, etLng.getText().toString().trim());
        it.putExtra(MapPickerActivity.EXTRA_LAT, etLat.getText().toString().trim());
        startActivityForResult(it, REQ_PICK_MAP);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_PICK_MAP || resultCode != RESULT_OK || data == null) return;
        String lng = data.getStringExtra(MapPickerActivity.EXTRA_LNG);
        String lat = data.getStringExtra(MapPickerActivity.EXTRA_LAT);
        String addr = data.getStringExtra(MapPickerActivity.EXTRA_ADDR);
        if (lng == null || lat == null || lng.trim().isEmpty() || lat.trim().isEmpty()) return;
        // 只回填输入框，不落盘：用户点「保存并启用」才生效（不偷偷保存，也不触发任何提交）
        etLng.setText(lng.trim());
        etLat.setText(lat.trim());
        if (addr != null && !addr.trim().isEmpty()) etAddr.setText(addr.trim());
        Toast.makeText(MainActivity.this, "已回填坐标，点「保存并启用」后生效", Toast.LENGTH_SHORT).show();
    }

    // ───────────────────────── 逻辑 ─────────────────────────

    private Prefs read() {
        Prefs cur = Prefs.load(this);
        cur.username = etUser.getText().toString().trim();
        cur.password = etPass.getText().toString();
        cur.groupName = etGroup.getText().toString().trim();
        if (cur.groupName.isEmpty()) cur.groupName = "正常班";
        cur.lng = etLng.getText().toString().trim();
        cur.lat = etLat.getText().toString().trim();
        cur.address = etAddr.getText().toString().trim();
        cur.morningEnabled = cbMorning.isChecked();
        cur.eveningEnabled = cbEvening.isChecked();
        cur.skipWeekends = cbWeekend.isChecked();
        cur.skipHolidays = cbHoliday.isChecked();
        return cur;
    }

    /** 改时间窗口：先选「开始」还是「结束」，再弹时间选择器 */
    private void pick(final boolean morning) {
        final Prefs f = Prefs.load(this);
        String title = morning ? "签到时间窗口（随机）" : "签退时间窗口（随机）";
        final String[] items = new String[]{
                String.format("开始时间：%02d:%02d",
                        morning ? f.morningStartH : f.eveningStartH,
                        morning ? f.morningStartM : f.eveningStartM),
                String.format("结束时间：%02d:%02d",
                        morning ? f.morningEndH : f.eveningEndH,
                        morning ? f.morningEndM : f.eveningEndM)
        };
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setItems(items, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        final boolean isStart = (which == 0);
                        int hh = morning ? (isStart ? f.morningStartH : f.morningEndH)
                                         : (isStart ? f.eveningStartH : f.eveningEndH);
                        int mm = morning ? (isStart ? f.morningStartM : f.morningEndM)
                                         : (isStart ? f.eveningStartM : f.eveningEndM);
                        new TimePickerDialog(MainActivity.this, new TimePickerDialog.OnTimeSetListener() {
                            public void onTimeSet(TimePicker tp, int h, int m) {
                                Prefs cur = Prefs.load(MainActivity.this);
                                if (morning) {
                                    if (isStart) { cur.morningStartH = h; cur.morningStartM = m; }
                                    else { cur.morningEndH = h; cur.morningEndM = m; }
                                    normalizeMorning(cur);
                                } else {
                                    if (isStart) { cur.eveningStartH = h; cur.eveningStartM = m; }
                                    else { cur.eveningEndH = h; cur.eveningEndM = m; }
                                    normalizeEvening(cur);
                                }
                                cur.save(MainActivity.this);
                                Scheduler.apply(MainActivity.this, cur);
                                updateTimeButtons(cur);
                                refresh();
                            }
                        }, hh, mm, true).show();
                    }
                }).show();
    }

    /** 规范化签到约束：窗口结束 ≤ 截止前 1 分钟；开始 ≤ 结束 */
    private static void normalizeMorning(Prefs cur) {
        int dl = cur.morningDeadlineMin();
        if (dl < 1) dl = 1;
        int s = cur.morningStartH * 60 + cur.morningStartM;
        int e = cur.morningEndH * 60 + cur.morningEndM;
        int maxEnd = Math.max(0, dl - 1);
        if (e > maxEnd) e = maxEnd;
        if (s > e) s = e;
        cur.morningStartH = s / 60; cur.morningStartM = s % 60;
        cur.morningEndH = e / 60;   cur.morningEndM = e % 60;
        cur.morningDeadlineH = dl / 60; cur.morningDeadlineM = dl % 60;
    }

    /** 规范化签退约束：窗口开始 ≥ 最早时间；结束 ≥ 开始 */
    private static void normalizeEvening(Prefs cur) {
        int earliest = cur.eveningEarliestMin();
        int s = cur.eveningStartH * 60 + cur.eveningStartM;
        int e = cur.eveningEndH * 60 + cur.eveningEndM;
        if (s < earliest) s = earliest;
        if (e < s) e = s;
        cur.eveningStartH = s / 60; cur.eveningStartM = s % 60;
        cur.eveningEndH = e / 60;   cur.eveningEndM = e % 60;
    }

    /** 改「签到截止时间」 */
    private void pickDeadline() {
        final Prefs f = Prefs.load(this);
        new TimePickerDialog(this, new TimePickerDialog.OnTimeSetListener() {
            public void onTimeSet(TimePicker tp, int h, int m) {
                Prefs cur = Prefs.load(MainActivity.this);
                cur.morningDeadlineH = h;
                cur.morningDeadlineM = m;
                normalizeMorning(cur);
                cur.save(MainActivity.this);
                Scheduler.apply(MainActivity.this, cur);
                updateTimeButtons(cur);
                refresh();
            }
        }, f.morningDeadlineH, f.morningDeadlineM, true).show();
    }

    /** 改「签退最早时间」 */
    private void pickEarliest() {
        final Prefs f = Prefs.load(this);
        new TimePickerDialog(this, new TimePickerDialog.OnTimeSetListener() {
            public void onTimeSet(TimePicker tp, int h, int m) {
                Prefs cur = Prefs.load(MainActivity.this);
                cur.eveningEarliestH = h;
                cur.eveningEarliestM = m;
                normalizeEvening(cur);
                cur.save(MainActivity.this);
                Scheduler.apply(MainActivity.this, cur);
                updateTimeButtons(cur);
                refresh();
            }
        }, f.eveningEarliestH, f.eveningEarliestM, true).show();
    }

    private void updateTimeButtons(Prefs f) {
        btnMorningTime.setText("签到窗口   " + Scheduler.windowText(f, true) + "   ·   点击修改");
        btnMorningDeadline.setText(String.format("签到截止   %02d:%02d   ·   点击修改（过期不提交）",
                f.morningDeadlineH, f.morningDeadlineM));
        btnEveningTime.setText("签退窗口   " + Scheduler.windowText(f, false) + "   ·   点击修改");
        btnEveningEarliest.setText(String.format("签退最早   %02d:%02d   ·   点击修改（之前不提交）",
                f.eveningEarliestH, f.eveningEarliestM));
        btnSkipDates.setText("请假日期   " + (f.skipDates.isEmpty() ? "无" : skipDatesCount(f.skipDates) + " 天")
                + "   ·   点击修改（不打卡的日期）");
    }

    private static int skipDatesCount(String s) {
        if (s == null || s.trim().isEmpty()) return 0;
        return s.split(",").length;
    }

    /** 把用户输入的日期清洗成标准的 "yyyy-MM-dd,yyyy-MM-dd"（去重、排序、丢掉非法项） */
    private static String normalizeDates(String raw) {
        if (raw == null) return "";
        java.util.TreeSet<String> set = new java.util.TreeSet<String>();
        for (String s : raw.split("[,，;；\\s]+")) {
            s = s.trim();
            if (s.matches("\\d{4}-\\d{2}-\\d{2}")) set.add(s);
        }
        StringBuilder sb = new StringBuilder();
        for (String s : set) {
            if (sb.length() > 0) sb.append(',');
            sb.append(s);
        }
        return sb.toString();
    }

    /** 「请假日期」编辑框：不打卡的日期，逗号分隔的 yyyy-MM-dd */
    private void editSkipDates() {
        final Prefs f = Prefs.load(this);
        final EditText et = new EditText(this);
        et.setText(f.skipDates);
        et.setHint("例如 2027-01-01,2027-01-02");
        et.setTextSize(14);
        et.setSingleLine(false);

        new AlertDialog.Builder(this)
                .setTitle("请假日期")
                .setMessage("这些日期不签到也不签退（请假等），多个用逗号分隔，格式 2027-01-05")
                .setView(et)
                .setPositiveButton("保存", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        Prefs cur = Prefs.load(MainActivity.this);
                        cur.skipDates = normalizeDates(et.getText().toString());
                        cur.save(MainActivity.this);
                        Scheduler.apply(MainActivity.this, cur);
                        updateTimeButtons(cur);
                        refresh();
                    }
                })
                .setNeutralButton("清空", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        Prefs cur = Prefs.load(MainActivity.this);
                        cur.skipDates = "";
                        cur.save(MainActivity.this);
                        Scheduler.apply(MainActivity.this, cur);
                        updateTimeButtons(cur);
                        refresh();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    // ───────────────────────── 权限自检 ─────────────────────────

    private boolean notificationsEnabled() {
        try {
            android.app.NotificationManager nm = (android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            return nm != null && nm.areNotificationsEnabled();
        } catch (Throwable t) { return true; }
    }

    private boolean batteryIgnored() {
        try {
            android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
            return pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
        } catch (Throwable t) { return true; }
    }

    private boolean exactAlarmOk() {
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                android.app.AlarmManager am = (android.app.AlarmManager) getSystemService(ALARM_SERVICE);
                return am != null && am.canScheduleExactAlarms();
            }
            return true;
        } catch (Throwable t) { return true; }
    }

    private void openNotificationSettings() {
        try {
            Intent it;
            if (Build.VERSION.SDK_INT >= 26) {
                it = new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, getPackageName());
            } else {
                it = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.parse("package:" + getPackageName()));
            }
            startActivity(it);
        } catch (Throwable t) { openAppDetails(); }
    }

    private void openBatterySettings() {
        try {
            startActivity(new Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    android.net.Uri.parse("package:" + getPackageName())));
        } catch (Throwable t) {
            try {
                startActivity(new Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            } catch (Throwable ignored) { openAppDetails(); }
        }
    }

    private void openExactAlarmSettings() {
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                startActivity(new Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                        android.net.Uri.parse("package:" + getPackageName())));
            } else openAppDetails();
        } catch (Throwable t) { openAppDetails(); }
    }

    private void openAppDetails() {
        try {
            startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:" + getPackageName())));
        } catch (Throwable ignored) { }
    }

    /** 权限自检：列出现在状态，点哪一项跳对应的系统设置 */
    private void checkPermissions() {
        final boolean notif = notificationsEnabled();
        final boolean batt = batteryIgnored();
        final boolean alarm = exactAlarmOk();
        String[] items = new String[]{
                (notif ? "✅ " : "❌ ") + "通知权限：" + (notif ? "已开启" : "未开启") + "（点击设置）",
                (batt ? "✅ " : "❌ ") + "电池优化：" + (batt ? "已忽略（无限制）" : "未忽略") + "（点击设置）",
                (alarm ? "✅ " : "❌ ") + "精确闹钟：" + (alarm ? "允许" : "不允许") + "（点击设置）",
                "⚙️ 自启动 / 悬浮通知：无法检测，点这里打开应用详情手动确认"
        };
        new AlertDialog.Builder(this)
                .setTitle("权限自检")
                .setItems(items, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        if (which == 0) openNotificationSettings();
                        else if (which == 1) openBatterySettings();
                        else if (which == 2) openExactAlarmSettings();
                        else openAppDetails();
                    }
                })
                .setPositiveButton("关闭", null)
                .show();
    }

    private void runAsync(final boolean dryRun) {
        final Prefs cur = read();
        cur.save(this);
        Scheduler.apply(this, cur);

        tvStatus.setText("正在执行…");
        new Thread(new Runnable() {
            public void run() {
                // 手动执行时按当前钟点判断"想要的是签到还是签退"
                final boolean wantCheckout = Calendar.getInstance()
                        .get(Calendar.HOUR_OF_DAY) >= 12;
                final Checkin.Result r = Checkin.run(cur, dryRun, wantCheckout);
                runOnUiThread(new Runnable() {
                    public void run() {
                        String tag = dryRun ? "接口测试（只查询）" : "手动执行";
                        String head = dryRun ? "（测试）" : "";
                        Logs.add(MainActivity.this, tag + "：" + (r.ok ? "成功" : "失败") + " " + r.message);
                        if (!dryRun && r.ok) {
                            // 手动做完了也记一笔，避免当天闹钟再重复折腾
                            State.setDone(MainActivity.this, wantCheckout ? "evening" : "morning", State.today());
                        }
                        // 手动执行也发通知 —— 这样你随时能验证通知功能是否正常
                        Notifier.show(MainActivity.this,
                                (r.ok ? "✅ " : "❌ ") + head + (dryRun ? "接口测试" : "自动考勤"),
                                r.message);
                        Toast.makeText(MainActivity.this,
                                (r.ok ? "✅ " : "❌ ") + r.message, Toast.LENGTH_LONG).show();
                        refresh();
                    }
                });
            }
        }).start();
    }

    /** 读取安装包的 versionName（读不到就返回空串，界面不显示版本号） */
    private String appVersion() {
        try {
            String v = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            return v == null ? "" : v;
        } catch (Throwable t) {
            return "";
        }
    }

    /** 「关于」弹窗：作者、项目主页、反馈入口、许可与第三方署名 */
    private void showAbout() {
        String ver = appVersion();
        String msg = "考勤助手" + (ver.isEmpty() ? "" : " v" + ver) + "\n"
                + "作者：niumahero（GitHub）\n"
                + "项目主页：" + REPO_URL + "\n"
                + "问题反馈：" + REPO_URL + "/issues\n\n"
                + "Android 学习项目：纯 Java 表单请求 + 定时任务 + 地图选点。\n"
                + "· 内置地图选点：点选 / 搜地名 / 定位当前位置，回填 GCJ-02 坐标\n"
                + "· 使用 setAlarmClock 定时，通过普通 HTTP 表单完成签到 / 签退\n"
                + "· 仅供学习与技术交流，请在本人账号、遵守所在单位规定的前提下使用\n"
                + "本软件以 MIT 许可开源，仅供学习与技术交流；使用产生的一切后果由使用者自行承担。\n\n"
                + "开源与数据署名：\n"
                + "· MapLibre GL JS 5.24.2（BSD-3-Clause）\n"
                + "· OpenFreeMap · OpenMapTiles · © OpenStreetMap contributors\n"
                + "· Photon（komoot）地名搜索 · holiday-cn 节假日数据\n"
                + "完整第三方许可原文随安装包附带（assets/LICENSE.txt）。";
        new AlertDialog.Builder(this)
                .setTitle("关于")
                .setMessage(msg)
                .setPositiveButton("好", null)
                .setNeutralButton("打开 GitHub", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { openRepo(); }
                })
                .show();
    }

    private void openRepo() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(REPO_URL)));
        } catch (Throwable t) {
            Toast.makeText(this, "没有可用的浏览器，项目地址：" + REPO_URL, Toast.LENGTH_LONG).show();
        }
    }

    private void refresh() {
        Prefs f = Prefs.load(this);
        StringBuilder sb = new StringBuilder();
        sb.append("签到   ").append(f.morningEnabled ? "已启用" : "未启用")
          .append("   ").append(Scheduler.windowText(f, true)).append("（随机）")
          .append(String.format("  截止 %02d:%02d", f.morningDeadlineH, f.morningDeadlineM)).append('\n');
        sb.append("签退   ").append(f.eveningEnabled ? "已启用" : "未启用")
          .append("   ").append(Scheduler.windowText(f, false)).append("（随机）")
          .append(String.format("  最早 %02d:%02d", f.eveningEarliestH, f.eveningEarliestM)).append('\n');
        sb.append("周末   ").append(f.skipWeekends ? "跳过（周六、周日不打卡）" : "照常").append('\n');
        sb.append("节假日 ").append(f.skipHolidays ? "自动跳过（法定节假日）" : "不跳过").append('\n');
        if (!f.skipDates.isEmpty()) sb.append("请假   ").append(f.skipDates).append('\n');
        sb.append("账号   ").append(f.username.isEmpty() ? "(未填)" : f.username).append('\n');
        sb.append("坐标   ").append(f.lat).append(", ").append(f.lng);
        tvStatus.setText(sb.toString());
        if (tvLog != null) {
            String tail = Logs.tail(this, 3);
            tvLog.setText(tail == null || tail.trim().isEmpty() ? "（暂无日志）" : tail);
            final ScrollView ls = logScroll;
            if (ls != null) ls.post(new Runnable() {
                public void run() { ls.scrollTo(0, 0); }
            });
        }
    }

    /** 最近日志弹窗（最多 25 条，可清空）；首页「查看全部」与我的页「查看日志」共用 */
    private void showLogsDialog() {
        new AlertDialog.Builder(MainActivity.this)
                .setTitle("最近日志")
                .setMessage(Logs.tail(MainActivity.this, 25))
                .setPositiveButton("好", null)
                .setNeutralButton("清空", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        Logs.clear(MainActivity.this);
                        refresh();
                    }
                })
                .show();
    }

    // ───────────────────────── 首次启动 · 权限引导 ─────────────────────────

    private void markOnboarded() {
        try {
            Prefs p = Prefs.load(this);
            p.onboarded = true;
            p.save(this);
        } catch (Throwable ignored) { }
    }

    /** 第一次安装启动时调用：三项都齐就静默标记，否则弹提示 */
    private void firstRunPermissionCheck() {
        final boolean notif = notificationsEnabled();
        final boolean batt = batteryIgnored();
        final boolean alarm = exactAlarmOk();

        if (notif && batt && alarm) {
            markOnboarded();
            return;
        }

        StringBuilder sb = new StringBuilder();
        sb.append("为了让 App 到点能自动打卡，建议先把下面几项打开：\n\n");
        sb.append(notif ? "✅ 通知权限：已开启\n" : "❌ 通知权限：未开启 —— 看不到打卡结果\n");
        sb.append(batt ? "✅ 电池优化：已忽略（无限制）\n" : "❌ 电池优化：未忽略 —— 夜里可能被系统拦\n");
        sb.append(alarm ? "✅ 精确闹钟：已允许\n" : "❌ 精确闹钟：未允许 —— 闹钟可能不准时\n");
        sb.append("\n另外请到系统设置确认「自启动」「悬浮通知」已允许。\n");
        sb.append("点「去设置」可以逐项开启；以后也可以点界面里的「权限自检」再看。");

        new AlertDialog.Builder(this)
                .setTitle("首次使用：请先确认权限")
                .setMessage(sb.toString())
                .setCancelable(false)
                .setPositiveButton("去设置", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        markOnboarded();
                        checkPermissions();
                    }
                })
                .setNegativeButton("稍后再说", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { markOnboarded(); }
                })
                .show();
    }
}
