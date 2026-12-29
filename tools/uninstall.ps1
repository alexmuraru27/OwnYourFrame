<#
.SYNOPSIS
    Enables Frameo, makes it the Home app again and uninstalls OwnYourFrame over USB ADB.

.DESCRIPTION
    Stops before uninstalling if Frameo's Home screen cannot be found (Frameo removed), so the frame is never left
    without a Home app. Sleep mode's device-admin permission is removed first, because Android refuses to uninstall
    an active device admin. The camera/microphone block stays; tools\privacy-lockdown.ps1 -Revert lifts it.

.PARAMETER Adb
    adb to use. Default: adb from PATH (Android SDK platform-tools).

.EXAMPLE
    .\tools\uninstall.ps1
#>
param
(
    [string]$Adb = 'adb'
)

$ErrorActionPreference = 'Stop'
$package = 'io.github.alexmuraru27.ownyourframe'
if (-not (Get-Command $Adb -ErrorAction SilentlyContinue))
{
    throw "adb not found. Add Android SDK platform-tools to PATH or pass -Adb <path to adb.exe>."
}

$state = (& $Adb get-state 2>&1)
if ($state -ne 'device')
{
    throw "No authorized ADB device found (adb get-state: $state)."
}

Write-Output 'Enabling Frameo and making it the Home app again...'
& $Adb shell pm enable net.frameo.frame 2>&1 | Out-Null
$homes = & $Adb shell cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME
$frameoHome = $homes | ForEach-Object { $_.Trim() } | Where-Object { $_ -like 'net.frameo.frame/*' } | Select-Object -First 1
if (-not $frameoHome)
{
    throw "Frameo's Home screen was not found (is Frameo installed?). OwnYourFrame was left installed so the frame keeps a Home app."
}
$homeResult = (& $Adb shell cmd package set-home-activity $frameoHome) -join ' '
if ($homeResult -notmatch 'Success')
{
    throw "Could not make Frameo the Home app: $homeResult"
}

Write-Output 'Turning sleep mode off and removing its device-admin permission...'
& $Adb shell am broadcast -n "$package/.display.PrepareUninstallReceiver" | Out-Null
Start-Sleep -Seconds 1

Write-Output 'Uninstalling OwnYourFrame...'
& $Adb uninstall $package
if ($LASTEXITCODE -ne 0)
{
    throw 'Uninstall failed.'
}

& $Adb shell am start -a android.intent.action.MAIN -c android.intent.category.HOME | Out-Null
Write-Output 'Done: Frameo is the Home app. Camera and microphone stay blocked; run .\tools\privacy-lockdown.ps1 -Revert to allow them.'
