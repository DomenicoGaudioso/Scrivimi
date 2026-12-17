# Cerca la chiave di firma che ha firmato chatBox 0.2.0 (impronta SHA-256 3707f19...).
# Uso:  powershell -ExecutionPolicy Bypass -File .\scripts\trova-chiave.ps1
#       powershell -ExecutionPolicy Bypass -File .\scripts\trova-chiave.ps1 -Prova "D:\percorso\debug.keystore"
#         (-Prova manda quella chiave a GitHub, che la verifica e, se e' giusta, pubblica l'APK)
param([string]$Prova, [string]$Tag = "v0.4.1")
$ErrorActionPreference = "Continue"
$expected = "3707f1916f81d004651f4ea5f967c68178535ab27ce77c0eee500d1dc87a75ce"
$repo = "DomenicoGaudioso/Scrivimi"

if ($Prova) {
    if (-not (Test-Path $Prova)) { throw "File non trovato: $Prova" }
    [Convert]::ToBase64String([IO.File]::ReadAllBytes($Prova)) | gh secret set ANDROID_DEBUG_KEYSTORE -R $repo
    gh release view $Tag -R $repo *> $null
    if ($LASTEXITCODE -eq 0) {
        gh workflow run android-release.yml -R $repo -f tag=$Tag
    } else {
        $notes = Join-Path (Split-Path $PSScriptRoot -Parent) "docs\releases\$Tag.md"
        gh release create $Tag -R $repo --target main --title "chatBox $($Tag.TrimStart('v'))" --notes-file $notes --prerelease
    }
    Write-Host "Chiave inviata: tra circa 10 minuti GitHub dice se e' quella giusta (e in quel caso pubblica l'APK)." -ForegroundColor Green
    return
}

# keytool (Java) serve per leggere l'impronta: lo cerco in Android Studio, Java e nel PATH.
$keytool = @(
    (Get-Command keytool -ErrorAction SilentlyContinue).Source
    Get-ChildItem "$env:ProgramFiles\Android", "$env:ProgramFiles\Java", "$env:ProgramFiles\Eclipse Adoptium",
        "$env:ProgramFiles\Microsoft", "$env:LOCALAPPDATA\Programs", "$env:USERPROFILE\.jdks" `
        -Recurse -Filter keytool.exe -ErrorAction SilentlyContinue | Select-Object -ExpandProperty FullName
) | Where-Object { $_ } | Select-Object -First 1

Write-Host "Cerco chiavi (*.keystore, *.jks) su tutti i dischi, puo' volerci qualche minuto..." -ForegroundColor Cyan
$roots = (Get-PSDrive -PSProvider FileSystem | Where-Object { $_.Free -ne $null }).Root
$wsl = Get-ChildItem "\\wsl$" -ErrorAction SilentlyContinue | ForEach-Object { $_.FullName }
$found = foreach ($r in @($roots) + @($wsl)) {
    Get-ChildItem $r -Recurse -Force -Include *.keystore, *.jks -ErrorAction SilentlyContinue
}
$found = $found | Sort-Object FullName -Unique
if (-not $found) { Write-Host "Nessuna chiave trovata su questo computer." -ForegroundColor Yellow; return }

foreach ($f in $found) {
    $match = "?"
    if ($keytool) {
        foreach ($pw in "android", "") {
            $out = & $keytool -list -v -keystore $f.FullName -storepass $pw 2>$null | Out-String
            if ($out -match "SHA256:\s*([0-9A-F:]+)") {
                $fp = ($Matches[1] -replace ":", "").ToLower()
                $match = if ($fp -eq $expected) { "SI' <== QUESTA E' LA CHIAVE GIUSTA" } else { "no" }
                break
            }
        }
    }
    "{0}  [{1:yyyy-MM-dd}]  giusta: {2}" -f $f.FullName, $f.LastWriteTime, $match
}
if (-not $keytool) {
    Write-Host "`nJava non trovato: non posso leggere le impronte qui." -ForegroundColor Yellow
    Write-Host "Prova le chiavi una alla volta con:  .\scripts\trova-chiave.ps1 -Prova ""<percorso>""" -ForegroundColor Yellow
}
