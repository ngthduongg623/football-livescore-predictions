param([string]$Origin = 'http://localhost:3000', [switch]$Baseline)
$ErrorActionPreference = 'Stop'
function Get-PublicData([string]$Route) {
    $result = Invoke-RestMethod "$Origin/api/v1/$Route" -TimeoutSec 12 -MaximumRedirection 0
    if ($null -eq $result.data) { throw "Invalid public response: $Route" }
    return $result.data
}
$health = Invoke-RestMethod "$Origin/api/v1/health" -TimeoutSec 12
if ($health.status -ne 'UP' -or $health.mode -ne 'DEMO') { throw 'Expected isolated Demo' }
$leagues = Get-PublicData 'leagues'
$games = Get-PublicData 'matches?date=2026-12-28&tz=Asia%2FHo_Chi_Minh'
if (!$leagues -or $games.Count -ne 5) { throw 'Demo schedule mismatch' }
$game = $games[0]
$null = Get-PublicData "matches/$($game.id)"
$null = Get-PublicData "leagues/$($game.league.id)/standings?seasonId=$($game.seasonId)&stageId=$($game.stageId)"
$player = (Get-PublicData 'search?q=Qu%C3%A2n').items[0]
$null = Get-PublicData "teams/$($player.team.id)?seasonId=$($player.seasonId)"
$null = Get-PublicData "players/$($player.id)?seasonId=$($player.seasonId)&teamId=$($player.team.id)"
$scenario = @(Get-PublicData 'simulations')[0]
$null = Get-PublicData "simulations/$($scenario.scenarioId)/snapshot?version=$($scenario.version)&runId=$([guid]::NewGuid())&elapsedSeconds=0"
Write-Output '10 public routes OK'
if (!$Baseline) {
    foreach ($probe in @('GET favorites','GET matches/1/private','POST leagues')) {
        $method,$route = $probe.Split(' ')
        $status = curl.exe -s -o NUL -w '%{http_code}' -X $method "$Origin/api/v1/$route"
        $expected = if ($route -eq 'favorites') { '401' } else { '403' }
        if ($status -ne $expected) { throw "Expected $expected for $probe, got $status" }
    }
    Write-Output 'Default deny OK'
}
