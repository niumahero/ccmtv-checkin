package com.harness.ccmtvcheckin;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.ConsoleMessage;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 内置地图选点页（v1.3.5 起；v1.3.6 加地名搜索与读取当前位置）。
 *
 * 原生壳 + 本地 H5（assets/map_picker.html，MapLibre + OpenFreeMap，免 key）。
 * H5 里点击地图拿到 WGS-84 坐标，转成 GCJ-02 后通过 AndroidPicker 桥回传；
 * 这里负责底部面板、按钮状态、系统定位（LocationManager）与 setResult，
 * 不直接发任何签到请求。
 */
public class MapPickerActivity extends Activity {

    public static final String EXTRA_LNG = "pick_lng";
    public static final String EXTRA_LAT = "pick_lat";
    public static final String EXTRA_ADDR = "pick_addr";

    private static final String TAG = "CCMTVMap";
    private static final String PAGE = "file:///android_asset/map_picker.html";
    private static final int REQ_LOCATION = 4201;
    private static final long LOCATE_TIMEOUT_MS = 20000L;
    private static final long FRESH_FIX_MS = 120000L;

    private WebView webView;
    private TextView tvCoord, tvAddr, tvLocate;
    private Button btnUse;
    private String pickedLng = "", pickedLat = "", pickedAddr = "";
    private String lastMapError = "";

    // 定位相关（全部在主线程使用）
    private boolean hasInitialCoords = false;
    private boolean autoLocateTried = false;
    private boolean locating = false;
    private LocationManager locationManager;
    private LocationListener locListener;
    private Location bestLoc;
    private Handler locHandler;
    private Runnable locateTimeout, locateSettle;

    private int dp(float v) {
        return Math.round(getResources().getDisplayMetrics().density * v);
    }

    private int col(int resId) {
        return getColor(resId);
    }

    private Button makeButton(String text, boolean primary) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setBackgroundResource(primary ? R.drawable.btn_primary : R.drawable.btn_outline);
        b.setTextColor(primary ? Color.WHITE : col(R.color.primary));
        b.setPadding(dp(6), 0, dp(6), 0);
        try { b.setStateListAnimator(null); } catch (Throwable ignored) { }
        return b;
    }

    private static Double parseNum(String s) {
        if (s == null) return null;
        try {
            double d = Double.parseDouble(s.trim());
            return (Double.isNaN(d) || Double.isInfinite(d)) ? null : Double.valueOf(d);
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean inRange(double lng, double lat) {
        return lng >= -180.0 && lng <= 180.0 && lat >= -90.0 && lat <= 90.0;
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);

        // ── 顶部栏 ──
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.bg_page);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setBackgroundColor(Color.WHITE);
        top.setElevation(dp(2));
        top.setPadding(dp(6), 0, dp(8), 0);
        root.addView(top, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(54)));

        TextView back = new TextView(this);
        back.setText("‹ 返回");
        back.setTextSize(16);
        back.setTextColor(col(R.color.primary));
        back.setPadding(dp(12), dp(12), dp(12), dp(12));
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        });
        top.addView(back);

        TextView title = new TextView(this);
        title.setText("地图选点");
        title.setTextSize(18);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(col(R.color.text_primary));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = dp(6);
        top.addView(title, tlp);

        View spacer = new View(this);
        top.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        tvLocate = new TextView(this);
        tvLocate.setText("定位当前位置");
        tvLocate.setTextSize(14);
        tvLocate.setTypeface(Typeface.DEFAULT_BOLD);
        tvLocate.setTextColor(col(R.color.primary));
        tvLocate.setPadding(dp(10), dp(12), dp(12), dp(12));
        tvLocate.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { startLocateFlow(); }
        });
        top.addView(tvLocate);

        // ── 地图 WebView ──
        webView = new WebView(this);
        webView.setBackgroundColor(Color.WHITE);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        root.addView(webView, wlp);

        // ── 底部面板 ──
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setBackgroundColor(Color.WHITE);
        bottom.setElevation(dp(10));
        bottom.setPadding(dp(16), dp(12), dp(16), dp(14));
        root.addView(bottom, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        tvCoord = new TextView(this);
        tvCoord.setText("尚未选点：请在地图上点一下");
        tvCoord.setTextSize(16);
        tvCoord.setTypeface(Typeface.DEFAULT_BOLD);
        tvCoord.setTextColor(col(R.color.text_primary));
        bottom.addView(tvCoord);

        tvAddr = new TextView(this);
        tvAddr.setText("正在加载地图…（需联网）");
        tvAddr.setTextSize(12);
        tvAddr.setTextColor(col(R.color.text_secondary));
        tvAddr.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.topMargin = dp(6);
        bottom.addView(tvAddr, alp);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(12);
        bottom.addView(row, rlp);

        Button btnCancel = makeButton("取消", false);
        btnCancel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        });
        row.addView(btnCancel, new LinearLayout.LayoutParams(0, dp(48), 1f));

        btnUse = makeButton("使用此位置", true);
        btnUse.setEnabled(false);
        btnUse.setAlpha(0.4f);
        btnUse.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (pickedLng.isEmpty() || pickedLat.isEmpty()) return;
                Intent data = new Intent();
                data.putExtra(EXTRA_LNG, pickedLng);
                data.putExtra(EXTRA_LAT, pickedLat);
                data.putExtra(EXTRA_ADDR, pickedAddr);
                setResult(RESULT_OK, data);
                finish();
            }
        });
        LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(0, dp(48), 1.5f);
        ulp.leftMargin = dp(10);
        row.addView(btnUse, ulp);

        setContentView(root);

        // ── WebView 配置 ──
        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setAllowFileAccess(false);
        ws.setAllowContentAccess(false);
        ws.setGeolocationEnabled(false);
        ws.setSupportZoom(false);
        ws.setBuiltInZoomControls(false);
        ws.setDisplayZoomControls(false);
        ws.setUseWideViewPort(true);
        ws.setLoadWithOverviewMode(false);
        ws.setCacheMode(WebSettings.LOAD_DEFAULT);

        webView.addJavascriptInterface(new Bridge(), "AndroidPicker");
        webView.setWebViewClient(new WebViewClient() {
            // 只允许我们自己 loadUrl 的本地选点页，任何跳转一律拦掉
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return true;
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return true;
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request != null && request.isForMainFrame()) {
                    String d = (error != null && error.getDescription() != null)
                            ? String.valueOf(error.getDescription()) : "unknown";
                    Log.w(TAG, "onReceivedError: " + d);
                }
            }
        });
        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onConsoleMessage(ConsoleMessage cm) {
                if (cm != null) {
                    Log.i(TAG, "[js] " + cm.message() + " (line " + cm.lineNumber() + ")");
                }
                return true;
            }
        });

        // ── 把已保存的坐标（GCJ-02）交给 H5 做初始居中 ──
        String url = PAGE;
        Double ilng = parseNum(getIntent().getStringExtra(EXTRA_LNG));
        Double ilat = parseNum(getIntent().getStringExtra(EXTRA_LAT));
        if (ilng != null && ilat != null && inRange(ilng.doubleValue(), ilat.doubleValue())) {
            hasInitialCoords = true;
            url += "#lng=" + String.format(Locale.US, "%.6f", ilng)
                    + "&lat=" + String.format(Locale.US, "%.6f", ilat);
        }
        Log.i(TAG, "loadUrl " + url);
        webView.loadUrl(url);
    }

    private void onPointFromJs(String lngS, String latS) {
        Double lng = parseNum(lngS);
        Double lat = parseNum(latS);
        if (lng == null || lat == null || !inRange(lng.doubleValue(), lat.doubleValue())) {
            Log.w(TAG, "忽略非法坐标: " + lngS + "," + latS);
            return;
        }
        pickedLng = String.format(Locale.US, "%.6f", lng);
        pickedLat = String.format(Locale.US, "%.6f", lat);
        tvCoord.setText("经度 " + pickedLng + "　纬度 " + pickedLat + "（GCJ-02）");
        if (!btnUse.isEnabled()) {
            btnUse.setEnabled(true);
            btnUse.setAlpha(1.0f);
        }
    }

    // ───────────── 读取当前位置（系统 LocationManager，返回 WGS-84） ─────────────

    private boolean hasLocationPermission() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    /** 点顶部「定位当前位置」：没权限先要权限，有权限直接定位 */
    private void startLocateFlow() {
        if (locating) return;
        if (!hasLocationPermission()) {
            requestPermissions(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            }, REQ_LOCATION);
            return;
        }
        beginLocate();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQ_LOCATION) return;
        if (hasLocationPermission()) {
            beginLocate();
        } else {
            setLocateUi(false);
            Toast.makeText(this, "未授予定位权限：可以在地图上搜索地名或直接点选", Toast.LENGTH_LONG).show();
        }
    }

    private void setLocateUi(boolean busy) {
        if (tvLocate == null) return;
        tvLocate.setText(busy ? "定位中…" : "定位当前位置");
        tvLocate.setAlpha(busy ? 0.45f : 1.0f);
    }

    private void beginLocate() {
        if (locating) return;
        try { locationManager = (LocationManager) getSystemService(Context.LOCATION_SERVICE); }
        catch (Throwable t) { locationManager = null; }
        if (locationManager == null) {
            Toast.makeText(this, "这台设备不支持系统定位，请用搜索或在地图上点选", Toast.LENGTH_LONG).show();
            setLocateUi(false);
            return;
        }
        List<String> providers = new ArrayList<String>();
        try {
            for (String p : locationManager.getProviders(true)) {
                if (LocationManager.GPS_PROVIDER.equals(p) || LocationManager.NETWORK_PROVIDER.equals(p)) {
                    providers.add(p);
                }
            }
        } catch (Throwable ignored) { }
        if (providers.isEmpty()) {
            Toast.makeText(this, "系统定位已关闭：请打开手机的位置服务后再试", Toast.LENGTH_LONG).show();
            setLocateUi(false);
            return;
        }

        locating = true;
        bestLoc = null;
        setLocateUi(true);

        // 1) 2 分钟内的缓存定位先用，免等
        Location fresh = null;
        for (String p : providers) {
            try {
                Location l = locationManager.getLastKnownLocation(p);
                if (l == null) continue;
                long age = System.currentTimeMillis() - l.getTime();
                if (age >= 0 && age <= FRESH_FIX_MS && (fresh == null || l.getTime() > fresh.getTime())) {
                    fresh = l;
                }
            } catch (Throwable ignored) { }
        }
        if (fresh != null) {
            finishLocate(fresh);
            return;
        }

        // 2) 否则向所有可用 provider 要一次新定位
        if (locHandler == null) locHandler = new Handler(Looper.getMainLooper());
        locListener = new LocationListener() {
            public void onLocationChanged(Location loc) { if (loc != null) onFix(loc); }
            @Deprecated
            public void onStatusChanged(String provider, int status, Bundle extras) { }
            public void onProviderEnabled(String provider) { }
            public void onProviderDisabled(String provider) { }
        };
        int started = 0;
        for (String p : providers) {
            try {
                locationManager.requestLocationUpdates(p, 0L, 0f, locListener, Looper.getMainLooper());
                started++;
            } catch (Throwable t) {
                Log.w(TAG, "requestLocationUpdates " + p + " failed: " + t);
            }
        }
        if (started == 0) {
            locateFail("无法启动系统定位");
            return;
        }
        locateTimeout = new Runnable() {
            public void run() {
                if (!locating) return;
                if (bestLoc != null) finishLocate(bestLoc);
                else locateFail("定位超时");
            }
        };
        locHandler.postDelayed(locateTimeout, LOCATE_TIMEOUT_MS);
        Toast.makeText(this, "正在获取当前位置…", Toast.LENGTH_SHORT).show();
    }

    private static float accOf(Location l) {
        return (l != null && l.hasAccuracy()) ? l.getAccuracy() : 99999f;
    }

    private void onFix(Location loc) {
        if (!locating) return;
        if (bestLoc == null || accOf(loc) < accOf(bestLoc)) bestLoc = loc;
        // 精度够好就直接用；否则等 3 秒看看有没有更准的（比如室内先来网络定位、随后 GPS 更准）
        if (accOf(bestLoc) <= 80f) {
            finishLocate(bestLoc);
            return;
        }
        if (locateSettle == null && locHandler != null) {
            locateSettle = new Runnable() {
                public void run() {
                    if (locating && bestLoc != null) finishLocate(bestLoc);
                }
            };
            locHandler.postDelayed(locateSettle, 3000L);
        }
    }

    private void finishLocate(Location loc) {
        stopLocate();
        setLocateUi(false);
        if (loc == null) return;
        double lng = loc.getLongitude(), lat = loc.getLatitude();
        if (Double.isNaN(lng) || Double.isNaN(lat) || !inRange(lng, lat)) {
            Toast.makeText(this, "定位结果无效，请用搜索或在地图上点选", Toast.LENGTH_LONG).show();
            return;
        }
        float acc = accOf(loc);
        String js = "window.__onMyLocation("
                + String.format(Locale.US, "%.8f", lng) + ","
                + String.format(Locale.US, "%.8f", lat) + ","
                + String.format(Locale.US, "%.1f", acc) + ")";
        Log.i(TAG, "locate fix provider=" + loc.getProvider() + " acc=" + acc + " -> " + js);
        if (webView != null) webView.evaluateJavascript(js, null);
        String accText = acc > 0f && acc < 90000f ? "（精度约 " + Math.round(acc) + " 米）" : "";
        Toast.makeText(this, "已定位到当前位置" + accText + "，可微调后点「使用此位置」", Toast.LENGTH_LONG).show();
    }

    private void locateFail(String why) {
        stopLocate();
        setLocateUi(false);
        Toast.makeText(this, "定位失败：" + why + "。请确认系统位置服务已开启、在窗边或户外再试；也可以直接搜索地名或在地图上点选。", Toast.LENGTH_LONG).show();
        Logs.add(getApplicationContext(), "定位失败：" + why);
    }

    private void stopLocate() {
        locating = false;
        if (locHandler != null) {
            if (locateTimeout != null) locHandler.removeCallbacks(locateTimeout);
            if (locateSettle != null) locHandler.removeCallbacks(locateSettle);
        }
        locateTimeout = null;
        locateSettle = null;
        if (locationManager != null && locListener != null) {
            try { locationManager.removeUpdates(locListener); } catch (Throwable ignored) { }
        }
        locListener = null;
    }

    private final class Bridge {
        @JavascriptInterface
        public void onReady() {
            runOnUiThread(new Runnable() {
                public void run() {
                    if (isFinishing() || isDestroyed()) return;
                    tvAddr.setText("点地图落点，蓝色标记可拖动微调。地址文本请回主界面手填，原地址会保留。");
                    // v1.3.6：新用户（没有已存坐标）第一次进选点页，自动尝试定位一次，省得自己找
                    if (!hasInitialCoords && !autoLocateTried) {
                        autoLocateTried = true;
                        startLocateFlow();
                    }
                }
            });
        }

        @JavascriptInterface
        public void onPoint(final String lng, final String lat) {
            runOnUiThread(new Runnable() {
                public void run() {
                    if (isFinishing() || isDestroyed()) return;
                    onPointFromJs(lng, lat);
                }
            });
        }

        @JavascriptInterface
        public void onError(final String message) {
            runOnUiThread(new Runnable() {
                public void run() {
                    if (isFinishing() || isDestroyed()) return;
                    String m = message == null ? "unknown" : message;
                    if (m.length() > 160) m = m.substring(0, 160);
                    tvAddr.setText("地图加载失败：" + m + "\n可点地图上的「重试」，或返回上一页手填坐标。");
                    if (!m.equals(lastMapError)) {
                        lastMapError = m;
                        Logs.add(getApplicationContext(), "地图选点失败：" + m);
                    }
                    Toast.makeText(MapPickerActivity.this, "地图加载失败，可返回手填", Toast.LENGTH_SHORT).show();
                }
            });
        }
    }

    @Override
    protected void onDestroy() {
        try { stopLocate(); } catch (Throwable ignored) { }
        if (webView != null) {
            try { webView.removeJavascriptInterface("AndroidPicker"); } catch (Throwable ignored) { }
            try {
                ViewGroup parent = (ViewGroup) webView.getParent();
                if (parent != null) parent.removeView(webView);
            } catch (Throwable ignored) { }
            try { webView.stopLoading(); } catch (Throwable ignored) { }
            try { webView.destroy(); } catch (Throwable ignored) { }
            webView = null;
        }
        super.onDestroy();
    }
}
