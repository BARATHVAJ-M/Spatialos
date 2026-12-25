[CmdletBinding()]
param(
    [ValidateSet("Session", "Disable", "Restore")]
    [string]$Mode = "Session",
    [string]$Serial = "",
    [string]$AdbPath = "",
    [string]$IrqNodePath = ""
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

function Find-FtsIrqNode {
    param(
        [string]$Adb,
        [string[]]$BaseArgs,
        [string]$OverridePath
    )

    if ($OverridePath) {
        return $OverridePath
    }

    $candidates = @(
        "/proc/fts_irq",
        "/sys/touchscreen/fts_irq",
        "/sys/devices/platform/11007000.i2c/i2c-0/0-0038/fts_irq"
    )
    foreach ($candidate in $candidates) {
        $exists = (& $Adb @BaseArgs shell "test -e $candidate && echo OK" 2>$null | Out-String).Trim()
        if ($exists -eq "OK") {
            return $candidate
        }
    }

    $discovered = (& $Adb @BaseArgs shell "find /proc /sys -name 'fts_irq' 2>/dev/null | head -n 1" | Out-String).Trim()
    if ($discovered) {
        return $discovered
    }

    throw "Could not locate Redmi 9 fts_irq node on device. Pass -IrqNodePath explicitly if located elsewhere."
}

function Set-FtsIrq {
    param(
        [string]$Adb,
        [string[]]$BaseArgs,
        [string]$NodePath,
        [ValidateSet("0", "1")]
        [string]$Value
    )

    & $Adb @BaseArgs shell "su -c 'echo $Value > $NodePath' || echo $Value > $NodePath"
    if ($LASTEXITCODE -ne 0) {
        throw "Failed to set $NodePath to $Value (exit code $LASTEXITCODE)."
    }
}

$adb = Resolve-AdbExecutable -PreferredPath $AdbPath
$adbArgs = @()
if ($Serial) {
    $adbArgs += @("-s", $Serial)
}

$node = Find-FtsIrqNode -Adb $adb -BaseArgs $adbArgs -OverridePath $IrqNodePath
Write-Host "[SpatialOS-AI] Using touch IRQ node: $node"

if ($Mode -eq "Disable") {
    Set-FtsIrq -Adb $adb -BaseArgs $adbArgs -NodePath $node -Value "0"
    Write-Host "[SpatialOS-AI] Touch IRQ disabled (fts_irq -> 0)."
    exit 0
}

if ($Mode -eq "Restore") {
    Set-FtsIrq -Adb $adb -BaseArgs $adbArgs -NodePath $node -Value "1"
    Write-Host "[SpatialOS-AI] Touch IRQ restored (fts_irq -> 1)."
    exit 0
}

# Session-only toggle: disable touch IRQ for the active session and always restore on exit.
try {
    Set-FtsIrq -Adb $adb -BaseArgs $adbArgs -NodePath $node -Value "0"
    Write-Host "[SpatialOS-AI] Session active: Redmi 9 touch IRQ disabled (fts_irq -> 0)."
    Write-Host "[SpatialOS-AI] Press Enter to end session and restore touch IRQ..."
    [void](Read-Host)
}
finally {
    try {
        Set-FtsIrq -Adb $adb -BaseArgs $adbArgs -NodePath $node -Value "1"
        Write-Host "[SpatialOS-AI] Session ended: touch IRQ restored (fts_irq -> 1)."
    }
    catch {
        Write-Warning "Failed to restore $node to 1 automatically: $_"
    }
}
