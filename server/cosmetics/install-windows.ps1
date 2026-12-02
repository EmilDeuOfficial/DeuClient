# Richtet den DeuClient-Online-Dienst auf einem Windows-Server ein, auf dem Apache schon HTTPS anbietet.
# Auf dem Server in einer PowerShell "Als Administrator" starten (die Dateien liegen im selben Ordner):
#   powershell -ExecutionPolicy Bypass -File .\install-windows.ps1 -Domain example.com
# Der Dienst ist danach unter https://<Domain>/deuclient/ erreichbar. Mehrfach ausfuehren ist unbedenklich
# (so wird er auch nach einem Update der Dateien neu gestartet).
param(
    [Parameter(Mandatory = $true)] [string] $Domain,
    [string] $ApacheDir = 'C:\Apache24',
    [int] $Port = 8787
)
$ErrorActionPreference = 'Stop'
$task = 'DeuClient-Cosmetics'
$dir = $PSScriptRoot

$admin = ([Security.Principal.WindowsPrincipal][Security.Principal.WindowsIdentity]::GetCurrent()).IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)
if (-not $admin) { throw 'Bitte in einer PowerShell "Als Administrator ausfuehren" starten.' }
$node = (Get-Command node.exe -ErrorAction SilentlyContinue).Source
if (-not $node) { $node = Join-Path $env:ProgramFiles 'nodejs\node.exe' }
if (-not (Test-Path $node)) { throw 'Node.js wurde nicht gefunden.' }
$httpd = Join-Path $ApacheDir 'bin\httpd.exe'
$vhosts = Join-Path $ApacheDir 'conf\extra\httpd-vhosts.conf'
if (-not (Test-Path $httpd) -or -not (Test-Path $vhosts)) { throw "Apache wurde in $ApacheDir nicht gefunden." }

Write-Host '1/3 Dienst mit Autostart (Aufgabenplanung, Konto "Lokaler Dienst") ...'
$data = Join-Path $dir 'data'
New-Item -ItemType Directory -Force $data | Out-Null
# an Datenbank und Geheimnis duerfen nur Administratoren, System und der Dienst
& icacls.exe $data /inheritance:r /grant '*S-1-5-32-544:(OI)(CI)F' '*S-1-5-18:(OI)(CI)F' '*S-1-5-19:(OI)(CI)M' | Out-Null
if ($LASTEXITCODE -ne 0) { throw "Rechte fuer $data konnten nicht gesetzt werden" }
if (Get-ScheduledTask -TaskName $task -ErrorAction SilentlyContinue) {
    Stop-ScheduledTask -TaskName $task
    Start-Sleep -Seconds 2 # der Port muss frei sein
}
$action = New-ScheduledTaskAction -Execute $node -Argument "server.mjs $Port" -WorkingDirectory $dir
$trigger = New-ScheduledTaskTrigger -AtStartup
$principal = New-ScheduledTaskPrincipal -UserId 'S-1-5-19' -LogonType ServiceAccount
$settings = New-ScheduledTaskSettingsSet -ExecutionTimeLimit ([TimeSpan]::Zero) -RestartCount 999 -RestartInterval (New-TimeSpan -Minutes 1) `
    -StartWhenAvailable -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries
Register-ScheduledTask -TaskName $task -Action $action -Trigger $trigger -Principal $principal -Settings $settings -Force | Out-Null
Start-ScheduledTask -TaskName $task

$running = $false
foreach ($attempt in 1..15) {
    Start-Sleep -Seconds 1
    try { $running = (Invoke-RestMethod -Uri "http://127.0.0.1:$Port/" -TimeoutSec 3).service -eq 'deuclient-cosmetics' } catch { }
    if ($running) { break }
}
if (-not $running) { throw "Der Dienst antwortet nicht auf Port $Port. Protokoll: $data\server.log" }

Write-Host "2/3 Apache: /deuclient/ auf https://$Domain weiterleiten ..."
$latin = [Text.Encoding]::GetEncoding(28591) # liest und schreibt jedes Byte unveraendert
$old = [IO.File]::ReadAllText($vhosts, $latin)
if ($old.Contains('/deuclient/')) {
    Write-Host '    schon eingetragen'
} else {
    $pattern = "(?m)^[ \t]*<VirtualHost[^>\r\n]*:443>[ \t]*\r?\n[ \t]*ServerName[ \t]+$([regex]::Escape($Domain))[ \t]*(?<end>\r?\n)"
    $match = [regex]::Match($old, $pattern)
    if (-not $match.Success) { throw "In $vhosts gibt es keinen HTTPS-Block (Port 443) mit ServerName $Domain." }
    & $httpd -t
    if ($LASTEXITCODE -ne 0) { throw 'Die Apache-Konfiguration hat schon vorher Fehler; es wurde nichts geaendert.' }
    $end = $match.Groups['end'].Value
    $lines = '    # DeuClient Online-Dienst',
    "    ProxyPass        `"/deuclient/`" `"http://127.0.0.1:$Port/`"",
    "    ProxyPassReverse `"/deuclient/`" `"http://127.0.0.1:$Port/`""
    $new = $old.Insert($match.Index + $match.Length, ($lines -join $end) + $end)
    $backup = "$vhosts.vor-deuclient"
    Copy-Item -LiteralPath $vhosts -Destination $backup -Force
    [IO.File]::WriteAllText($vhosts, $new, $latin)
    & $httpd -t
    if ($LASTEXITCODE -ne 0) {
        Copy-Item -LiteralPath $backup -Destination $vhosts -Force
        throw 'Apache lehnt die neue Konfiguration ab; die alte wurde wiederhergestellt.'
    }
    Write-Host "    Sicherung: $backup"
}

Write-Host '3/3 Apache neu laden ...'
$apache = Get-CimInstance Win32_Service | Where-Object { $_.PathName -like "*$httpd*" -or $_.PathName -like "*$($httpd.Replace('\', '/'))*" } | Select-Object -First 1
if ($apache) {
    & $httpd -k restart -n $apache.Name
    if ($LASTEXITCODE -ne 0) { Restart-Service -Name $apache.Name }
    Start-Sleep -Seconds 4
} else {
    Write-Host '    Apache laeuft nicht als Windows-Dienst: bitte selbst neu starten, dann ist alles fertig.'
}

try {
    $answer = Invoke-RestMethod -Uri "https://$Domain/deuclient/" -TimeoutSec 15
    if ($answer.service -ne 'deuclient-cosmetics') { throw 'unerwartete Antwort' }
    Write-Host ''
    Write-Host "Fertig: https://$Domain/deuclient"
} catch {
    Write-Host ''
    Write-Host "Der Dienst laeuft. Von diesem Rechner aus war https://$Domain/deuclient/ nicht pruefbar ($($_.Exception.Message))."
    Write-Host 'Bitte von einem anderen Geraet im Browser oeffnen.'
}
