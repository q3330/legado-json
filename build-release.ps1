#Requires -Version 7.0
<#
.SYNOPSIS
    legado-json 交互式编译与安装工具（PowerShell 7 专用，支持实时编译计时）。
.EXAMPLE
    双击 / 右键「使用 PowerShell 运行」进入数字菜单；
    命令行非交互模式：
      pwsh .\legado-json\build-release.ps1 -Mode release -Install
      pwsh .\legado-json\build-release.ps1 -Mode debug -Install
#>
[CmdletBinding(PositionalBinding = $false)]
param(
    [ValidateSet('', 'release', 'debug')]
    [string]$Mode = '',

    [ValidateSet('official', 'beta')]
    [string]$Channel = 'official',

    [switch]$Clean,
    [switch]$Install,
    [string]$CopyTo = '',

    [string]$StoreFile = '',
    [string]$StorePassword = '',
    [string]$KeyAlias = '',
    [string]$KeyPassword = '',

    [Parameter(ValueFromRemainingArguments = $true)]
    [string[]]$IgnoredArgs = @()
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
[Console]::InputEncoding = [System.Text.Encoding]::UTF8
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$OutputEncoding = [System.Text.Encoding]::UTF8

$ProjectDir = $PSScriptRoot
$Gradlew = Join-Path $ProjectDir 'gradlew.bat'
$SigningProps = Join-Path $ProjectDir 'app\signing.properties'
$ReleaseApkDir = Join-Path $ProjectDir 'app\build\outputs\apk\app\release'
$DebugApkDir = Join-Path $ProjectDir 'app\build\outputs\apk\app\debug'
$DefaultTitle = "legado-json 编译与安装工具 (PowerShell $($PSVersionTable.PSVersion))"
try { $Host.UI.RawUI.WindowTitle = $DefaultTitle } catch {}

function Get-LatestApk {
    param([Parameter(Mandatory)][string]$Dir)
    if (-not (Test-Path $Dir)) { return $null }
    return Get-ChildItem -Path $Dir -Filter '*.apk' -ErrorAction SilentlyContinue |
        Sort-Object LastWriteTime -Descending |
        Select-Object -First 1
}

function Format-Elapsed {
    param([Parameter(Mandatory)][TimeSpan]$Span)
    if ($Span.TotalHours -ge 1) {
        return '{0:00}:{1:00}:{2:00}' -f [int]$Span.TotalHours, $Span.Minutes, $Span.Seconds
    }
    return '{0:00}:{1:00}' -f $Span.Minutes, $Span.Seconds
}

function Invoke-GradleWithTimer {
    param(
        [Parameter(Mandatory)][string[]]$GradleArgs,
        [Parameter(Mandatory)][string]$TypeLabel
    )

    $psi = [System.Diagnostics.ProcessStartInfo]::new()
    $psi.FileName = 'cmd.exe'
    $psi.WorkingDirectory = $ProjectDir
    $psi.UseShellExecute = $false
    $psi.RedirectStandardOutput = $true
    $psi.RedirectStandardError = $true
    $psi.StandardOutputEncoding = [System.Text.Encoding]::UTF8
    $psi.StandardErrorEncoding = [System.Text.Encoding]::UTF8
    $psi.CreateNoWindow = $false

    $argLine = ($GradleArgs | ForEach-Object {
        if ($_ -match '\s') { "`"$_`"" } else { $_ }
    }) -join ' '
    $psi.Arguments = "/d /c `"`"$Gradlew`" $argLine`""

    $proc = [System.Diagnostics.Process]::new()
    $proc.StartInfo = $psi

    $sw = [System.Diagnostics.Stopwatch]::StartNew()
    $currentTask = '初始化 Gradle...'
    $spinner = @('|', '/', '-', '\')
    $spinIdx = 0
    $lastTickMs = -1000L
    $esc = [char]27
    $script:statusLineVisible = $false

    function Clear-StatusLine {
        if ($script:statusLineVisible) {
            [Console]::Write("`r$esc[2K")
            $script:statusLineVisible = $false
        }
    }

    function Write-StatusLine {
        param([string]$ElapsedStr, [string]$TaskText, [string]$SpinChar)
        $shortTask = if ($TaskText.Length -gt 48) { $TaskText.Substring(0, 47) + '...' } else { $TaskText }
        [Console]::Write("`r$esc[2K[$SpinChar 编译中] 已运行 $ElapsedStr | $shortTask")
        $script:statusLineVisible = $true
    }

    function Write-GradleLine {
        param([string]$Line, [bool]$IsErr)
        Clear-StatusLine
        if ($Line -match '^>\s*Task\s+(\S+)') {
            $script:currentTask = $Matches[1]
        }
        if ($IsErr) {
            Write-Host $Line -ForegroundColor DarkYellow
        } elseif ($Line -match '^>\s*Task\s+') {
            Write-Host $Line -ForegroundColor DarkCyan
        } elseif ($Line -match '^BUILD SUCCESSFUL') {
            Write-Host $Line -ForegroundColor Green
        } elseif ($Line -match '^FAILURE:|FAILED') {
            Write-Host $Line -ForegroundColor Red
        } else {
            Write-Host $Line
        }
    }

    $script:currentTask = $currentTask
    try {
        [void]$proc.Start()
        # 使用主线程轮询 ReadLineAsync Task，彻底避免后台线程回调无 PowerShell Runspace 崩溃
        $outTask = $proc.StandardOutput.ReadLineAsync()
        $errTask = $proc.StandardError.ReadLineAsync()

        while ($null -ne $outTask -or $null -ne $errTask -or -not $proc.HasExited) {
            $hadOutput = $false

            while ($null -ne $outTask -and $outTask.IsCompleted) {
                $line = $outTask.GetAwaiter().GetResult()
                if ($null -eq $line) {
                    $outTask = $null
                } else {
                    $hadOutput = $true
                    Write-GradleLine -Line $line -IsErr $false
                    $outTask = $proc.StandardOutput.ReadLineAsync()
                }
            }

            while ($null -ne $errTask -and $errTask.IsCompleted) {
                $line = $errTask.GetAwaiter().GetResult()
                if ($null -eq $line) {
                    $errTask = $null
                } else {
                    $hadOutput = $true
                    Write-GradleLine -Line $line -IsErr $true
                    $errTask = $proc.StandardError.ReadLineAsync()
                }
            }

            if (-not $proc.HasExited -or $null -ne $outTask -or $null -ne $errTask) {
                $nowMs = $sw.ElapsedMilliseconds
                if ($hadOutput -or ($nowMs - $lastTickMs) -ge 250) {
                    $lastTickMs = $nowMs
                    $elapsedStr = Format-Elapsed -Span $sw.Elapsed
                    $spinChar = $spinner[$spinIdx % $spinner.Length]
                    $spinIdx++
                    try {
                        $Host.UI.RawUI.WindowTitle = "[$elapsedStr] $TypeLabel 编译中 - $($script:currentTask)"
                    } catch {}
                    Write-StatusLine -ElapsedStr $elapsedStr -TaskText $script:currentTask -SpinChar $spinChar
                }
                if (-not $hadOutput) {
                    Start-Sleep -Milliseconds 100
                }
            }
        }

        $proc.WaitForExit()
        Clear-StatusLine
        $sw.Stop()
        return [pscustomobject]@{
            ExitCode = $proc.ExitCode
            Elapsed  = $sw.Elapsed
        }
    } finally {
        Clear-StatusLine
        try { $Host.UI.RawUI.WindowTitle = $DefaultTitle } catch {}
        $proc.Dispose()
    }
}

function Invoke-BuildApk {
    param(
        [Parameter(Mandatory)][ValidateSet('release', 'debug')][string]$BuildType,
        [string]$UpdateChannel = 'official',
        [switch]$DoClean
    )

    if (-not (Test-Path $Gradlew)) {
        throw "未找到 gradlew.bat: $Gradlew"
    }

    $isRelease = ($BuildType -eq 'release')
    $taskName = if ($isRelease) { ':app:assembleAppRelease' } else { ':app:assembleAppDebug' }
    $apkDir = if ($isRelease) { $ReleaseApkDir } else { $DebugApkDir }
    $typeLabel = if ($isRelease) { '正式版 (Release)' } else { '测试版 (Debug)' }

    Write-Host ""
    Write-Host "========================================" -ForegroundColor Cyan
    Write-Host " legado-json $typeLabel 编译" -ForegroundColor Cyan
    Write-Host " PowerShell $($PSVersionTable.PSVersion)" -ForegroundColor DarkCyan
    if ($isRelease) {
        Write-Host " 更新渠道: $UpdateChannel" -ForegroundColor Cyan
    }
    Write-Host "========================================" -ForegroundColor Cyan

    $gradleArgs = @()
    if ($DoClean) {
        $gradleArgs += 'clean'
    }
    $gradleArgs += $taskName
    if ($isRelease) {
        $gradleArgs += "-PUPDATE_CHANNEL=$UpdateChannel"
    }
    $gradleArgs += '--console=plain'

    if ($isRelease) {
        if ($StoreFile) {
            $resolvedStore = (Resolve-Path $StoreFile).Path
            $gradleArgs += "-PRELEASE_STORE_FILE=$resolvedStore"
            if ($StorePassword) { $gradleArgs += "-PRELEASE_STORE_PASSWORD=$StorePassword" }
            if ($KeyAlias)      { $gradleArgs += "-PRELEASE_KEY_ALIAS=$KeyAlias" }
            if ($KeyPassword)   { $gradleArgs += "-PRELEASE_KEY_PASSWORD=$KeyPassword" }
            Write-Host "[签名] 使用命令行指定的签名密钥: $resolvedStore" -ForegroundColor Green
        } elseif (Test-Path $SigningProps) {
            Write-Host "[签名] 检测到 app\signing.properties，将自动使用正式签名" -ForegroundColor Green
        } else {
            Write-Warning "未检测到 app\signing.properties，产物将为未签名 Release APK（无法直接安装）。"
        }
    }

    Write-Host "[编译] 执行: .\gradlew.bat $($gradleArgs -join ' ')" -ForegroundColor Yellow
    $result = Invoke-GradleWithTimer -GradleArgs $gradleArgs -TypeLabel $typeLabel
    if ($result.ExitCode -ne 0) {
        throw "Gradle 编译失败，退出码: $($result.ExitCode)（已耗时 $(Format-Elapsed -Span $result.Elapsed)）"
    }

    $apk = Get-LatestApk -Dir $apkDir
    if (-not $apk) {
        throw "编译完成但未在 $apkDir 找到 APK 文件"
    }

    $sizeMB = [math]::Round($apk.Length / 1MB, 2)
    $sha256 = (Get-FileHash -Path $apk.FullName -Algorithm SHA256).Hash

    Write-Host ""
    Write-Host "编译成功！总耗时: $(Format-Elapsed -Span $result.Elapsed) ($([math]::Round($result.Elapsed.TotalSeconds, 1)) 秒)" -ForegroundColor Green
    Write-Host "APK 路径 : $($apk.FullName)" -ForegroundColor White
    Write-Host "文件大小 : $sizeMB MB" -ForegroundColor White
    Write-Host "SHA-256  : $sha256" -ForegroundColor DarkGray

    if ($CopyTo) {
        New-Item -ItemType Directory -Force -Path $CopyTo | Out-Null
        $destPath = Join-Path (Resolve-Path $CopyTo).Path $apk.Name
        Copy-Item -Path $apk.FullName -Destination $destPath -Force
        Write-Host "已复制到 : $destPath" -ForegroundColor Cyan
    }

    return $apk
}

function Invoke-InstallApk {
    param(
        [Parameter(Mandatory)][ValidateSet('release', 'debug')][string]$BuildType,
        [System.IO.FileInfo]$ApkFile = $null
    )

    $adb = Get-Command adb -ErrorAction SilentlyContinue
    if (-not $adb) {
        throw "未在 PATH 中找到 adb，请先配置 Android Platform-Tools。"
    }

    $apkDir = if ($BuildType -eq 'release') { $ReleaseApkDir } else { $DebugApkDir }
    $typeLabel = if ($BuildType -eq 'release') { '正式版 (Release)' } else { '测试版 (Debug)' }
    $targetApk = if ($ApkFile) { $ApkFile } else { Get-LatestApk -Dir $apkDir }

    if (-not $targetApk) {
        throw "未找到可安装的 $typeLabel APK（目录: $apkDir），请先执行编译。"
    }

    $devices = @(& adb devices | Select-Object -Skip 1 | Where-Object { $_ -match '\s+device$' })
    if ($devices.Count -eq 0) {
        throw "未检测到已连接的 ADB 设备，请连接手机并开启 USB 调试后重试。"
    }

    Write-Host ""
    Write-Host "[安装] 目标文件: $($targetApk.FullName)" -ForegroundColor Cyan
    Write-Host "[安装] 正在通过 ADB 安装 $typeLabel APK..." -ForegroundColor Yellow
    & adb install -r $targetApk.FullName
    if ($LASTEXITCODE -ne 0) {
        throw "ADB 安装失败，退出码: $LASTEXITCODE"
    }
    Write-Host "[安装] 安装成功！" -ForegroundColor Green
}

try {
    # 若命令行传入了明确参数，则按非交互模式直接执行
    $hasExplicitArgs = ($Mode -ne '') -or $Clean -or $Install -or ($CopyTo -ne '') -or ($StoreFile -ne '')
    if ($hasExplicitArgs) {
        $resolvedMode = if ($Mode -ne '') { $Mode } else { 'release' }
        $builtApk = Invoke-BuildApk -BuildType $resolvedMode -UpdateChannel $Channel -DoClean:$Clean
        if ($Install) {
            Invoke-InstallApk -BuildType $resolvedMode -ApkFile $builtApk
        }
        exit 0
    }

    # 交互式菜单模式（双击 / 右键运行默认进入）
    while ($true) {
        $latestRelease = Get-LatestApk -Dir $ReleaseApkDir
        $latestDebug = Get-LatestApk -Dir $DebugApkDir
        $relInfo = if ($latestRelease) { "已有: $($latestRelease.LastWriteTime.ToString('MM-dd HH:mm'))" } else { '未编译' }
        $dbgInfo = if ($latestDebug) { "已有: $($latestDebug.LastWriteTime.ToString('MM-dd HH:mm'))" } else { '未编译' }

        Write-Host ""
        Write-Host "============================================" -ForegroundColor Cyan
        Write-Host "  legado-json 编译与安装工具 (PowerShell 7)" -ForegroundColor Cyan
        Write-Host "============================================" -ForegroundColor Cyan
        Write-Host "  1. 编译 正式版 (Release)          [$relInfo]" -ForegroundColor White
        Write-Host "  2. 编译 测试版 (Debug)            [$dbgInfo]" -ForegroundColor White
        Write-Host "  3. 编译 正式版 并安装到设备" -ForegroundColor Green
        Write-Host "  4. 编译 测试版 并安装到设备" -ForegroundColor Green
        Write-Host "  5. 安装 已有正式版 APK 到设备" -ForegroundColor Yellow
        Write-Host "  6. 安装 已有测试版 APK 到设备" -ForegroundColor Yellow
        Write-Host "--------------------------------------------" -ForegroundColor DarkGray
        Write-Host "  直接按 Enter 键退出" -ForegroundColor DarkGray
        Write-Host "============================================" -ForegroundColor Cyan

        $choice = Read-Host "请输入数字选项 (1-6，直接按 Enter 退出)"
        if ([string]::IsNullOrWhiteSpace($choice)) {
            Write-Host "已退出。" -ForegroundColor DarkGray
            break
        }

        try {
            switch ($choice.Trim()) {
                '1' { Invoke-BuildApk -BuildType 'release' -UpdateChannel $Channel | Out-Null }
                '2' { Invoke-BuildApk -BuildType 'debug' | Out-Null }
                '3' {
                    $apk = Invoke-BuildApk -BuildType 'release' -UpdateChannel $Channel
                    Invoke-InstallApk -BuildType 'release' -ApkFile $apk
                }
                '4' {
                    $apk = Invoke-BuildApk -BuildType 'debug'
                    Invoke-InstallApk -BuildType 'debug' -ApkFile $apk
                }
                '5' { Invoke-InstallApk -BuildType 'release' }
                '6' { Invoke-InstallApk -BuildType 'debug' }
                default {
                    Write-Host "无效选项「$choice」，请输入 1-6 或直接按 Enter 退出。" -ForegroundColor Red
                }
            }
        } catch {
            Write-Host ""
            Write-Host "[错误] $($_.Exception.Message)" -ForegroundColor Red
        }
    }
} catch {
    Write-Host ""
    Write-Host "[启动失败] $($_.Exception.Message)" -ForegroundColor Red
    Read-Host "按 Enter 键退出"
    exit 1
}
