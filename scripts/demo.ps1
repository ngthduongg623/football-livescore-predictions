param([ValidateSet('up', 'down', 'ps', 'logs', 'push')] [string]$Action = 'up')

$ErrorActionPreference = 'Stop'
$previousVolume = $env:FOOTBALL_DB_VOLUME
Push-Location (Split-Path $PSScriptRoot)
try {
    $env:FOOTBALL_DB_VOLUME = 'football_personal_pg19'
    $compose = @('-p', 'football-personal', '-f', 'compose.yaml')
    if ($Action -ne 'up') { $compose += @('--profile', 'push') }
    switch ($Action) {
        'down' { docker compose @compose down }
        'ps'   { docker compose @compose ps -a }
        'logs' { docker compose @compose logs --tail 80 }
        default { docker compose @compose up -d --build --wait }
    }
    if ($LASTEXITCODE -ne 0) { throw "Demo $Action failed" }
    if ($Action -in 'up', 'push') {
        Write-Output 'http://localhost:3000/?date=2026-12-28'
        Write-Output 'Mailpit http://127.0.0.1:8025'
    }
} finally {
    $env:FOOTBALL_DB_VOLUME = $previousVolume
    Pop-Location
}
