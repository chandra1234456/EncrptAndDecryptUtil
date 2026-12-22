# Creates a release: builds the MSI, writes latest.json (with SHA-256) and optionally publishes to GitHub.
#   .\release.ps1 -Notes "Fixed JSON null display"             -> builds + writes dist\release\*  (nothing uploaded)
#   .\release.ps1 -Notes "..." -Publish                        -> also creates the GitHub release via `gh`
# Version = VERSION in src\update\AppInfo.kt  (bump it before running).
param(
    [string]$Notes = 'Bug fixes and improvements.',
    [string]$Repo  = '',          # e.g. myuser/CryptoTool  (default: taken from the git remote)
    [switch]$Publish
)
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot

& "$PSScriptRoot\build.ps1" -Installer
if ($LASTEXITCODE) { throw 'build failed' }

$m = Select-String -Path src\update\AppInfo.kt -Pattern 'VERSION\s*=\s*"(\d+(\.\d+){0,2})"'
$Version = $m.Matches[0].Groups[1].Value
$msi = Get-Item "dist\installer\CryptoTool-$Version.msi"
if (-not $Repo) {
    $remote = git remote get-url origin
    $Repo = ($remote -replace '^.*github\.com[:/]', '') -replace '\.git$', ''
}
$tag  = "v$Version"
$sha  = (Get-FileHash $msi.FullName -Algorithm SHA256).Hash.ToLower()
$url  = "https://github.com/$Repo/releases/download/$tag/$($msi.Name)"

New-Item -ItemType Directory -Force dist\release | Out-Null
Copy-Item $msi.FullName dist\release\ -Force
$json = [ordered]@{ version = $Version; url = $url; sha256 = $sha; notes = $Notes; size = $msi.Length } | ConvertTo-Json
[System.IO.File]::WriteAllText("$PWD\dist\release\latest.json", $json, (New-Object System.Text.UTF8Encoding($false)))
Write-Host "`nlatest.json:`n$json`n"

if ($Publish) {
    gh release create $tag "dist\release\$($msi.Name)" "dist\release\latest.json" --repo $Repo --title "CryptoTool $Version" --notes $Notes
    if ($LASTEXITCODE) { throw 'gh release create failed' }
    Write-Host "Published https://github.com/$Repo/releases/tag/$tag - existing users will be offered the update on next start."
} else {
    Write-Host "Not published. Upload dist\release\$($msi.Name) and dist\release\latest.json to GitHub release $tag (or rerun with -Publish)."
}
