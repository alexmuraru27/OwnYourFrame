<#
.SYNOPSIS
    Installs a built OwnFrame APK alongside Frameo over USB ADB, blocks camera/microphone access for all apps,
    sets a default web login and opens OwnFrame.

.DESCRIPTION
    The default web login is only applied when the frame has no login yet, so reinstalling never resets a
    password chosen on the frame. Without -WebPassword a random password is generated and printed once.

.PARAMETER Apk
    The APK to install.

.PARAMETER Adb
    Path to adb.exe.

.PARAMETER WebUser
    Default web username.

.PARAMETER WebPassword
    Default web password (at least 8 characters). Generated when omitted.

.EXAMPLE
    .\tools\install.ps1
    .\tools\install.ps1 -Apk .\OwnFrame.apk -WebPassword 'my-own-password'
#>
param
(
    [string]$Apk = (Join-Path (Split-Path -Parent $PSScriptRoot) 'app\build\outputs\apk\debug\app-debug.apk'),
    [string]$Adb = 'D:\platform-tools\adb.exe',
    [string]$WebUser = 'ownframe',
    [string]$WebPassword
)

$ErrorActionPreference = 'Stop'
$package = 'io.github.alexmuraru27.ownframe'

if (-not (Test-Path $Apk))
{
    throw "APK not found: $Apk. Build it first (.\gradlew.bat assembleDebug) or pass -Apk."
}

$state = (& $Adb get-state 2>&1)
if ($state -ne 'device')
{
    throw "No authorized ADB device found (adb get-state: $state)."
}

$generatedPassword = $false
if (-not $WebPassword)
{
    # No look-alike characters, so the password is easy to type on a phone.
    $alphabet = 'abcdefghjkmnpqrstuvwxyzABCDEFGHJKMNPQRSTUVWXYZ23456789'
    $bytes = [System.Security.Cryptography.RandomNumberGenerator]::GetBytes(12)
    $WebPassword = -join ($bytes | ForEach-Object { $alphabet[$_ % $alphabet.Length] })
    $generatedPassword = $true
}
if ($WebPassword.Length -lt 8)
{
    throw 'The web password needs at least 8 characters.'
}

Write-Output 'Installing (Frameo stays installed and enabled)...'
& $Adb install -r $Apk
if ($LASTEXITCODE -ne 0)
{
    throw 'Install failed.'
}

Write-Output 'Blocking camera and microphone for all apps...'
& (Join-Path $PSScriptRoot 'privacy-lockdown.ps1') -Adb $Adb

Write-Output 'Granting All files access (needed to read and write photos at the SD-card root)...'
& $Adb shell appops set --uid $package MANAGE_EXTERNAL_STORAGE allow

Write-Output 'Setting the default web login (an existing login is kept)...'
$quotedUser = "'" + $WebUser.Replace("'", "'\''") + "'"
$quotedPassword = "'" + $WebPassword.Replace("'", "'\''") + "'"
$since = (& $Adb shell "date '+%m-%d %H:%M:%S.000'").Trim()
& $Adb shell "am broadcast -n $package/.web.ProvisionReceiver --es username $quotedUser --es password $quotedPassword" | Out-Null
Start-Sleep -Seconds 3
$result = (& $Adb shell "logcat -d -T '$since' -s OwnFrame:I 2>/dev/null | tail -n 1") -join ' '

Write-Output 'Opening OwnFrame...'
& $Adb shell am start -n "$package/.slideshow.SlideshowActivity" | Out-Null

if ($result -match 'already set')
{
    Write-Output 'The existing web login was kept. Change it in OwnFrame settings on the frame.'
}
elseif ($result -match 'Default web login set')
{
    Write-Output ''
    Write-Output "Web login  user: $WebUser"
    if ($generatedPassword)
    {
        Write-Output "           password: $WebPassword   (generated; note it down or change it on the frame)"
    }
    else
    {
        Write-Output '           password: the one passed with -WebPassword'
    }
}
else
{
    Write-Warning "Could not confirm the web login ($result). Set it in OwnFrame settings on the frame."
}
