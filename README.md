# 考勤助手 · CCMTV 自动签到

![version](https://img.shields.io/badge/version-v1.3.6-blue)
[![license](https://img.shields.io/badge/license-MIT-green)](LICENSE)
![platform](https://img.shields.io/badge/Android-6.0%2B-3DDC84?logo=android&logoColor=white)
![size](https://img.shields.io/badge/APK%20build-~486%20KB-lightgrey)

一个构建产物约 486 KB 的 Android 学习项目：主体用纯 Java 实现普通 HTTP 表单请求与系统定时任务，内置地图选点页用 WebView + MapLibre GL JS，面向 CCMTV 实习生考勤的签到 / 签退场景做技术练习，完成后发送通知。

- **内置地图选点（辅助填写）**：使用 MapLibre GL JS + OpenFreeMap 在 App 内点选、搜索地名 / 楼栋或定位当前位置，选定 GCJ-02 坐标后回填表单，也可以手填。
- **定时 HTTP 提交**：用系统闹钟（`setAlarmClock`）在设定窗口内触发，通过普通表单请求提交签到 / 签退；包含失败重试、状态预检与漏签自愈等工程处理，详见下文。
- **仅发起网络请求**：不修改系统定位、不依赖无障碍 / root / 虚拟定位模块；到点由闹钟唤醒，不需要保持 App 常驻。

> **说明**：本项目是针对 CCMTV 实习考勤接口的学习示例（按接口字段提交 `lng / lat / address` 等表单数据），仅供学习与技术交流，请勿用于违反所在单位考勤规定的用途。请在本人账号、遵守相关规定的前提下使用，使用产生的一切后果由使用者自行承担。它不是通用模拟定位工具。

**运行方式**：不需要一直开着 App、不需要常驻通知或留在最近任务里——到点由系统级闹钟（`setAlarmClock`）唤醒，执行完就结束。把 App 划掉、重启手机后仍会重排（前提是按下面「手机设置」给「省电策略 → 无限制」和「自启动」）。

> **免责声明**：本项目仅供学习与交流，请勿用于违反所在单位考勤规定的用途。使用产生的一切后果由使用者自行承担。完整条款见文末 [免责声明](#免责声明)。

![icon](src/res/mipmap-xxxhdpi/ic_launcher.png)

## 截图

<table align="center">
  <tr>
    <td align="center" valign="top">
      <img src="docs/screenshots/home.jpg" height="470" alt="首页：Hero、使用说明、当前状态与最近日志"><br>
      <sub><b>首页</b> · 概览与当前状态</sub>
    </td>
    <td align="center" valign="top">
      <img src="docs/screenshots/schedule.jpg" height="470" alt="考勤：随机窗口、跳过规则与运行按钮"><br>
      <sub><b>考勤</b> · 时间规则与运行</sub>
    </td>
    <td align="center" valign="top">
      <img src="docs/screenshots/account.jpg" height="470" alt="账号：登录信息、地点与地图选点"><br>
      <sub><b>账号</b> · 登录、地点与保存</sub>
    </td>
  </tr>
</table>

<table align="center">
  <tr>
    <td align="center" valign="top">
      <img src="docs/screenshots/mine.jpg" height="470" alt="我的：查看日志、权限自检与关于考勤助手"><br>
      <sub><b>我的</b> · 日志 / 权限 / 关于</sub>
    </td>
    <td align="center" valign="top">
      <img src="docs/screenshots/map-picker.jpg" height="470" alt="地图选点：搜索地名、定位当前位置与点选"><br>
      <sub><b>地图选点</b> · 搜地名 / 定位 / 点选</sub>
    </td>
  </tr>
</table>

<p align="center">
  <img src="docs/screenshots/notify.jpg" width="560" alt="考勤结果通知横幅"><br>
  <sub><b>结果通知</b> · 到点执行完弹出横幅告诉你结果</sub>
</p>

<sub>实机截图（Android 手机，v1.3.6）。图中账号、经纬度、地址及选点均为示例值，不是真实信息。</sub>

## 功能

- **内置地图选点（辅助填写）**（v1.3.6）：在「账号」页点「地图选点」，在 App 内点地图落点（蓝色标记可拖动微调），把经纬度回填到输入框并换算成 **GCJ-02**；支持**搜索地名 / 楼栋**（Photon 的 OSM 数据，点结果自动跳转落点）和**定位当前位置**（系统定位，新用户无坐标首次进入会自动尝试一次）；不需要申请地图 key，仍保留手填
- **实现方式（普通 HTTP 表单）**：不修改系统定位、不依赖无障碍 / root / 模拟定位模块；到点只提交普通表单请求，服务端按当前状态决定这次算签到还是签退
- **每天自动签到 / 签退**，时间在一个窗口里**随机**取（默认签到 `07:40~07:55`，签退 `16:00~16:30`），每次重排都会重新摇一个时刻，不固定
- **现代 4 Tab 界面**：底部导航「首页 / 考勤 / 账号 / 我的」，每页独立滚动，在已测试机型上一屏放得下；首页是 Hero 概览与状态，考勤管时间规则与运行，账号页两列紧凑表单 + 地图选点 + 保存，我的页是设置列表行
- **日志不堆积**：首页「最近日志」是固定高度圆角框内滚动，只展示最新 3 条（右上「查看全部 ›」看最近 25 条、可清空）；界面日志缓存只保留最近 60 条，外部 `checkin.log` 只保留最近 200 条，启动时自动清理旧日志
- **界面内作者与开源署名**：首页 Hero 显示版本胶囊；「我的」页有「关于考勤助手」入口和页脚（作者 niumahero · MIT License）；弹窗里有项目主页、问题反馈、MIT 许可与第三方开源 / 数据署名，并可一键打开 GitHub
- **周末跳过**：周六、周日不打卡（开关，可在界面上关闭）
- **法定节假日自动跳过**（开关，**默认关**，需要时勾上）：内置 2026–2027 年共 62 天法定节假日（数据来源 [holiday-cn](https://github.com/NateScarlet/holiday-cn)）；**启动时后台自动在线更新**当年 / 次年的数据（最多 24 小时拉一次，缓存本地，拉不到就用内置兜底）；放假当天不打卡，**调休上班的周末按工作日算、照常打卡**
- **请假日期**：自己填不打卡的日期（逗号分隔 `yyyy-MM-dd`，如 `2027-01-05`）
- **权限自检**：一键查看通知 / 电池优化 / 精确闹钟是否就绪，点一下直达对应的系统设置
- **首次启动自动检测权限**：第一次安装打开时，自动检查通知权限 / 电池优化 / 精确闹钟，缺哪项就弹窗提示（带 ❌ / ✅ 状态），点「去设置」逐项开启；看过之后不再重复打扰，以后可随时点「权限自检」
- **时间规则全部可配置**：签到窗口（默认 `07:40~07:55`）、**签到截止时间**（默认 `08:00`，过了就不再提交）、签退窗口（默认 `16:00~16:30`）、**签退最早时间**（默认 `16:00`，之前不提交）都能在界面上点开修改 —— 别的单位作息不同，改这里就行
- **多档后备**：随机目标之外再加两档——签到 +5 / +10 分钟（最晚到「截止时间前 30 秒」），签退 +15 / +30 分钟；单档失败还有机会
- **防重复**：每次提交前先查服务端状态，已完成就跳过，不会重复提交
- **漏签自愈**：如果下午签退时发现早上没签，会先补签到再签退
- **无需挂后台**：不常驻、没有前台服务、不需要保持 App 运行；到点由系统级闹钟唤醒，执行完即结束；划掉后台 / 重启手机后仍能按时跑（配好省电无限制 + 自启动）
- **系统级闹钟**：用 `setAlarmClock` 定时，免疫 Doze 和绝大多数厂商省电策略
- **开机 / 更新后自动重排**闹钟
- Java 端零第三方依赖：纯 Java + 原生 `HttpURLConnection`，不用 AndroidX / Gradle；内置地图选点页打包了开源 MapLibre GL JS（BSD-3-Clause），地图瓦片/样式在线取自 OpenFreeMap（OSM 数据），地名搜索用 Photon（komoot，OSM 地理编码）

## 安装

本项目**不发布预编译 APK / Release**，只提供源码与离线构建脚本，请自行在本地构建后安装（Android 6.0+，构建产物约 486 KB）。构建步骤见下文「[自己构建](#自己构建)」，也可以直接把「交给 AI Agent 一键构建」里的提示词复制给能操作终端的 AI Agent 执行。

> 仓库不包含调试签名 keystore；第一次构建时脚本会在本地自动生成 `debug.keystore`，因此每个人打出的 APK 签名不同，覆盖安装他人构建的包前需要先卸载旧版。

## 首次使用

| 项目 | 说明 |
|---|---|
| 登录用户名 / 密码 | CCMTV 实习生系统（网页版）的账号密码。只存在手机本地的 SharedPreferences 里 |
| 班次名 | 默认「正常班」 |
| 经度 / 纬度 | **GCJ-02** 坐标。到 **「账号」** 页点 **「地图选点」**：可搜索地名 / 楼栋、点「定位当前位置」，或直接在地图上点一下，然后点「使用此位置」自动回填；也可以自己手填（经度在前、纬度在后） |
| 地址文本 | 提交时携带、并显示在考勤记录里的地址文字。地图选点不会自动带出地址：沿用原值或自己手改（可留空） |

填好后点 **「保存并启用」**（账号页和考勤页底部都有）→ 到 **「考勤」** 页点 **「测试接口」**（只查询，不产生考勤记录）→ 看到「会话正常」就说明网络和账号都通了。

> 源码里**没有预置任何坐标、地址、账号或密码**。

## 手机设置（重要）

国产 ROM 对后台比较激进，不设置的话闹钟可能被吞：

- **省电策略 → 无限制**（最关键，管「闹钟响不响」）
- **自启动 → 允许**（管「重启后闹钟还在不在」）
- **通知权限 / 悬浮通知 / 后台弹出界面**（想要横幅提醒的话）
- **位置信息（可选，仅地图选点用）**：选点页的「定位当前位置」需要系统位置服务开着并授予定位权限；只在选点页点它（或新用户还没有坐标、首次进入选点页）时申请，拒绝也不影响搜索地名和手动点选

已在小米手机（HyperOS，Android 17）、小米平板（Android 16）、iQOO（OriginOS）、realme（ColorOS，较早版本）上实测可用。

## 工作原理

考勤相关请求都是普通的 HTTP 表单请求（登录、查询、提交是 POST；建立会话的第 2 步是 GET），**没有签名、没有加密**：

1. `POST https://yun.ccmtv.cn/admin.php/wx/login/check.html`
   表单：`username` / `password` / `redirect_url`
   → 返回 `{"status":1,"url":"https://yunsxs.ccmtv.cn/index.php/wx/SignIn/index?suffix=…"}`
2. `GET` 那个 url，服务端会给 `yunsxs.ccmtv.cn` 下发会话 Cookie
3. `POST https://yunsxs.ccmtv.cn/index.php/wx/SignIn/getMySignTypeInfo`（只读）
   表单：`group_name` / `date` → 查当天签到 / 签退状态
4. `POST https://yunsxs.ccmtv.cn/index.php/wx/SignIn/userMySignPost`
   表单：`group_name` / `date` / `lng` / `lat` / `address` / `sign_port=wx` / `remark` …

注意第 4 步的接口**不区分签到还是签退**，服务端按当前状态自己决定做什么。所以每次提交前都会先查一次状态（第 3 步）：
- 目标动作已经完成 → 跳过
- 服务端做了另一个动作（比如早上漏签，下午提交被当成补签到）→ 再提交一次

## 代码结构

```
src/
  AndroidManifest.xml
  res/                         图标、颜色、样式、drawable
  assets/                      地图选点页 map_picker.html + MapLibre GL JS 5.24.2（BSD-3-Clause）
  com/harness/ccmtvcheckin/
    MainActivity.java          四个 Tab 界面（纯代码构建，无 XML 布局、无 AndroidX）
    MapPickerActivity.java     内置地图选点页（WebView 壳 + 系统定位 + 回传经纬度）
    Prefs.java                 配置
    State.java                 记录每个时段「今天已完成」
    Holidays.java              内置 2026–2027 法定节假日 / 调休上班日数据
    HolidayUpdater.java        启动时后台在线更新节假日数据 + 本地缓存
    Scheduler.java             随机窗口 + setAlarmClock + 后备档位 + 周末 / 节假日 / 请假跳过
    AlarmReceiver.java         闹钟到点执行（WakeLock / WifiLock）
    Checkin.java               登录 / 查状态 / 提交 / 重试 / 自愈
    Notifier.java              高重要性通知（横幅）
    BootReceiver.java          开机 / 更新 / 改时间后重排
    Logs.java                  日志（界面可看，同时写 /sdcard/Android/data/<包名>/files/checkin.log；自动裁剪旧日志）
build_apk.ps1                  离线构建脚本
tools/make_icon.py             从 assets/icon_1024.png 生成各密度图标（Pillow）
assets/icon_1024.png           图标母版
docs/screenshots/              README 截图
```

## 自己构建

不需要 Android Studio / Gradle，Windows + PowerShell 离线构建（`aapt2 compile → aapt2 link → javac → d8 → zipalign → apksigner`；地图脚本与资源已随源码放在 `src/assets/`，构建时无需联网下载依赖）。

### 推荐：交给 AI Agent 一键构建（复制即用）

**推荐用 AI Agent 来构建**：不用自己研究 JDK / Android SDK 的版本和命令。把下面整段复制给能操作本机终端的 AI Agent（Claude Code、Codex、DSH 等），它会自己找到并克隆仓库、检查工具（缺工具时会先问你），然后完成构建并回报产物。构建脚本目前是 **Windows PowerShell** 脚本；macOS / Linux 用户请让 Agent 按脚本流程适配，或在 Windows 环境下构建。

```text
请在 Windows 上帮我构建「考勤助手」Android APK。

仓库：https://github.com/niumahero/ccmtv-checkin （public）。如果当前目录不是这个仓库，请先 git clone（没有 git 就下载 zip 解压）并进入仓库根目录（应能看到 build_apk.ps1、src/AndroidManifest.xml、src/com/harness/ccmtvcheckin/）。

1. 检查本机工具；缺少的先告诉我需要装什么，等我确认后再安装：
   - JDK 17：javac.exe、keytool.exe（可从 Adoptium Temurin 17 获取）
   - Android SDK build-tools 34.0.0：aapt2.exe、d8.bat、zipalign.exe、apksigner.bat
   - Android SDK Platform 的 android.jar：API Level 33（官方 SDK 一般在 platforms\android-33\android.jar）
   依次查找 PATH、ANDROID_HOME / ANDROID_SDK_ROOT 和常见安装目录。若缺少 Android SDK，可用 Android 命令行工具的 sdkmanager 安装 "platforms;android-33" 和 "build-tools;34.0.0"。
2. 在仓库根目录放置或指定工具：把 JDK、build-tools、platform 分别放到 jdk\、build-tools\、platform\（脚本按文件名递归查找，不要求子目录名），或者运行时用 -Jdk <JDK目录> -BuildTools <build-tools目录> -AndroidJar <android.jar路径> 显式传入。
3. 在仓库根目录运行：
   powershell -NoProfile -ExecutionPolicy Bypass -File build_apk.ps1
   （需要时可加参数：-OutDir <输出目录>；注意 -OutDir 指定的目录会被整目录清空重建，不要指向已有重要文件的目录，不确定就不传，用默认 out\。）
   脚本包含中文，必须保持 UTF-8 BOM 编码，不要改它的编码。第一次运行会自动生成 debug.keystore，属正常现象。
4. 成功后告诉我：APK 的完整路径（默认 out\CCMTVCheckin.apk）、文件大小、SHA-256（Get-FileHash -Algorithm SHA256）、签名校验结果（apksigner verify --print-certs）。
5. 如果编译失败，把关键报错原文贴出来并分析原因。
```

### 手动构建（Windows + PowerShell）

#### 准备工具

在仓库根目录下建 `jdk\`、`build-tools\`、`platform\` 三个目录（或放在 `tools\jdk\`、`tools\build-tools\`、`tools\platform\`），把下面三样内容放进去；**脚本按文件名递归查找，不要求子目录叫什么名字**：

- **JDK 17**（实测 Temurin 17.0.20.1）：需要 `bin\javac.exe`、`bin\keytool.exe`。可从 [Adoptium Temurin 17](https://adoptium.net/temurin/releases/?version=17) 下载 zip 解压。
- **Android SDK build-tools 34.0.0**（实测版本）：需要 `aapt2.exe`、`d8.bat`、`zipalign.exe`、`apksigner.bat`。官方 SDK 里的位置是 `<sdk>\build-tools\34.0.0\`。
- **Android SDK Platform 的 `android.jar`，API Level 33**（实测 `AndroidVersion.ApiLevel=33` 可用）：官方 SDK 里的位置是 `<sdk>\platforms\android-33\android.jar`（以 `source.properties` 里的 `AndroidVersion.ApiLevel=33` 为准）。

> 没有现成 SDK 时：装好 JDK 17 后，可从 [Android 命令行工具](https://developer.android.com/studio#command-line-tools-only) 获取 `sdkmanager`，再执行 `sdkmanager "platforms;android-33" "build-tools;34.0.0"`，把 `platforms\android-33` 和 `build-tools\34.0.0` 分别放进仓库根目录的 `platform\`、`build-tools\` 即可。
>
> `build_apk.ps1` 含中文注释，Windows PowerShell 5.1 读取需要 UTF-8 BOM；如果编辑后报字符串解析错误，请保持 BOM 编码。

#### 构建命令

```powershell
powershell -ExecutionPolicy Bypass -File build_apk.ps1
```

工具不在默认目录时显式传参：

```powershell
powershell -ExecutionPolicy Bypass -File build_apk.ps1 -Jdk D:\jdk17 -BuildTools D:\bt34 -AndroidJar D:\android-33\android.jar -OutDir D:\CCMTV-out
```

产物：`out\CCMTVCheckin.apk`（默认输出目录，`-OutDir` 可改）。第一次运行若仓库根目录没有 `debug.keystore`，脚本会自动生成调试签名。

> ⚠️ **`-OutDir` 指定的目录会在构建开始时被整目录清空重建**，请不要指向已有重要文件的目录；不传 `-OutDir` 时只清理仓库下的 `out\`。

校验产物（可选）：

```powershell
Get-FileHash out\CCMTVCheckin.apk -Algorithm SHA256
```

## 常见问题

**Q：需要让 App 一直在后台挂着吗？**
不需要。App 不常驻、没有前台服务，也不用把它留在最近任务里；到点系统闹钟会把它唤醒，跑完就结束。平时把 App 划掉、重启手机都不影响（前提：「省电策略 → 无限制」+「自启动」开着，可用界面里的「权限自检」检查）。

**Q：到点了没签到 / 闹钟不响？**
多半是被系统省电策略拦了。打开 App 点 **「权限自检」**，逐项看：通知权限、电池优化（要选「无限制 / 已忽略」）、精确闹钟（要允许）；再到系统设置里把「自启动」打开。已实测：小米手机（HyperOS，Android 17）、小米平板（Android 16）、iQOO（OriginOS）、realme（ColorOS，较早版本）。

**Q：通知栏有通知，但没有横幅弹出来？**
到系统设置 → 通知管理 → 考勤助手，打开「悬浮通知 / 横幅」（MIUI 里叫「悬浮通知」）。

**Q：手机重启后还会自动运行吗？**
会。开机后 App 收到 `BOOT_COMPLETED` 会把闹钟重新排好（前提：「自启动」允许）。

**Q：时间可以改吗？我们单位不是 7:40~7:55 / 16:00~16:30。**
可以。界面上点「签到窗口」「签到截止」「签退窗口」「签退最早」都能改，改完立即生效。默认 08:00 截止、16:00 起签退。

**Q：周末 / 节假日要上班怎么办？**
- 周末要上班：把「周末不签到」的勾去掉；
- 法定节假日：已内置 2026–2027 年数据，但**「法定节假日自动跳过」默认是关的**——要跳过就把它勾上，放假的日期自动不打卡；调休上班的周末会按工作日打卡；不勾就照常打卡；
- 临时调休 / 请假：在「请假日期」里填 `yyyy-MM-dd`，多个用逗号分隔。

**Q：每年节假日安排会变，数据会过期吗？**
不会。App 启动时会在后台自动拉「当年 + 次年」的数据（jsDelivr 优先、raw.githubusercontent 备用），成功后缓存到本地，24 小时内不重复拉；拉不到就沿用上一次的缓存，再不行用内置的 2026–2027 兜底。每年年底国务院公布次年安排后，开源数据 [NateScarlet/holiday-cn](https://github.com/NateScarlet/holiday-cn) 更新了，App 下次启动会自动拿到新数据，不用重新打包。

**Q：提示「不在签到范围内」或签到地址不对？**
坐标是 **GCJ-02**：到「账号」页点「地图选点」——可以点「定位当前位置」、搜索地名 / 楼栋，或直接在地图上点一下，再点「使用此位置」自动回填（底图是 WGS-84，App 会自动换算成 GCJ-02 再填进来）；也可以手填高德 / 腾讯地图上查到的 GCJ-02 坐标，经度在前、纬度在后。地址文本是提交时带上的文字，可留空。

**Q：地图选点页打不开地图 / 一直加载？**
地图选点需要联网：底图来自 OpenFreeMap，地名搜索来自 Photon（都基于 OpenStreetMap，不需要申请 key、也不需要登录）。没网或底图加载失败时页面会提示「地图加载失败」，可以点「重试」或返回上一页手填经纬度——手填和自动考勤都不受影响。底图是 OSM 数据，国内 POI / 楼栋标注不如商业地图细，选点时按道路和院区轮廓认位置即可。

**Q：搜不到某栋楼 / 搜索结果不太准？**
搜索用的是 OpenStreetMap 数据（Photon 服务），不是高德 / 腾讯的 POI，覆盖和中文别名都有限：尽量用全名或更具体的词（如「XX 医院门诊楼」「XX 小区 3 号楼」）；仍搜不到就直接在底图上找，或点「定位当前位置」把自己带到附近再微调。最终坐标以蓝色标记为准，可拖动微调后点「使用此位置」。

**Q：点「定位当前位置」没反应 / 提示定位失败？**
先确认手机系统「位置信息」总开关已打开，并允许考勤助手使用位置（首次点击会弹系统权限框，选「精确位置 / 仅在使用中允许」）。室内 GPS 信号弱时要等几秒到二十秒；超时会提示失败，这时可以直接搜索地名或在地图上点选。新用户（输入框里还没有坐标）第一次进入选点页时，会自动尝试定位一次。

**Q：地图选点 / 定位 / 搜索会把我的信息传出去吗？**
- 「定位当前位置」用的是手机系统定位（`LocationManager`），坐标只在手机本地换算成 GCJ-02 并填进输入框，不会发给作者或任何地图服务；只有你点「使用此位置」并「保存并启用」才会写入本地配置。
- 打开选点页时，App 会像浏览网页一样向 OpenFreeMap 请求当前视野的地图样式和瓦片（不带账号密码，但对方能看到你查看的地图范围）。
- 用搜索时，输入的关键词和当前地图中心附近的坐标会发给 Photon（`photon.komoot.io`）用于检索和排序（不带账号密码）。
- 以上地图 / 搜索相关请求都不包含账号和密码；账号密码只会在你登录 CCMTV 时发送给 CCMTV。

**Q：换手机 / 重装 App 之后要重新填吗？**
要。账号、密码、坐标、班次名都只保存在本机 SharedPreferences，没有云端同步。

**Q：会泄露账号密码吗？**
不会上传给作者：App 没有自己的服务器，账号密码只存在本地，仅在登录 CCMTV 时发送给 CCMTV。

## 更新日志

### v1.3.6（当前）
- 新增 **现代 4 Tab 界面**：底部导航「首页 / 考勤 / 账号 / 我的」，每个 Tab 独立滚动且在已测试机型上一屏放得下；深蓝渐变 Hero、蓝色竖条分区标题、圆角卡片、账号页两列紧凑表单 + 独立「保存并启用」、「我的」页改成带图标的设置列表行（查看日志 / 权限自检 / 关于考勤助手）；非首页按返回键先回首页
- 新增「关于考勤助手」（作者与开源许可）：首页 Hero 显示版本胶囊；「我的」页入口 + 页脚（版本、作者 niumahero、MIT License）；弹窗列出项目主页、问题反馈、MIT 许可与第三方署名（MapLibre GL JS、OpenFreeMap / OpenMapTiles / OpenStreetMap、Photon、holiday-cn），可点「打开 GitHub」跳转项目仓库
- 首页「最近日志」改为 **固定高度圆角框内滚动**，只展示最近 3 条；右上「查看全部 ›」打开日志弹窗（最近 25 条、可清空）
- 新增 **日志自动清理**：界面日志缓存只保留最近 60 条、外部 `checkin.log` 只保留最近 200 条（单条最长 500 字符），启动时自动把历史堆积裁到上限内
- 文案精简：修正首页「使用说明」（首次使用指向权限自检 / 账号 / 考勤，区分只读测试与真实提交）；缩短两条时间 / 请假 chip 文案避免折行；考勤页加「测试接口只读 · 立即执行会真实提交」提示
- 新增 **内置地图选点**：在 App 内点地图落点 / 拖动蓝色标记，自动回填经度、纬度（已换算成 GCJ-02，与考勤沿用的坐标一致）；也可继续手填
- 新增 **搜索地名 / 楼栋**：选点页顶部搜索框，输入关键词（如医院、院区、楼栋名）→ 结果列表 → 点一条自动跳转并落点；搜索源 Photon（OSM 数据，免 key），无结果 / 失败有提示
- 新增 **定位当前位置**：点选点页右上角「定位当前位置」，用系统 `LocationManager` 取当前坐标（WGS-84 → GCJ-02），落点后仍可拖动微调 / 重新搜索 / 重新点选；新用户没有已存坐标、首次进入选点页时自动尝试定位一次
- 新增定位权限 `ACCESS_COARSE_LOCATION` / `ACCESS_FINE_LOCATION`：只在选点页需要时申请；拒绝后仍可搜索地名或在地图上点选
- 地图底图采用开源 **MapLibre GL JS 5.24.2 + OpenFreeMap**（OpenStreetMap 数据）：免 key、免注册；选点页保留地图署名
- 地址文本不自动带出（避免 OSM 区县 / 街道与国内地址不一致造成误导），沿用已保存的或手改
- APK 体积约 486 KB（内置 MapLibre 地图库）
- 界面说明与「经度 / 纬度」字段标题同步更新，不再限定用高德

### v1.3.5（未单独成版）
- 初版内置地图选点（MapLibre GL JS + OpenFreeMap，免 key），随即并入 v1.3.6

### v1.3.4
- 新增「首次启动权限引导」：第一次打开自动检测通知 / 电池优化 / 精确闹钟，缺失项弹窗提示并可点「去设置」逐项开启（只提示一次）
- 「法定节假日自动跳过」默认改为关闭（需要时手动勾上）；节假日截图同步为默认未勾状态

### v1.3.3
- 新增「权限自检」：查看通知 / 电池优化 / 精确闹钟状态，点击直达系统设置
- 新增「法定节假日自动跳过」开关（**默认关**，需要时打开）：内置 2026–2027 年 62 天法定节假日，调休上班的周末按工作日算；启动时自动在线更新（holiday-cn，jsDelivr / GitHub，缓存本地，失败用内置兜底）
- 新增「请假日期」：手动填不打卡的日期
- README：状态徽章、实机截图、常见问题、更新日志

### v1.3.2
- 「签到截止时间」「签退最早时间」改为可配置（默认 08:00 / 16:00）

### v1.3.1
- 图标换成鲸鱼娘（AI 生成的原创插画），去掉白边做成满幅方形图标

### v1.3.0
- 首个开源版本：纯 HTTP 后台自动签到 / 签退、随机时间窗口、周末跳过、多档后备、通知、界面美化

## 免责声明

**请在使用、分发或修改本项目之前阅读以下内容。**

1. **用途限制**：本项目仅供个人学习、技术研究与交流使用。它的用途是自动化操作 CCMTV 实习生考勤系统的签到 / 签退 —— **考勤是单位的管理制度，是否允许以自动化方式完成，由你所在的单位 / 学校说了算**。使用前请自行确认这样做不违反你的实习协议、考勤规定或校纪校规。
2. **风险自负**：使用本软件产生的一切后果（包括但不限于考勤记录被认定为无效、被要求补签或说明、纪律处分、账号被停用或封禁、数据丢失等）**由使用者自行承担**，作者不对任何直接或间接损失负责。
3. **无任何担保**：本软件按「现状」（AS IS）提供，不附带任何明示或暗示的担保，包括但不限于可用性、准确性、及时性或适用于特定目的。考勤系统的接口、页面和规则可能随时变化，作者没有义务维护或更新，也不保证本软件何时会失效。
4. **不收集数据**：本软件没有自己的服务器，不向作者上传数据。账号、密码、坐标仅保存在你自己的手机本地（SharedPreferences），不会同步到云端。运行期间会产生的网络请求包括：向 CCMTV 接口登录 / 查询 / 提交考勤（登录会发送账号密码，提交会发送你填写的经纬度与地址文本）；启动时从 jsDelivr / raw.githubusercontent 拉取 holiday-cn 节假日数据（不携带账号密码）；打开「地图选点」时向 OpenFreeMap 请求当前视野的地图样式与瓦片（不带账号密码，但会暴露当前查看的地图范围，受 OpenFreeMap 条款约束）；使用地名搜索时，关键词与当前地图中心附近的坐标会发给 Photon（`photon.komoot.io`）用于检索排序（受 Photon 条款约束）；「定位当前位置」使用手机系统定位，结果只在本地处理、不上传。请自行妥善保管设备，由此产生的泄露风险与作者无关。
5. **与官方无关**：本项目是第三方独立作品，与 CCMTV（临床频道）及其关联方**没有任何关系**，未获其授权、认可或赞助；文中出现的名称与接口归各自权利人所有。
6. **接口与协议**：项目为实现功能调用了上述系统的公开网页接口。使用者应自行评估该行为是否符合其服务条款；作者不对接口的合法性、稳定性作任何承诺。
7. **合规义务**：使用者应遵守所在地区的法律法规以及所在单位的管理制度。因违规使用造成的后果由使用者自行承担。
8. **侵权处理**：图标为 AI 生成的原创插画（鲸鱼娘）；代码为原创（内置地图库 MapLibre GL JS 为 BSD-3-Clause 开源软件，地图数据与搜索来自 OpenStreetMap / OpenMapTiles / Photon，分别遵循其各自的许可与署名要求）。如权利人认为本项目内容侵犯其权益，请通过 Issue 联系，作者会在核实后尽快处理。

**使用、构建或安装本软件，即表示你已阅读、理解并同意以上全部条款。如果你不同意，请不要使用。**

## 开源与署名

本项目自身代码以 [MIT](LICENSE) 发布。内置地图选点页用到了下面这些开源项目与开放数据，在此致谢并保留其署名：

| 组件 / 数据 | 用途 | 许可 / 条款 | 出处 |
|---|---|---|---|
| **MapLibre GL JS 5.24.2** | 在选点页的 WebView 里渲染矢量地图 | **BSD-3-Clause**（版权归 MapLibre contributors）；许可全文随包放在 [`src/assets/LICENSE.txt`](src/assets/LICENSE.txt)，同时打进 APK 的 `assets/LICENSE.txt` | [github.com/maplibre/maplibre-gl-js](https://github.com/maplibre/maplibre-gl-js) |
| **OpenFreeMap**（公共实例） | 在线提供地图样式、字体、精灵图与矢量瓦片 | 公共实例免费、无需 key；[要求署名](https://openfreemap.org/)、无 SLA；使用受其条款约束 | [openfreemap.org](https://openfreemap.org/) |
| **OpenMapTiles** | 矢量瓦片数据 schema 与衍生数据 | 署名 `© OpenMapTiles` | [openmaptiles.org](https://www.openmaptiles.org/) |
| **OpenStreetMap** 贡献者 | 底层地图与地名数据 | 数据以 ODbL 1.0 发布，需署名 `© OpenStreetMap contributors` | [openstreetmap.org/copyright](https://www.openstreetmap.org/copyright) |
| **Photon**（komoot） | 地名 / 楼栋搜索与地址检索（仅在线调用公共实例，App 内没有分发 Photon 代码） | [使用条款](https://photon.komoot.io/)：fair use，大量使用会被限流，可用性不作保证；数据来自 OpenStreetMap | [photon.komoot.io](https://photon.komoot.io/) |
| **holiday-cn** | 内置 2026–2027 年法定节假日 / 调休上班数据来源 | 按数据源仓库说明使用 | [NateScarlet/holiday-cn](https://github.com/NateScarlet/holiday-cn) |

**地图页上的署名**：选点页右下角的「OpenFreeMap © OpenMapTiles Data from OpenStreetMap」由 MapLibre 的 AttributionControl 按 OpenFreeMap 的署名要求显示，请勿在改动界面时隐藏或删除。

**MapLibre GL JS 的 BSD-3-Clause** 要求二进制分发时在文档 / 随包材料中保留版权声明、条件列表与免责声明。本项目在仓库 `src/assets/LICENSE.txt` 与 APK 的 `assets/LICENSE.txt` 中保留了原文；如果你自行重新打包或单独分发 APK，请一并保留。

## License

[MIT](LICENSE)
