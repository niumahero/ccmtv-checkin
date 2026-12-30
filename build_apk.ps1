<#
  考勤助手 —— 离线构建脚本（不需要 Gradle / Android Studio）

  流程：aapt2 compile -> aapt2 link -> javac -> d8 -> 塞进 APK -> zipalign -> apksigner

  准备三样工具（解压到仓库根目录下即可，脚本会自动寻找）：
    jdk\          JDK 17（解压后带 bin\javac.exe）
    build-tools\  Android SDK build-tools（含 aapt2.exe / d8.bat / zipalign.exe / apksigner.bat）
    platform\     Android SDK platform（含 android.jar，API 33 实测可用）

  也可以显式指定：-Jdk、-BuildTools、-AndroidJar、-OutDir

  用法：
    powershell -ExecutionPolicy Bypass -File build_apk.ps1
    # 产物：out\CCMTVCheckin.apk
#>
param(
    [string]$Jdk,
    [string]$BuildTools,
    [string]$AndroidJar,
    [string]$OutDir
)

# 注意：javac / d8 这些原生程序会把「警告」写到 stderr，
# PowerShell 在 Stop 模式下会把它当成致命错误。所以用 Continue，
# 每一步自己检查 $LASTEXITCODE。
$ErrorActionPreference = 'Continue'

$Root = Split-Path -Parent $MyInvocation.MyCommand.Path
$SRC  = Join-Path $Root 'src'
$OUT  = if ($OutDir) { $OutDir } else { Join-Path $Root 'out' }
$KS   = Join-Path $Root 'debug.keystore'

function Find-First([string]$base, [string]$filter) {
    if (-not (Test-Path $base)) { return $null }
    Get-ChildItem $base -Recurse -Filter $filter -ErrorAction SilentlyContinue | Select-Object -First 1
}

# ---- JDK ----
if ($Jdk) {
    $Javac = Join-Path $Jdk 'bin\javac.exe'
} else {
    $hit = $null
    foreach ($base in @((Join-Path $Root 'jdk'), (Join-Path $Root 'tools\jdk'))) {
        $hit = Find-First $base 'javac.exe'
        if ($hit) { break }
    }
    if (-not $hit) { Write-Host '找不到 javac.exe —— 请把 JDK 17 解压到 .\jdk\ 下，或用 -Jdk 指定'; exit 1 }
    $Javac = $hit.FullName
}
$JDKROOT = Split-Path -Parent (Split-Path -Parent $Javac)
$Keytool = Join-Path $JDKROOT 'bin\keytool.exe'

# ---- build-tools ----
if ($BuildTools) {
    $BT = $BuildTools
} else {
    $hit = $null
    foreach ($base in @((Join-Path $Root 'build-tools'), (Join-Path $Root 'tools\build-tools'))) {
        $hit = Find-First $base 'aapt2.exe'
        if ($hit) { break }
    }
    if (-not $hit) { Write-Host '找不到 aapt2.exe —— 请把 Android build-tools 解压到 .\build-tools\ 下'; exit 1 }
    $BT = Split-Path -Parent $hit.FullName
}
$Aapt2     = Join-Path $BT 'aapt2.exe'
$D8        = Join-Path $BT 'd8.bat'
$Zipalign  = Join-Path $BT 'zipalign.exe'
$Apksigner = Join-Path $BT 'apksigner.bat'

# ---- android.jar ----
if ($AndroidJar) {
    $PLAT = $AndroidJar
} else {
    $hit = $null
    foreach ($base in @((Join-Path $Root 'platform'), (Join-Path $Root 'tools\platform'))) {
        $hit = Find-First $base 'android.jar'
        if ($hit) { break }
    }
    if (-not $hit) { Write-Host '找不到 android.jar —— 请把 Android platform 解压到 .\platform\ 下'; exit 1 }
    $PLAT = $hit.FullName
}

foreach ($f in @($Javac, $Aapt2, $D8, $Zipalign, $Apksigner, $PLAT)) {
    if (-not (Test-Path $f)) { throw "缺少组件: $f" }
}

# d8.bat 需要能找到 java
$env:JAVA_HOME = $JDKROOT
$env:PATH = (Join-Path $JDKROOT 'bin') + ';' + $env:PATH

if (Test-Path $OUT) { Remove-Item $OUT -Recurse -Force }
New-Item -ItemType Directory -Path $OUT | Out-Null
New-Item -ItemType Directory -Path (Join-Path $OUT 'classes') | Out-Null
New-Item -ItemType Directory -Path (Join-Path $OUT 'dex') | Out-Null

Write-Host '[1/7] aapt2 compile（编译资源）...'
$RES = Join-Path $SRC 'res'
$resZip = Join-Path $OUT 'res.zip'
& $Aapt2 compile --dir $RES -o $resZip
if ($LASTEXITCODE -ne 0) { throw "aapt2 compile 失败 ($LASTEXITCODE)" }

Write-Host '[2/7] aapt2 link（生成基础 APK + R.java）...'
$GEN = Join-Path $OUT 'gen'
New-Item -ItemType Directory -Path $GEN | Out-Null
$ASSETS = Join-Path $SRC 'assets'
if (-not (Test-Path (Join-Path $ASSETS 'map_picker.html'))) { throw "缺少选点页资源: $ASSETS\map_picker.html" }
& $Aapt2 link -o (Join-Path $OUT 'base.apk') `
    -I $PLAT `
    --manifest (Join-Path $SRC 'AndroidManifest.xml') `
    --min-sdk-version 23 --target-sdk-version 33 `
    --auto-add-overlay `
    --java $GEN `
    -A $ASSETS `
    $resZip
if ($LASTEXITCODE -ne 0) { throw "aapt2 link 失败 ($LASTEXITCODE)" }

Write-Host '[3/7] javac 编译 Java 源码...'
$sources = @(Get-ChildItem (Join-Path $SRC 'com') -Recurse -Filter *.java | ForEach-Object { $_.FullName })
$sources += @(Get-ChildItem $GEN -Recurse -Filter *.java -ErrorAction SilentlyContinue | ForEach-Object { $_.FullName })
Write-Host "      共 $($sources.Count) 个源文件（含自动生成的 R.java）"
& $Javac -encoding UTF-8 -source 8 -target 8 -nowarn `
    -bootclasspath $PLAT `
    -d (Join-Path $OUT 'classes') `
    $sources 2>&1 | Where-Object { $_ -notmatch 'bootstrap class path|source value 8|target value 8|deprecat' } | ForEach-Object { "      $_" }
if ($LASTEXITCODE -ne 0) { throw "javac 失败 ($LASTEXITCODE)" }

Write-Host '[4/7] d8 生成 classes.dex...'
$classes = Get-ChildItem (Join-Path $OUT 'classes') -Recurse -Filter *.class | ForEach-Object { $_.FullName }
& $D8 --release --min-api 23 --lib $PLAT --output (Join-Path $OUT 'dex') $classes 2>&1 |
    Where-Object { $_ -notmatch '^Warning|^$' } | ForEach-Object { "      $_" }
if ($LASTEXITCODE -ne 0) { throw "d8 失败 ($LASTEXITCODE)" }
if (-not (Test-Path (Join-Path $OUT 'dex\classes.dex'))) { throw "没生成 classes.dex" }

Write-Host '[5/7] 把 classes.dex 塞进 APK...'
Add-Type -AssemblyName System.IO.Compression.FileSystem
$apk = Join-Path $OUT 'base.apk'
$zip = [System.IO.Compression.ZipFile]::Open($apk, 'Update')
$existing = $zip.Entries | Where-Object { $_.FullName -eq 'classes.dex' }
foreach ($e in $existing) { $e.Delete() }
[void][System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile(
    $zip, (Join-Path $OUT 'dex\classes.dex'), 'classes.dex', [System.IO.Compression.CompressionLevel]::Optimal)
$zip.Dispose()

Write-Host '[6/7] zipalign...'
& $Zipalign -f -p 4 $apk (Join-Path $OUT 'aligned.apk')
if ($LASTEXITCODE -ne 0) { throw "zipalign 失败 ($LASTEXITCODE)" }

Write-Host '[7/7] 签名...'
if (-not (Test-Path $KS)) {
    Write-Host '      生成调试 keystore（第一次构建）...'
    & $Keytool -genkeypair -keystore $KS -alias androiddebugkey `
        -storepass android -keypass android `
        -dname "CN=Android Debug,O=Android,C=US" `
        -keyalg RSA -keysize 2048 -validity 10000 2>&1 | Out-Null
}
$final = Join-Path $OUT 'CCMTVCheckin.apk'
& $Apksigner sign --ks $KS --ks-pass pass:android --key-pass pass:android `
    --out $final (Join-Path $OUT 'aligned.apk') 2>&1 | ForEach-Object { "      $_" }
if ($LASTEXITCODE -ne 0) { throw "apksigner 失败 ($LASTEXITCODE)" }

Write-Host ''
Write-Host '================ 构建成功 ================'
Get-Item $final | ForEach-Object { "  $($_.FullName)   $([math]::Round($_.Length/1KB,1)) KB" }
Write-Host ''
Write-Host '校验签名：'
& $Apksigner verify --print-certs $final 2>&1 | Select-Object -First 4 | ForEach-Object { "  $_" }
