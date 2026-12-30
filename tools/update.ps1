<#
.SYNOPSIS
    Sends a new OwnYourFrame APK to the frame over Wi-Fi. Someone at the frame taps Install to finish.

.DESCRIPTION
    Signs in to the frame with the web username and password and uploads the APK with its SHA-256 checksum. The
    frame installs nothing unless the file it stored has the same checksum. It only accepts OwnYourFrame signed with
    the same key as the installed app (an APK built on the PC that installed it) and never an older version.
    Settings, photos and permissions are kept. tools\install.ps1 must have been run once over USB.

.PARAMETER Frame
    The frame's address, as shown in Settings > Manage photos, e.g. 192.168.1.50 or http://192.168.1.50:8080.

.PARAMETER Apk
    The APK to send.

.PARAMETER User
    Web username.

.PARAMETER Password
    Web password. Asked for when not given.

.EXAMPLE
    .\tools\update.ps1 -Frame 192.168.1.50
#>
param
(
    [Parameter(Mandatory = $true)]
    [string]$Frame,
    [string]$Apk = (Join-Path (Split-Path -Parent $PSScriptRoot) 'app\build\outputs\apk\debug\app-debug.apk'),
    [string]$User = 'home',
    [securestring]$Password
)

$ErrorActionPreference = 'Stop'

if (-not (Test-Path $Apk))
{
    throw "APK not found: $Apk. Build it first (.\gradlew.bat assembleDebug) or pass -Apk."
}

$base = $Frame.TrimEnd('/')
if ($base -notmatch '^https?://')
{
    $base = "http://$base"
}
if ($base -notmatch ':\d+$')
{
    $base = "${base}:8080"
}
if (-not $Password)
{
    $Password = Read-Host "Web password for '$User'" -AsSecureString
}
$plainPassword = [System.Net.NetworkCredential]::new('', $Password).Password

# The frame answers errors with a plain-text reason; show that instead of PowerShell's generic message.
function Get-Reason($errorRecord)
{
    if ($errorRecord.ErrorDetails -and $errorRecord.ErrorDetails.Message)
    {
        return $errorRecord.ErrorDetails.Message
    }
    return $errorRecord.Exception.Message
}

Write-Output "Signing in to $base..."
try
{
    $login = Invoke-WebRequest -Uri "$base/login" -Method Post -Body @{ username = $User; password = $plainPassword } `
        -SessionVariable session -UseBasicParsing
}
catch
{
    $status = 0
    if ($_.Exception.Response)
    {
        $status = [int]$_.Exception.Response.StatusCode
    }
    if ($status -eq 401)
    {
        throw 'Could not sign in to the frame: wrong username or password.'
    }
    if ($status -eq 429)
    {
        throw 'Too many failed sign-ins. Wait a few minutes and try again.'
    }
    throw "Could not reach the frame at $base. Check the address shown in Settings > Manage photos. ($($_.Exception.Message))"
}
if ($login.Content -notmatch '<meta name="csrf" content="([^"]+)"')
{
    throw 'Could not sign in to the frame: wrong username or password.'
}
$csrf = $Matches[1]

Write-Output "Sending $([math]::Round((Get-Item $Apk).Length / 1MB, 1)) MB..."
# The frame hashes the file it stored and installs nothing unless this checksum matches.
$checksum = (Get-FileHash -Algorithm SHA256 -LiteralPath $Apk).Hash
try
{
    $result = Invoke-WebRequest -Uri "$base/update" -Method Post -InFile $Apk -ContentType 'application/vnd.android.package-archive' `
        -Headers @{ 'X-CSRF-Token' = $csrf; 'X-Content-SHA256' = $checksum } -WebSession $session -UseBasicParsing
}
catch
{
    throw "The frame refused the update: $(Get-Reason $_)"
}
Write-Output $result.Content
