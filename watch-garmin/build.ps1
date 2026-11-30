<#
    Builds the RS Ticket Connect IQ watch app into a sideloadable .prg.

    Usage:
        .\build.ps1                # builds for fr965 (Forerunner 965)
        .\build.ps1 -Device fr955  # Forerunner 955
        .\build.ps1 -Device fr965  # Forerunner 965

    Device ids are the Connect IQ ids (fr965, fr955), NOT "forerunnerNNN".

    Prerequisites:
        - Connect IQ SDK installed (SDK Manager). Auto-detected under
          %APPDATA%\Garmin\ConnectIQ\Sdks, or set $env:CIQ_SDK to an SDK folder.
        - openssl on PATH (ships with Git for Windows) to mint the developer key.

    The developer key is generated once on first run and kept OUT of source control
    (see .gitignore). Keep it safe: it is your app's signing identity.
#>
[CmdletBinding()]
param(
    [string]$Device = "fr965"
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $MyInvocation.MyCommand.Path

# 1. Locate monkeyc from the Connect IQ SDK.
if ($env:CIQ_SDK) {
    $monkeyc = Join-Path $env:CIQ_SDK "bin\monkeyc.bat"
} else {
    $sdkRoot = Join-Path $env:APPDATA "Garmin\ConnectIQ\Sdks"
    if (-not (Test-Path $sdkRoot)) {
        throw "Connect IQ SDK not found. Install it via the SDK Manager, or set `$env:CIQ_SDK."
    }
    $latest = Get-ChildItem $sdkRoot -Directory | Sort-Object Name -Descending | Select-Object -First 1
    $monkeyc = Join-Path $latest.FullName "bin\monkeyc.bat"
}
if (-not (Test-Path $monkeyc)) { throw "monkeyc not found at $monkeyc" }
Write-Host "Using SDK: $monkeyc"

# 2. Ensure a developer key exists (private — never commit it).
$key = Join-Path $root "developer_key"
if (-not (Test-Path $key)) {
    Write-Host "Generating a developer key (one-time)..."
    $pem = Join-Path $root "developer_key.pem"
    & openssl genrsa -out $pem 4096
    if ($LASTEXITCODE -ne 0) { throw "openssl genrsa failed. Is openssl on PATH?" }
    & openssl pkcs8 -topk8 -inform PEM -outform DER -in $pem -out $key -nocrypt
    if ($LASTEXITCODE -ne 0) { throw "openssl pkcs8 failed." }
    Remove-Item $pem
}

# 3. Build the .prg.
$bin = Join-Path $root "bin"
New-Item -ItemType Directory -Force $bin | Out-Null
$out = Join-Path $bin "RSTicket-$Device.prg"
Write-Host "Building for $Device -> $out"
& $monkeyc -d $Device -f (Join-Path $root "monkey.jungle") -o $out -y $key --warn
if ($LASTEXITCODE -ne 0) { throw "Build failed." }
Write-Host ""
Write-Host "OK: $out"
Write-Host "Sideload: connect the watch by USB and copy it to GARMIN\APPS\ (see README.md)."
