package com.harness.ccmtvcheckin;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.CookieHandler;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * CCMTV 实习生考勤 —— 纯 HTTP 签到。
 *
 * 全程不碰界面：不需要无障碍、不需要解锁屏幕、锁屏状态下照样能跑。
 *
 * 链路（都是从网页版源码和实际抓包里挖出来的）：
 *
 *   1. 登录
 *      POST https://yun.ccmtv.cn/admin.php/wx/login/check.html
 *      username=… & password=… & redirect_url=…
 *      → {"status":1,"url":"https://yunsxs.ccmtv.cn/index.php/wx/SignIn/index?suffix=…"}
 *      注意那个 suffix 是登录后服务端生成的，访问它就会给 yunsxs 建立会话
 *
 *   2. 建立 yunsxs 会话（GET 上面返回的 url）
 *
 *   3. 提交
 *      POST https://yunsxs.ccmtv.cn/index.php/wx/SignIn/userMySignPost
 *      group_name=正常班 & date=YYYY-MM-DD & lng=… & lat=…
 *      & address=… & sign_port=wx & remark=
 *
 *   4. 只读查询（不产生记录）
 *      POST …/getMySignTypeInfo   date=… & group_name=…
 *
 * 接口没有任何签名、没有加密。
 */
public class Checkin {

    private static final String YUN = "https://yun.ccmtv.cn";
    private static final String SXS = "https://yunsxs.ccmtv.cn";
    private static final String SIGN_PATH = "/index.php/wx/SignIn/index";
    private static final String POST_PATH = "/index.php/wx/SignIn/userMySignPost";
    private static final String INFO_PATH = "/index.php/wx/SignIn/getMySignTypeInfo";
    private static final String LOGIN_PATH = "/admin.php/wx/login/check.html";

    private static final String UA =
            "Mozilla/5.0 (Linux; Android 13; 22081212C) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36";

    /** 结果：成功与否 + 给用户看的说明 */
    public static class Result {
        public final boolean ok;
        public final String message;
        public Result(boolean ok, String message) { this.ok = ok; this.message = message; }
    }

    private static synchronized void ensureCookieJar() {
        if (CookieHandler.getDefault() == null) {
            CookieManager cm = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
            CookieHandler.setDefault(cm);
        }
    }

    /** 完整流程：登录 → 提交。 */
    public static Result run(Prefs f, boolean dryRun, boolean wantCheckout) {
        ensureCookieJar();

        if (f.username == null || f.username.trim().isEmpty()
                || f.password == null || f.password.isEmpty()) {
            return new Result(false, "还没填账号或密码");
        }

        // ---- 1. 登录（网络异常时自动重试） ----
        //
        //   实测踩过：早上 7:30 平板刚开机/刚被闹钟唤醒，WiFi 还没连上，
        //   第一次请求直接抛异常（日志里就是「登录请求失败（HTTP -1）」）。
        //   网络类错误重试几次基本就能成功；服务端拒绝就不该重试。
        List<String[]> loginForm = new ArrayList<String[]>();
        loginForm.add(new String[]{"username", f.username.trim()});
        loginForm.add(new String[]{"password", f.password});
        loginForm.add(new String[]{"redirect_url", SXS + SIGN_PATH});

        Resp login = null;
        for (int attempt = 1; attempt <= 4; attempt++) {
            login = post(YUN + LOGIN_PATH, loginForm, YUN + "/admin.php/wx/login.html", null);
            if (login.code != -1) break;                       // 拿到响应（哪怕是错误码）就不再重试
            if (attempt < 4) {
                try { Thread.sleep(20000); } catch (Throwable ignored) { }
            }
        }
        if (login.code < 200 || login.code >= 400) {
            String why = (login.code == -1) ? "连不上网络（试了 4 次）" : ("HTTP " + login.code);
            return new Result(false, "登录请求失败：" + why);
        }
        if (!login.body.contains("\"status\":1") && !login.body.contains("\"status\": 1")) {
            String m = pick(login.body, "msg");
            return new Result(false, "登录被拒：" + (m.isEmpty() ? trim(login.body, 120) : m));
        }

        // ---- 2. 走一遍服务端给的 url，建立 yunsxs 会话 ----
        String redirect = pick(login.body, "url");
        String warmup = redirect.isEmpty() ? (SXS + SIGN_PATH) : redirect;
        get(warmup, SXS + "/");

        // ---- 3. 提交（或只读探测） ----
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(new Date());
        List<String[]> form = new ArrayList<String[]>();
        form.add(new String[]{"group_name", f.groupName});
        form.add(new String[]{"date", today});

        if (dryRun) {
            Resp q = post(SXS + INFO_PATH, form, SXS + SIGN_PATH, null);
            if (q.code < 200 || q.code >= 400) {
                return new Result(false, "提交失败（HTTP " + q.code + "）");
            }
            if (q.body.contains("<!doctype html") || q.body.contains("请先登录")) {
                return new Result(false, "会话没建立起来（被踢回登录页）");
            }
            return new Result(true, "会话正常：" + trim(q.body, 140));
        }

        // ★ 提交前先查一次服务端状态。
        //   多档闹钟（07:30/07:40/07:50）靠这个避免重复提交 —— 更要紧的是：
        //   如果第一档已经把"签到"做了，第二档直接提交会被服务端当成"签退"
        //   （它按当前状态自己判断），那就出大问题了。
        //
        //   判断依据有两个，满足任一即视为"已完成"：
        //     ① 该动作的 btn_status == "0"
        //     ② 该动作的 user_sign_in_time 非空
        //   只用 ① 不够 —— 实测签退的 btn_status 做完后仍是 "1"
        //   （签退本身允许重复做），所以 16:30 做完了，17:00/17:30 还会再提交一遍。
        String target = wantCheckout ? "签退" : "签到";
        try {
            Resp info = post(SXS + INFO_PATH, form, SXS + SIGN_PATH, null);
            if (entryDone(info.body, target)) {
                return new Result(true, target + "已经完成了，本次跳过");
            }
        } catch (Throwable ignored) { }

        form.add(new String[]{"lng", f.lng});
        form.add(new String[]{"lat", f.lat});
        form.add(new String[]{"address", f.address});
        form.add(new String[]{"sign_port", "wx"});
        form.add(new String[]{"ip", ""});
        form.add(new String[]{"remark", ""});
        form.add(new String[]{"config_id", "undefined"});
        form.add(new String[]{"config_key", "undefined"});

        Resp r = post(SXS + POST_PATH, form, SXS + SIGN_PATH, null);

        if (r.code < 200 || r.code >= 400) {
            return new Result(false, "提交失败（HTTP " + r.code + "）");
        }
        if (r.body.contains("<!doctype html") || r.body.contains("请先登录")) {
            return new Result(false, "会话没建立起来（被踢回登录页）");
        }

        Result first = judge(r.body);
        if (!first.ok) return first;

        // ★ 服务端**自己判断这次算签到还是签退**，接口不区分。
        //   所以会出现这种情况：早上签到漏了，下午那次提交就被当成"补签到"，
        //   而我们本来是想签退的 —— 实测踩过（16:30 返回「签到成功」，
        //   考勤页上签到记成了迟到、签退仍然待办）。
        //
        //   处理：看服务端实际做的是哪个动作，如果不是我们想要的，再提交一次。
        boolean didCheckout = first.message.contains("签退");
        if (wantCheckout != didCheckout) {
            String today2 = new SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(new Date());
            List<String[]> form2 = new ArrayList<String[]>();
            form2.add(new String[]{"group_name", f.groupName});
            form2.add(new String[]{"date", today2});
            form2.add(new String[]{"lng", f.lng});
            form2.add(new String[]{"lat", f.lat});
            form2.add(new String[]{"address", f.address});
            form2.add(new String[]{"sign_port", "wx"});
            form2.add(new String[]{"ip", ""});
            form2.add(new String[]{"remark", ""});
            form2.add(new String[]{"config_id", "undefined"});
            form2.add(new String[]{"config_key", "undefined"});

            Resp r2 = post(SXS + POST_PATH, form2, SXS + SIGN_PATH, null);
            Result second = judge(r2.body);
            if (second.ok) {
                return new Result(true, "先补了" + (didCheckout ? "签退" : "签到")
                        + "（" + first.message + "），接着" + second.message);
            }
            return new Result(true, "已完成：" + first.message + "；第二次提交未成功：" + second.message);
        }

        return first;
    }

    /**
     * 从 getMySignTypeInfo 的返回里读出某个动作的状态。
     *
     * 返回：0 = 已完成，1 = 未完成，-1 = 读不出来
     *
     * 返回长这样（实测）：
     *   {"status":"1","errorMessage":"","data":[
     *      {"btn_text":"签到","btn_status":"0","sign_in_time":"上班时间：08:00:00",
     *       "user_sign_in_time":"17:11:37（迟到）", ...},
     *      {"btn_text":"签退", ...}]}
     * btn_status 是 "0" 表示已经做过了。
     */
    private static int btnStatus(String body, String label) {
        if (body == null) return -1;
        int i = body.indexOf("\"btn_text\":\"" + label + "\"");
        if (i < 0) {
            // 有的返回可能带空格
            i = body.indexOf("\"btn_text\": \"" + label + "\"");
            if (i < 0) return -1;
        }
        int end = body.indexOf('}', i);
        String seg = (end < 0) ? body.substring(i) : body.substring(i, end);
        String s = pick(seg, "btn_status");
        try { return Integer.parseInt(s.trim()); } catch (Throwable t) { return -1; }
    }

    /**
     * 某个动作是不是已经完成了。
     *
     * 两个依据取其一：
     *   ① btn_status == "0"
     *   ② user_sign_in_time 非空（服务端会填入实际打卡时间，形如"17:11:37（迟到）"）
     *
     * 为什么不能只看 ①：实测**签退做完之后 btn_status 仍然是 "1"**
     * （签退允许重复做），导致 16:30 成功了，17:00 和 17:30 又各提交一遍。
     */
    private static boolean entryDone(String body, String label) {
        if (body == null) return false;
        int i = body.indexOf("\"btn_text\":\"" + label + "\"");
        if (i < 0) i = body.indexOf("\"btn_text\": \"" + label + "\"");
        if (i < 0) return false;
        int end = body.indexOf('}', i);
        String seg = (end < 0) ? body.substring(i) : body.substring(i, end);

        try {
            if (Integer.parseInt(pick(seg, "btn_status").trim()) == 0) return true;
        } catch (Throwable ignored) { }

        String t = pick(seg, "user_sign_in_time");
        return t != null && !t.trim().isEmpty();
    }

    /** 判断一次提交的结果 */
    private static Result judge(String body) {
        if (body == null || body.isEmpty()) return new Result(false, "服务端没有返回内容");
        if (body.contains("<!doctype html") || body.contains("请先登录")) {
            return new Result(false, "会话没建立起来（被踢回登录页）");
        }
        String em = pick(body, "errorMessage");
        boolean status1 = body.contains("\"status\":\"1\"") || body.contains("\"status\":1");
        boolean status0 = body.contains("\"status\":\"0\"") || body.contains("\"status\":0");

        if (status1) {
            return new Result(true, em.isEmpty() ? "提交成功" : em);
        }
        if (status0) {
            // 「已经做过」不算失败
            if (em.contains("已经") || em.contains("重复") || em.contains("已完成")) {
                return new Result(true, em + "（今天已经做过了）");
            }
            return new Result(false, em.isEmpty() ? "服务端拒绝" : em);
        }
        return new Result(true, "返回未识别：" + trim(body, 140));
    }

    // ---------------- HTTP 基础 ----------------

    private static class Resp {
        int code;
        String body;
        Resp(int code, String body) { this.code = code; this.body = body; }
    }

    private static Resp post(String url, List<String[]> form, String referer, String forceCookie) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(25000);
            conn.setInstanceFollowRedirects(false);
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
            conn.setRequestProperty("X-Requested-With", "XMLHttpRequest");
            conn.setRequestProperty("Accept", "application/json, text/javascript, */*; q=0.01");
            conn.setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9");
            conn.setRequestProperty("User-Agent", UA);
            conn.setRequestProperty("Referer", referer);
            if (forceCookie != null) conn.setRequestProperty("Cookie", forceCookie);

            byte[] payload = encode(form).getBytes("UTF-8");
            conn.setFixedLengthStreamingMode(payload.length);
            OutputStream os = conn.getOutputStream();
            os.write(payload);
            os.flush();
            os.close();

            int code = conn.getResponseCode();
            InputStream is = (code >= 200 && code < 400) ? conn.getInputStream() : conn.getErrorStream();
            return new Resp(code, read(is));
        } catch (Throwable t) {
            return new Resp(-1, "请求异常：" + t.getClass().getSimpleName() + " " + t.getMessage());
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String get(String url, String referer) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(25000);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", UA);
            conn.setRequestProperty("Referer", referer);
            int code = conn.getResponseCode();
            InputStream is = (code >= 200 && code < 400) ? conn.getInputStream() : conn.getErrorStream();
            return read(is);
        } catch (Throwable t) {
            return "";
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String encode(List<String[]> form) {
        StringBuilder sb = new StringBuilder();
        for (String[] kv : form) {
            if (sb.length() > 0) sb.append('&');
            try {
                sb.append(URLEncoder.encode(kv[0], "UTF-8"))
                  .append('=')
                  .append(URLEncoder.encode(kv[1] == null ? "" : kv[1], "UTF-8"));
            } catch (Throwable ignored) { }
        }
        return sb.toString();
    }

    private static String read(InputStream is) {
        if (is == null) return "";
        StringBuilder sb = new StringBuilder();
        try {
            BufferedReader br = new BufferedReader(new InputStreamReader(is, "UTF-8"));
            String line;
            while ((line = br.readLine()) != null) sb.append(line).append('\n');
            br.close();
        } catch (Throwable ignored) { }
        return sb.toString().trim();
    }

    /** 从 JSON 文本里粗略取一个字段值（不做完整 JSON 解析，够用） */
    private static String pick(String json, String key) {
        if (json == null) return "";
        int i = json.indexOf("\"" + key + "\"");
        if (i < 0) return "";
        int c = json.indexOf(':', i);
        if (c < 0) return "";
        int q1 = json.indexOf('"', c + 1);
        if (q1 < 0) return "";
        int q2 = json.indexOf('"', q1 + 1);
        if (q2 < 0) return "";
        return unescape(json.substring(q1 + 1, q2));
    }

    /** JSON 里的 url 会把斜杠转义成反斜杠加斜杠，中文会写成十六进制转义 —— 都还原回来 */
    private static String unescape(String s) {
        if (s == null) return "";
        s = s.replace("\\/", "/").replace("\\\"", "\"").replace("\\\\", "\\");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '\\' && i + 5 < s.length() && s.charAt(i + 1) == 'u') {
                try {
                    sb.append((char) Integer.parseInt(s.substring(i + 2, i + 6), 16));
                    i += 5;
                    continue;
                } catch (Throwable ignored) { }
            }
            sb.append(ch);
        }
        return sb.toString();
    }

    private static String trim(String s, int n) {
        if (s == null) return "";
        s = s.replace('\n', ' ').trim();
        return s.length() <= n ? s : s.substring(0, n) + "…";
    }
}
