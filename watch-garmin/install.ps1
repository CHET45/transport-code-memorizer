<#
    Copies the built RS Ticket .prg onto a Garmin watch that is mounted as a USB drive
    (Mass Storage mode, i.e. it has a drive letter like E:\ with a GARMIN folder).

    Many modern Forerunners (955 / 965) instead mount as an MTP device — they show up under
    "This PC" as "Forerunner 965 / Internal Storage" with NO drive letter. MTP can't be written
    from a plain script, so in that case use File Explorer: drag the .prg into GARMIN\APPS
    (see README.md, section 2.3, Способ A).

    Usage:
        .\install.ps1 -Device fr965
        .\install.ps1 -Device fr955
#>
[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)]
    [ValidateSet("fr965", "fr955")]
    [string]$Device
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$prg = Join-Path $root "bin\RSTicket-$Device.prg"
if (-not (Test-Path $prg)) {
    throw "Not built yet: $prg  — run  .\build.ps1 -Device $Device"
}

# Look for a ready drive whose root contains \GARMIN\APPS.
$target = $null
foreach ($d in [System.IO.DriveInfo]::GetDrives()) {
    if (-not $d.IsReady) { continue }
    $apps = Join-Path $d.RootDirectory.FullName "GARMIN\APPS"
    if (Test-Path $apps) { $target = $apps; break }
}

if ($null -eq $target) {
    Write-Warning "No Garmin drive with \GARMIN\APPS found."
    Write-Host ""
    Write-Host "If the watch shows under 'This PC' as an MTP device (no drive letter),"
    Write-Host "copy this file into GARMIN\APPS with File Explorer instead:"
    Write-Host "  $prg"
    exit 1
}

Copy-Item $prg $target -Force
Write-Host "Copied -> $target"
Write-Host "Safely eject the watch, then open START -> apps list -> RS Ticket."
