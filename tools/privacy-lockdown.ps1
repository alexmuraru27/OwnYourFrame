<#
.SYNOPSIS
    Blocks (or restores) camera and microphone access for every app on the frame, using Android app-ops over USB ADB.

.DESCRIPTION
    Android 11 has no system-wide camera/microphone switch and OwnYourFrame cannot block other apps by itself.
    This script sets the CAMERA and RECORD_AUDIO app-ops to "ignore" for every installed package: apps that try to
    record get silence and cannot open a camera. Nothing is uninstalled or disabled, Frameo keeps working, and ADB is
    never touched. App-op settings survive reboots. Apps installed later are not covered: run the script again after
    installing or updating apps.

.PARAMETER Revert
    Restores the default app-op mode (normal permission checks) for every package.

.PARAMETER Adb
    adb to use. Default: adb from PATH (Android SDK platform-tools).

.EXAMPLE
    .\tools\privacy-lockdown.ps1
    .\tools\privacy-lockdown.ps1 -Revert
#>
param
(
    [switch]$Revert,
    [string]$Adb = 'adb'
)

$ErrorActionPreference = 'Stop'
if (-not (Get-Command $Adb -ErrorAction SilentlyContinue))
{
    throw "adb not found. Add Android SDK platform-tools to PATH or pass -Adb <path to adb.exe>."
}

$mode = 'ignore'
$uidMode = 'ignore'
if ($Revert)
{
    $mode = 'default'
    # This firmware does not clear a per-UID mode set to "default"; "allow" (the op's default) clears it.
    $uidMode = 'allow'
}

$state = (& $Adb get-state 2>&1)
if ($state -ne 'device')
{
    throw "No authorized ADB device found (adb get-state: $state)."
}

$ops = @('CAMERA', 'RECORD_AUDIO')
# com.android.shell is ADB's own identity; it is left untouched so the recovery path is never affected.
$packages = & $Adb shell pm list packages | ForEach-Object { $_.Trim() -replace '^package:', '' } | Where-Object { $_ -and $_ -ne 'com.android.shell' }

$commands = foreach ($package in $packages)
{
    foreach ($op in $ops)
    {
        # Apps holding a runtime permission are governed by the per-UID mode, so set both.
        "appops set $package $op $mode 2>/dev/null"
        "appops set --uid $package $op $uidMode 2>/dev/null"
    }
}
# One shell session for all packages; much faster than one adb call per package.
($commands -join "`n") | & $Adb shell sh | Out-Null

Write-Output "Set CAMERA and RECORD_AUDIO to '$mode' for $($packages.Count) packages."

foreach ($check in @('com.android.soundrecorder', 'net.frameo.frame'))
{
    if ($packages -contains $check)
    {
        foreach ($op in $ops)
        {
            $result = (& $Adb shell appops get $check $op 2>&1) -join ' '
            Write-Output "$check $op -> $result"
        }
    }
}
