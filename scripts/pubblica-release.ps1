# Pubblica una release di chatBox. L'APK lo compila GitHub con la chiave di firma di questo PC.
# Uso (PowerShell, nella cartella del progetto):  powershell -ExecutionPolicy Bypass -File .\scripts\pubblica-release.ps1
# Requisiti: GitHub CLI collegata una volta con "gh auth login".
param([string]$Version = "0.4.1")
$ErrorActionPreference = "Stop"
Set-Location (Split-Path $PSScriptRoot -Parent)
$repo = "DomenicoGaudioso/Scrivimi"

if (-not (Get-Command gh -ErrorAction SilentlyContinue)) {
    throw "Installa GitHub CLI con:  winget install GitHub.cli   poi esegui:  gh auth login"
}

Write-Host "1/3 Aggiorno il codice..." -ForegroundColor Cyan
git checkout main
git pull

# La chiave che firma le versioni gia' installate: GitHub la usa per firmare l'APK.
$keystore = "$env:USERPROFILE\.android\debug.keystore"
if (-not (Test-Path $keystore)) { throw "Chiave di firma non trovata in $keystore" }

Write-Host "2/3 Consegno la chiave di firma a GitHub (secret privato del repository)..." -ForegroundColor Cyan
[Convert]::ToBase64String([IO.File]::ReadAllBytes($keystore)) | gh secret set ANDROID_DEBUG_KEYSTORE -R $repo
if ($LASTEXITCODE -ne 0) { throw "Impossibile salvare il secret" }

Write-Host "3/3 Pubblico la release v$Version..." -ForegroundColor Cyan
# Parte come pre-release: diventa la versione corrente solo quando GitHub ha allegato l'APK verificato.
gh release create "v$Version" -R $repo --target main --title "chatBox $Version" --notes-file "docs\releases\v$Version.md" --prerelease
if ($LASTEXITCODE -ne 0) { throw "Creazione release fallita" }

Write-Host "Fatto! Tra 10-20 minuti GitHub allega l'APK e gli installer desktop." -ForegroundColor Green
gh release view "v$Version" -R $repo --web
