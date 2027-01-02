$ErrorActionPreference='Stop'
. "$PSScriptRoot/assert-highlightly-coverage.ps1"
$config = Get-Content "$PSScriptRoot/../backend/src/main/resources/highlightly/seasons.json" -Raw -Encoding UTF8 | ConvertFrom-Json
$id = [guid]::NewGuid().ToString()
$now = [DateTimeOffset]::UtcNow.AddSeconds(-1)
$rows = foreach ($league in $config) {
    foreach ($period in 'current','previous') {
        $teams = if ($league.leagueId -in 67162,52695) { 18 } else { 20 }
        $participants = if ($league.leagueId -eq 67162) { 19 } else { $teams }
        $proof = @{
            schedule=@{id=1;match_id=91;home_id=11;away_id=12;home_goals=0;away_goals=0;kickoff_at=$now.ToString('o')}
            standings=@{id=1;teams=$teams}
            details=@{id=1;matchId=91;home_shots=5;home_target=1;away_shots=0;away_target=0}
            player=@{player_id=1;team_id=11;appearances=1;goals=0}
            roster=@{teams=$participants;registrations=400;requiredTeamIds=1..$participants;registeredTeamIds=1..$participants}
        }
        $checks = @{}
        foreach ($name in 'schedule','standings','details','player','roster') {
            $checks[$name]=@{status='PASS';fetchedAt=$now.ToString('o');expiresAt=$now.AddHours(1).ToString('o');evidence=$proof[$name]}
        }
        @{leagueId=$league.leagueId;league=$league.name;season=$league.$period;period=$period;checks=$checks;checkedAt=$now.ToString('o')}
    }
}
$good = @{provider='highlightly';passed=$true;runId=$id;batchId=[guid]::NewGuid().ToString();checkedAt=$now.ToString('o');rows=$rows} | ConvertTo-Json -Depth 10
$path=Join-Path $PSScriptRoot "../backend/target/test-coverage-$id.json"
foreach ($case in 'pass','partial','wrongMatch','missingTarget','missingTotal','old','id','duplicate','missing','expired','exit','future','ttl','period','failed','shots','rosterCount','wrongTeam','blank') {
    $r=$good | ConvertFrom-Json
    $code=0
    switch ($case) {
        { $_ -in 'partial','wrongMatch' } {
            $r.rows[0].checks.details.evidence.home_shots=$null
            $r.rows[0].checks.roster.evidence=[pscustomobject]@{mode='MATCH';matchId=91;teams=2;registrations=22;requiredTeamIds=@(11,12);registeredTeamIds=@(11,12)}
            if ($case -eq 'wrongMatch') { $r.rows[0].checks.roster.evidence.matchId=92 }
        }
        missingTarget {$r.rows[0].checks.details.evidence.home_target=$null}
        missingTotal {$r.rows[0].checks.details.evidence.PSObject.Properties.Remove('home_shots')}
        old {$r.checkedAt=$now.AddMinutes(-16).ToString('o')}
        id {$r.runId=[guid]::NewGuid().ToString()}
        duplicate {$r.rows[1]=$r.rows[0]}
        missing {$r.rows[0].checks.roster=$null}
        expired {$r.rows[9].checks.details.expiresAt=$now.ToString('o')}
        exit {$code=1}
        future {$r.rows[1].checks.player.fetchedAt=$now.AddMinutes(2).ToString('o')}
        ttl {$r.rows[0].checks.schedule.expiresAt=$now.AddDays(2).ToString('o')}
        period {$r.rows[1].period='current'}
        shots {$r.rows[0].checks.details.evidence.home_target=6}
        rosterCount {$r.rows[0].checks.roster.evidence.teams=1}
        wrongTeam {$r.rows[0].checks.roster.evidence.registeredTeamIds[0]=999}
        blank {$r.rows[0].checks.player.evidence=@{}}
        failed {$r.passed=$false}
    }
    $r | ConvertTo-Json -Depth 10 | Set-Content -LiteralPath $path -Encoding UTF8
    $accepted=$true
    try { Assert-HighlightlyCoverage $path $code $id $now.AddMinutes(-20) } catch {
        if ($case -in 'pass','partial') {throw}
        $accepted=$false
    }
    if ($accepted -ne ($case -in 'pass','partial')) { throw "Unexpected decision for $case" }
    Write-Output "$case OK"
}
