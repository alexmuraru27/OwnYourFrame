<#
.SYNOPSIS
    Installs a built OwnYourFrame APK over USB ADB and makes it the Home app, disables Frameo, blocks
    camera/microphone access for all apps, sets the default web login and turns the web server on.

.DESCRIPTION
    As the Home app, OwnYourFrame opens at every boot and Android starts it again if its process dies. Frameo stays
    installed but disabled; tools\uninstall.ps1 enables it, makes it the Home app again and removes OwnYourFrame.

    The default web login is only applied when the frame has no login yet, so reinstalling never resets a
    password chosen on the frame. Change the default password on the frame after installing.

.PARAMETER Apk
    The APK to install.

.PARAMETER Adb
    adb to use. Default: adb from PATH (Android SDK platform-tools).

.PARAMETER WebUser
    Default web username.

.PARAMETER WebPassword
    Default web password (at least 8 characters).

.EXAMPLE
    .\tools\install.ps1
    .\tools\install.ps1 -Apk .\OwnYourFrame.apk -WebPassword 'my-own-password'
#>
param
(
    [string]$Apk = (Join-Path (Split-Path -Parent $PSScriptRoot) 'app\build\outputs\apk\debug\app-debug.apk'),
    [string]$Adb = 'adb',
    [string]$WebUser = 'home',
    [string]$WebPassword = 'password'
)

$ErrorActionPreference = 'Stop'
$package = 'io.github.alexmuraru27.ownyourframe'
$frameo = 'net.frameo.frame'
if (-not (Get-Command $Adb -ErrorAction SilentlyContinue))
{
    throw "adb not found. Add Android SDK platform-tools to PATH or pass -Adb <path to adb.exe>."
}

if (-not (Test-Path $Apk))
{
    throw "APK not found: $Apk. Build it first (.\gradlew.bat assembleDebug) or pass -Apk."
}

$state = (& $Adb get-state 2>&1)
if ($state -ne 'device')
{
    throw "No authorized ADB device found (adb get-state: $state)."
}

if ($WebPassword.Length -lt 8)
{
    throw 'The web password needs at least 8 characters.'
}

Write-Output 'Installing (Frameo stays installed)...'
$installResult = (& $Adb install -r $Apk 2>&1) -join ' '
Write-Output $installResult
if ($installResult -match 'INSTALL_FAILED_UPDATE_INCOMPATIBLE')
{
    throw 'The frame has OwnYourFrame signed with a different key (built on another PC, or a release build). Run .\tools\uninstall.ps1 first; this deletes the app''s settings and web login, not the photos.'
}
if ($LASTEXITCODE -ne 0)
{
    throw 'Install failed.'
}

Write-Output 'Blocking camera and microphone for all apps...'
& (Join-Path $PSScriptRoot 'privacy-lockdown.ps1') -Adb $Adb

Write-Output 'Granting All files access (needed to read and write photos at the SD-card root)...'
& $Adb shell appops set --uid $package MANAGE_EXTERNAL_STORAGE allow

Write-Output 'Granting "Modify system settings" (needed for the brightness setting)...'
& $Adb shell appops set $package WRITE_SETTINGS allow

Write-Output 'Granting "Display over other apps" (lets the Home slideshow return to the front after a restart)...'
& $Adb shell appops set $package SYSTEM_ALERT_WINDOW allow

Write-Output 'Granting "Install unknown apps" (lets tools\update.ps1 update OwnYourFrame over Wi-Fi; it installs nothing else)...'
& $Adb shell appops set $package REQUEST_INSTALL_PACKAGES allow

Write-Output 'Granting the sleep-mode permission (device admin: only used to turn the screen off at the sleep time)...'
$adminResult = (& $Adb shell dpm set-active-admin --user 0 "$package/.display.SleepAdminReceiver" 2>&1) -join ' '
if ($adminResult -notmatch 'Success')
{
    Write-Warning "Could not grant the sleep-mode permission ($adminResult). The frame asks for it when sleep mode is turned on."
}

Write-Output 'Setting the default web login (an existing login is kept) and turning the web server on...'
$quotedUser = "'" + $WebUser.Replace("'", "'\''") + "'"
$quotedPassword = "'" + $WebPassword.Replace("'", "'\''") + "'"
$since = (& $Adb shell "date '+%m-%d %H:%M:%S.000'").Trim()
& $Adb shell "am broadcast -n $package/.web.ProvisionReceiver --es username $quotedUser --es password $quotedPassword" | Out-Null
# The app may still be starting after the update; wait up to 15 s for its answer in the log.
$result = ''
for ($attempt = 0; $attempt -lt 15 -and $result -notmatch 'web login|Web login'; $attempt++)
{
    Start-Sleep -Seconds 1
    $result = (& $Adb shell "logcat -d -T '$since' -s OwnYourFrame:I 2>/dev/null | grep -i 'web login' | tail -n 1") -join ' '
}

Write-Output 'Making OwnYourFrame the Home app (opens at boot, restarts if it stops)...'
$homeResult = (& $Adb shell cmd package set-home-activity "$package/.slideshow.SlideshowActivity") -join ' '
if ($homeResult -notmatch 'Success')
{
    throw "Could not make OwnYourFrame the Home app: $homeResult"
}
& $Adb shell am start -a android.intent.action.MAIN -c android.intent.category.HOME | Out-Null

$frameoInstalled = (& $Adb shell pm list packages -e $frameo) -join ' '
if ($frameoInstalled -match "package:$frameo")
{
    Write-Output 'Disabling Frameo (it stays installed; tools\uninstall.ps1 enables it again)...'
    $networksBefore = (& $Adb shell cmd wifi list-networks) -join "`n"
    $disableResult = (& $Adb shell pm disable-user --user 0 $frameo) -join ' '
    if ($disableResult -notmatch 'disabled')
    {
        Write-Warning "Could not disable Frameo: $disableResult"
    }
    # Android deletes the Wi-Fi networks an app saved when that app is disabled, and Frameo saves the network
    # entered during its setup.
    Start-Sleep -Seconds 2
    $networksAfter = (& $Adb shell cmd wifi list-networks) -join "`n"
    if ($networksAfter -ne $networksBefore)
    {
        Write-Warning ('Disabling Frameo removed the Wi-Fi network it had saved. Reconnect on the frame: tap the ' +
            'slideshow, Settings, Wi-Fi, Wi-Fi settings. Networks saved there are kept.')
    }
    # Frameo's settings are where USB debugging was switched on; make sure it is still on.
    if ((& $Adb shell settings get global adb_enabled).Trim() -ne '1')
    {
        Write-Warning 'USB debugging reports as off. Check Developer options on the frame before unplugging.'
    }
}

if ($result -match 'already set')
{
    Write-Output 'The existing web login was kept. Change it in OwnYourFrame settings on the frame.'
}
elseif ($result -match 'Default web login set')
{
    Write-Output ''
    Write-Output "Web login  user: $WebUser   password: $WebPassword"
    Write-Output 'Change the password in OwnYourFrame settings on the frame.'
}
else
{
    Write-Warning "Could not confirm the web login ($result). Set it in OwnYourFrame settings on the frame."
}
