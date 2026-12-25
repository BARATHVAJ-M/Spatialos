[CmdletBinding()]
param(
    [int]$Port = 8000,
    [string]$Serial = "",
    [switch]$StartScrcpy,
    [string]$AdbPath = ""
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

function Resolve-AdbExecutable {
    param([string]$PreferredPath)

    if ($PreferredPath -and (Test-Path $PreferredPath)) {
        return $PreferredPath
    }
    $cmd = Get-Command adb -ErrorAction SilentlyContinue
    if ($cmd) {
        return $cmd.Source
    }
    $defaultSdkAdb = "D:\Android\platform-tools\adb.exe"
    if (Test-Path $defaultSdkAdb) {
        return $defaultSdkAdb
    }
    throw "adb executable not found. Add Android platform-tools to PATH or pass -AdbPath."
}

$adb = Resolve-AdbExecutable -PreferredPath $AdbPath
$adbArgs = @()
if ($Serial) {
    $adbArgs += @("-s", $Serial)
}

Write-Host "[SpatialOS-AI] Checking connected Android devices via $adb..."
$devicesOutput = & $adb @adbArgs devices
$devicesOutput | ForEach-Object { Write-Host "  $_" }

$onlineLines = @($devicesOutput | Where-Object { $_ -match "\s+device$" })
if ($onlineLines.Count -eq 0) {
    throw "No authorized Android device detected in 'device' state. Enable USB Debugging and authorize this PC."
}

Write-Host "[SpatialOS-AI] Setting up adb reverse tcp:$Port -> tcp:$Port..."
& $adb @adbArgs reverse "tcp:$Port" "tcp:$Port"
if ($LASTEXITCODE -ne 0) {
    throw "adb reverse failed with exit code $LASTEXITCODE."
}

Write-Host "[SpatialOS-AI] Active adb reverse mappings:"
& $adb @adbArgs reverse --list

if ($StartScrcpy) {
    $scrcpyCmd = Get-Command scrcpy -ErrorAction SilentlyContinue
    if (-not $scrcpyCmd) {
        throw "scrcpy not found on PATH. Install scrcpy or omit -StartScrcpy."
    }
    $scrcpyArgs = @("--mouse=uhid", "--keyboard=uhid")
    if ($Serial) {
        $scrcpyArgs += @("-s", $Serial)
    }
    Write-Host "[SpatialOS-AI] Launching scrcpy ($($scrcpyArgs -join ' '))..."
    & $scrcpyCmd.Source @scrcpyArgs
}
