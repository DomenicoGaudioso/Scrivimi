# Pubblica una release di chatBox dal tuo PC, con l'APK firmato dalla tua chiave.
# Uso (PowerShell, nella cartella del progetto):  .\scripts\pubblica-release.ps1
# Requisiti: GitHub CLI installata e collegata una volta con "gh auth login".
param([string]$Version = "0.4.0")
$ErrorActionPreference = "Stop"
Set-Location (Split-Path $PSScriptRoot -Parent)

if (-not (Get-Command gh -ErrorAction SilentlyContinue)) {
    throw "Installa GitHub CLI con:  winget install GitHub.cli   poi esegui:  gh auth login"
}

Write-Host "1/3 Aggiorno il codice..." -ForegroundColor Cyan
git checkout main
git pull

# La chiave di firma e' quella del PC: la stessa usata per le versioni precedenti.
if (-not (Test-Path "$env:USERPROFILE\.android\debug.keystore")) {
    throw "Chiave di firma non trovata in $env:USERPROFILE\.android\debug.keystore: l'APK non aggiornerebbe quello installato."
}

# SDK Android e Java di Android Studio, se non gia' configurati.
if (-not (Test-Path "local.properties")) {
    $sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { "$env:LOCALAPPDATA\Android\Sdk" }
    if (-not (Test-Path $sdk)) { throw "SDK Android non trovato: installa Android Studio." }
    "sdk.dir=$($sdk -replace '\\','/')" | Set-Content -Encoding ascii "local.properties"
}
if (-not $env:JAVA_HOME) {
    $jbr = @("$env:ProgramFiles\Android\Android Studio\jbr", "$env:LOCALAPPDATA\Programs\Android Studio\jbr") |
        Where-Object { Test-Path $_ } | Select-Object -First 1
    if ($jbr) { $env:JAVA_HOME = $jbr }
}

Write-Host "2/3 Compilo l'APK Android $Version con la tua chiave..." -ForegroundColor Cyan
.\gradlew.bat :apps:android:assembleDebug
if ($LASTEXITCODE -ne 0) { throw "Compilazione APK fallita" }
$apk = Join-Path $env:TEMP "Scrivimi.apk"
Copy-Item "apps\android\build\outputs\apk\debug\android-debug.apk" $apk -Force

Write-Host "3/3 Pubblico la release v$Version su GitHub..." -ForegroundColor Cyan
gh release create "v$Version" $apk --target main --title "chatBox $Version" --notes-file "docs\releases\v$Version.md" --latest
if ($LASTEXITCODE -ne 0) { throw "Creazione release fallita" }

Write-Host "Fatto! Gli installer desktop verranno allegati automaticamente in 15-20 minuti." -ForegroundColor Green
gh release view "v$Version" --web
