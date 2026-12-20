[CmdletBinding()]
param(
    [switch]$Step0Only,
    [switch]$DebugBuild,
    [switch]$SkipSmoke
)

$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$OutputEncoding = [System.Text.Encoding]::UTF8

$Root = Split-Path -Parent $MyInvocation.MyCommand.Path
Push-Location $Root
$failed = $false
$variant = if ($DebugBuild) { "debug" } else { "release" }

function Fail-Step([string]$Msg) {
    Write-Host "[FAIL] $Msg" -ForegroundColor Red
    $script:failed = $true
}

function Parse-GradleVersion([string]$GradleFile) {
    $text = Get-Content -LiteralPath $GradleFile -Raw -Encoding UTF8
    $vc = if ($text -match 'versionCode\s*=\s*(\d+)') { [int]$Matches[1] } else { throw "无法解析 versionCode" }
    $vn = if ($text -match 'versionName\s*=\s*"([^"]+)"') { $Matches[1].Trim() } else { throw "无法解析 versionName" }
    return @{ Code = $vc; Name = $vn }
}

try {
    Write-Host "=== [0/4] 工程红线门禁 (qa-kit) ==="
    $qaRedlines = [System.IO.Path]::GetFullPath((Join-Path $Root "..\..\tool\qa-kit\redlines.ps1"))
    if ((Test-Path -LiteralPath $qaRedlines) -and (Test-Path -LiteralPath (Join-Path $Root "redlines.json"))) {
        & $qaRedlines -ProjectRoot $Root
        if ($LASTEXITCODE -ne 0) { Fail-Step "红线门禁未通过 ($LASTEXITCODE)"; exit 1 }
    } else {
        Write-Host "[SKIP] 未检测到外部 qa-kit 或 redlines.json，跳过红线门禁" -ForegroundColor Yellow
    }
    if ($Step0Only) { Write-Host "`n[VERIFY PASSED] solosurf 第 0 步通过" -ForegroundColor Green; exit 0 }

    Write-Host "`n=== [1/4] 检查 Android 构建与调试环境 (模式: $variant) ==="
    $javaCmd = Get-Command java -ErrorAction SilentlyContinue
    $gradleWrapper = Join-Path $Root "gradlew.bat"
    $gradleCmd = if (Test-Path $gradleWrapper) { $gradleWrapper } else {
        $g = Get-Command gradle -ErrorAction SilentlyContinue | Select-Object -ExpandProperty Source -ErrorAction SilentlyContinue
        if ($g) { $g } elseif ($env:GRADLE_HOME -and (Test-Path (Join-Path $env:GRADLE_HOME "bin\gradle.bat"))) {
            Join-Path $env:GRADLE_HOME "bin\gradle.bat"
        } else {
            Get-ChildItem -Path "C:\Gradle\*\bin\gradle.bat" -ErrorAction SilentlyContinue |
                Sort-Object FullName -Descending |
                Select-Object -First 1 -ExpandProperty FullName
        }
    }
    $sdkDir = $env:ANDROID_HOME
    if (-not $sdkDir -and (Test-Path (Join-Path $Root "local.properties"))) {
        $sdkLine = Get-Content (Join-Path $Root "local.properties") | Where-Object { $_ -match "^sdk\.dir=" } | Select-Object -First 1
        if ($sdkLine) {
            $sdkDir = ($sdkLine -replace "^sdk\.dir=", "") -replace "\\\\", "\" -replace "\\:", ":"
        }
    }
    $adbCmd = Get-Command adb -ErrorAction SilentlyContinue | Select-Object -ExpandProperty Source -ErrorAction SilentlyContinue
    if (-not $adbCmd -and $sdkDir) {
        $candidateAdb = Join-Path $sdkDir "platform-tools\adb.exe"
        if (Test-Path $candidateAdb) { $adbCmd = $candidateAdb }
    }
    $btDir = $null
    if ($sdkDir -and (Test-Path (Join-Path $sdkDir "build-tools"))) {
        $btDir = Get-ChildItem (Join-Path $sdkDir "build-tools") -Directory | Sort-Object Name -Descending | Select-Object -First 1
    }
    $hasReleaseKey = $false
    $keyCandidates = @(
        $env:YORU_KEYSTORE_PROPS,
        (Join-Path $Root "..\release-signing\keystore.properties"),
        (Join-Path $Root "local.properties")
    ) | Where-Object { $_ -and (Test-Path -LiteralPath $_) }
    foreach ($kc in $keyCandidates) {
        if ((Get-Content -LiteralPath $kc -Raw -ErrorAction SilentlyContinue) -match "(?m)^YORU_STORE_FILE\s*=\s*\S+") {
            $hasReleaseKey = $true
            break
        }
    }
    Write-Host "签名配置: $(if ($hasReleaseKey) { 'release keystore' } else { 'debug fallback (未配置 YORU_STORE_FILE)' })"

    if (-not $javaCmd -or -not $gradleCmd -or -not $sdkDir -or -not (Test-Path $sdkDir)) {
        Write-Host "[BLOCKED] 本机缺少 Android 编译环境：" -ForegroundColor Yellow
        Write-Host "  - java: $(if ($javaCmd) { $javaCmd.Source } else { 'MISSING (需 JDK 17/21)' })"
        Write-Host "  - gradle/gradlew.bat: $(if ($gradleCmd) { $gradleCmd } else { 'MISSING' })"
        Write-Host "  - Android SDK: $(if ($sdkDir -and (Test-Path $sdkDir)) { $sdkDir } else { "MISSING ($sdkDir)" })"
        Write-Host "  - adb: $(if ($adbCmd) { $adbCmd } else { 'MISSING' })"
        exit 2
    }

    $taskName = if ($DebugBuild) { ":app:assembleDebug" } else { ":app:assembleRelease" }
    Write-Host "`n=== [2/4] 编译 $($variant.ToUpper()) APK ($taskName) ==="
    & $gradleCmd $taskName --no-daemon
    if ($LASTEXITCODE -ne 0) { Fail-Step "$taskName 编译失败 ($LASTEXITCODE)" }

    $apk = Join-Path $Root "app\build\outputs\apk\$variant\app-$variant.apk"
    if (Test-Path -LiteralPath $apk) {
        $gVer = Parse-GradleVersion (Join-Path $Root "app\build.gradle.kts")
        $aapt2 = if ($btDir) { Join-Path $btDir.FullName "aapt2.exe" } else { $null }
        if ($aapt2 -and (Test-Path -LiteralPath $aapt2)) {
            $badging = (& $aapt2 dump badging $apk | Select-Object -First 1 | Out-String)
            if ($badging -notmatch "versionCode='$($gVer.Code)'" -or $badging -notmatch "versionName='$($gVer.Name)'") {
                Fail-Step "APK 版本与 build.gradle.kts 不一致: gradle=$($gVer.Name)($($gVer.Code)) | $badging"
            } else {
                Write-Host "[PASS] APK 元数据校验通过: v$($gVer.Name) ($($gVer.Code))" -ForegroundColor Green
            }
        }
        $apksigner = if ($btDir) { Join-Path $btDir.FullName "apksigner.bat" } else { $null }
        if ($apksigner -and (Test-Path -LiteralPath $apksigner)) {
            & $apksigner verify $apk
            if ($LASTEXITCODE -ne 0) { Fail-Step "APK 签名校验失败 ($LASTEXITCODE)" }
            else { Write-Host "[PASS] APK 签名校验通过 ($variant)" -ForegroundColor Green }
        }
    } else {
        Fail-Step "未找到编译产物: $apk"
    }

    Write-Host "`n=== [3/4] 执行 JVM 单元测试 (testDebugUnitTest) ==="
    & $gradleCmd :app:testDebugUnitTest --no-daemon
    if ($LASTEXITCODE -ne 0) { Fail-Step "testDebugUnitTest 单测失败 ($LASTEXITCODE)" }

    if ($failed) {
        Write-Host "`n[VERIFY FAILED] solosurf 编译或单测未通过，中止后续冒烟" -ForegroundColor Red
        exit 1
    }

    Write-Host "`n=== [4/4] 真实设备 $variant 包启动冒烟与 Logcat 零 ERROR 检查 ==="
    if ($SkipSmoke) {
        Write-Host "[SKIP] 已按 -SkipSmoke 跳过真机冒烟（请另行覆盖真机 NAS 枚举与压缩包流式翻页）" -ForegroundColor Yellow
        exit 0
    }
    if (-not $adbCmd) {
        Write-Host "[BLOCKED] 未找到 adb，无法执行真机/模拟器启动冒烟与日志检查" -ForegroundColor Yellow
        exit 2
    }
    $devLine = (& $adbCmd devices | Select-String -Pattern "^\S+\s+device$" | Select-Object -First 1)
    if (-not $devLine) {
        Write-Host "[BLOCKED] 未检测到在线 Android 设备或模拟器 (adb devices 无 device)，无法完成 $variant 包真机冒烟" -ForegroundColor Yellow
        exit 2
    }
    $dev = ($devLine.Line -split "\s+")[0]
    & $adbCmd -s $dev logcat -c
    & $adbCmd -s $dev install -r $apk
    if ($LASTEXITCODE -ne 0) { Fail-Step "APK 安装失败" }
    & $adbCmd -s $dev shell am start -W -n "com.xichen.yoru/.MainActivity"
    if ($LASTEXITCODE -ne 0) { Fail-Step "MainActivity 启动失败" }
    Start-Sleep -Seconds 3
    $procPid = (& $adbCmd -s $dev shell pidof com.xichen.yoru 2>$null | Out-String).Trim()
    if (-not $procPid) {
        Fail-Step "启动 3 秒后未检测到 com.xichen.yoru 进程存活"
    } else {
        Write-Host "[PASS] 进程存活 (pid=$procPid)" -ForegroundColor Green
    }
    $logOut = & $adbCmd -s $dev logcat -d -s AndroidRuntime:E Yoru:E ExoPlayerImpl:E
    $logText = ($logOut | Out-String)
    if ($logText -match "FATAL EXCEPTION|AndroidRuntime|ERROR") {
        Write-Output $logText
        Fail-Step "Logcat 检测到运行时崩溃或 ERROR"
    } else {
        Write-Host "[PASS] Logcat 零 FATAL/ERROR" -ForegroundColor Green
    }
    $extraSmoke = Join-Path $Root "scripts\smoke_nas_archive.ps1"
    if (Test-Path -LiteralPath $extraSmoke) {
        & $extraSmoke -Adb $adbCmd -Device $dev
        if ($LASTEXITCODE -ne 0) { Fail-Step "NAS 枚举/压缩包流式翻页冒烟失败" }
    } else {
        Write-Host "[INFO] 自动化已覆盖启动与崩溃日志；R8 下 NAS 枚举与压缩包流式翻页请按手测清单核对（阶段 D 补自动化）" -ForegroundColor Cyan
    }
} finally {
    Pop-Location
}

if ($failed) {
    Write-Host "`n[VERIFY FAILED] solosurf 验收未通过" -ForegroundColor Red
    exit 1
}
Write-Host "`n[VERIFY PASSED] solosurf 全部验收项通过 ($variant)" -ForegroundColor Green
exit 0
