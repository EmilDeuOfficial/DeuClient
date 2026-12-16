# Richtet den Online-Dienst fuer DeuClient-Cosmetics bei Cloudflare ein (kostenloser Tarif) oder aktualisiert ihn.
# Vorher ein Konto auf https://dash.cloudflare.com/sign-up anlegen. Aufruf:
#   powershell -ExecutionPolicy Bypass -File .\tools\deploy-cosmetics.ps1
# Laedt beim ersten Mal das Werkzeug "wrangler" ueber npm. Die Anmeldung passiert im Browser.
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$service = Join-Path $root 'server\cosmetics'
$name = 'deuclient-cosmetics'
$utf8 = New-Object System.Text.UTF8Encoding($false)

function Invoke-Wrangler {
    & npx.cmd --yes wrangler@4 @args
    if ($LASTEXITCODE -ne 0) { throw "wrangler $($args -join ' ') ist fehlgeschlagen" }
}

function Get-Database {
    $list = ((Invoke-Wrangler d1 list --json) -join "`n") | ConvertFrom-Json
    $list | Where-Object { $_.name -eq $name } | Select-Object -First 1
}

Push-Location $service
try {
    Write-Host '1/5 Anmelden bei Cloudflare (Browser) ...'
    Invoke-Wrangler login

    Write-Host '2/5 Datenbank ...'
    $database = Get-Database
    if (-not $database) {
        Invoke-Wrangler d1 create $name | Out-Host # ueber die Pipeline: keine Rueckfrage, die wrangler.toml selbst zu aendern
        $database = Get-Database
    }
    if (-not $database) { throw 'Die Datenbank wurde nicht gefunden' }
    $toml = Join-Path $service 'wrangler.toml'
    $text = [IO.File]::ReadAllText($toml) -replace 'database_id = "[^"]*"', "database_id = `"$($database.uuid)`""
    [IO.File]::WriteAllText($toml, $text, $utf8)
    Invoke-Wrangler d1 execute $name --remote --file=schema.sql --yes

    Write-Host '3/5 Dienst hochladen ...'
    $output = Join-Path ([IO.Path]::GetTempPath()) "wrangler-$([Guid]::NewGuid()).ndjson"
    $env:WRANGLER_OUTPUT_FILE_PATH = $output
    try { Invoke-Wrangler deploy } finally { Remove-Item Env:\WRANGLER_OUTPUT_FILE_PATH }
    $url = $null
    if (Test-Path $output) {
        foreach ($line in Get-Content $output) {
            $entry = $line | ConvertFrom-Json
            if ($entry.type -eq 'deploy') {
                $url = $entry.targets | Where-Object { $_ -like 'https://*' } | Select-Object -First 1
            }
        }
    }

    Write-Host '4/5 Geheimnis fuer die Anmeldungen ...'
    $secrets = (Invoke-Wrangler secret list) -join "`n"
    if ($secrets -notmatch 'TOKEN_SECRET') {
        $bytes = New-Object byte[] 32
        [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
        $secret = -join ($bytes | ForEach-Object { $_.ToString('x2') })
        $secret | & npx.cmd --yes wrangler@4 secret put TOKEN_SECRET
        if ($LASTEXITCODE -ne 0) { throw 'Das Geheimnis konnte nicht gesetzt werden' }
    }
    if ($secrets -notmatch 'ADMIN_TOKEN') {
        # Zugangswort fuer <Adresse>/admin (Fehlermeldungen ansehen): wird nur jetzt angezeigt, bitte merken
        $bytes = New-Object byte[] 24
        [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
        $adminToken = -join ($bytes | ForEach-Object { $_.ToString('x2') })
        $adminToken | & npx.cmd --yes wrangler@4 secret put ADMIN_TOKEN
        if ($LASTEXITCODE -ne 0) { throw 'Das Zugangswort fuer /admin konnte nicht gesetzt werden' }
        Write-Host "Zugangswort fuer /admin (Fehlermeldungen ansehen), bitte merken: $adminToken" -ForegroundColor Yellow
    }

    Write-Host '5/5 Adresse in die Mod eintragen ...'
    if (-not $url) { $url = Read-Host 'Adresse des Dienstes aus der Ausgabe oben (https://....workers.dev)' }
    $url = "$url".Trim().TrimEnd('/')
    if ($url -notmatch '^https://') { throw "Keine gueltige Adresse: $url" }
    $answer = Invoke-RestMethod -Uri "$url/" -TimeoutSec 30
    if ($answer.service -ne $name) { throw "Unter $url antwortet nicht der DeuClient-Dienst" }
    $config = Join-Path $root 'mod\mc26\src\main\resources\assets\deucore\online.json'
    [IO.File]::WriteAllText($config, "{`n  `"url`": `"$url`"`n}`n", $utf8)
    Write-Host ''
    Write-Host "Fertig: $url"
    Write-Host 'Jetzt DeuCore und den Installer neu bauen: powershell -ExecutionPolicy Bypass -File .\tools\build.ps1'
}
finally {
    Pop-Location
}
