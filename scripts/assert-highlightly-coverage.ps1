function Assert-HighlightlyCoverage {
    param([string]$Path, [int]$ExitCode, [string]$RunId, [DateTimeOffset]$Started)
    if ($ExitCode -ne 0) { throw 'Coverage failed' }
    $null = [guid]::ParseExact($RunId,'D')
    $config = Get-Content -LiteralPath (Join-Path $PSScriptRoot '../backend/src/main/resources/highlightly/seasons.json') -Raw -Encoding UTF8 -ErrorAction Stop | ConvertFrom-Json -ErrorAction Stop
    $r = Get-Content -LiteralPath $Path -Raw -Encoding UTF8 -ErrorAction Stop | ConvertFrom-Json -ErrorAction Stop
    $now = [DateTimeOffset]::UtcNow
    $at = [DateTimeOffset]::Parse([string]$r.checkedAt)
    if ($r.provider -cne 'highlightly' -or $r.runId -cne $RunId -or $r.passed -isnot [bool] -or !$r.passed -or
        $at -lt $Started -or $at -gt $now -or $at -le $now.AddMinutes(-15)) { throw 'Wrong or expired report' }
    $null = [guid]::ParseExact($r.batchId,'D')
    if ($config.Count -ne 5 -or $r.rows.Count -ne 10 -or
        (Compare-Object @(33973,119924,115669,67162,52695) @($config.leagueId))) { throw 'Wrong catalog' }
    foreach ($league in $config) {
        if ($league.current -ne 1 + $league.previous) { throw 'Nonconsecutive seasons' }
        foreach ($period in 'current','previous') {
            $found = @($r.rows | Where-Object { $_.leagueId -isnot [string] -and $_.season -isnot [string] -and
                $_.leagueId -eq $league.leagueId -and $_.league -ceq $league.name -and
                $_.period -ceq $period -and $_.season -eq $league.$period })
            if ($found.Count -ne 1 -or $found[0].error) { throw 'Missing, duplicate or failed season' }
            $row = $found[0]
            $checked = [DateTimeOffset]::Parse([string]$row.checkedAt)
            if ($checked -gt $at) { throw 'Invalid check time' }
            foreach ($name in 'schedule','standings','details','player','roster') {
                $item = $row.checks.$name
                if ($item.status -cne 'PASS' -or !$item.evidence) { throw "Missing evidence for $name" }
                $proof = $item.evidence
                $fields = switch ($name) {
                    schedule { 'id','match_id','home_id','away_id','home_goals','away_goals' }
                    details { 'id','matchId','home_shots','home_target','away_shots','away_target' }
                    standings { 'id','teams' }
                    player { 'player_id','team_id','appearances','goals' }
                    roster { 'teams','registrations' }
                }
                foreach ($field in $fields) {
                    if ($proof.PSObject.Properties.Name -cnotcontains $field) { throw "Missing field $field" }
                    $value = $proof.$field
                    if ($field -in 'home_shots','away_shots' -and $null -eq $value) { continue }
                    if (($value -isnot [int] -and $value -isnot [long]) -or $value -lt 0 -or
                        ($field -match 'id$' -and $value -eq 0)) { throw "Invalid field $field" }
                }
                $teams = if ($league.leagueId -in 67162,52695) { 18 } else { 20 }
                if ($name -eq 'roster' -and $proof.PSObject.Properties.Name -contains 'mode') {
                    $game = $row.checks.schedule.evidence
                    if ($proof.mode -cne 'MATCH' -or $proof.teams -ne 2 -or
                        ($proof.matchId -isnot [int] -and $proof.matchId -isnot [long]) -or
                        $proof.matchId -ne $game.match_id -or $proof.requiredTeamIds -notcontains $row.checks.player.evidence.team_id -or
                        (Compare-Object @($game.home_id,$game.away_id) $proof.requiredTeamIds)) { throw 'Invalid match roster' }
                    $teams = 2
                }
                if (($name -eq 'schedule' -and (!$proof.kickoff_at -or $proof.home_id -eq $proof.away_id)) -or
                    ($name -eq 'details' -and (($null -ne $proof.home_shots -and $proof.home_target -gt $proof.home_shots) -or ($null -ne $proof.away_shots -and $proof.away_target -gt $proof.away_shots))) -or
                    ($name -eq 'standings' -and $proof.teams -ne $teams) -or
                    ($name -eq 'roster' -and ($proof.teams -lt $teams -or $proof.registrations -lt $proof.teams))) { throw "Invalid evidence for $name" }
                if ($name -eq 'roster') {
                    foreach ($field in 'requiredTeamIds','registeredTeamIds') {
                        $ids = $proof.$field
                        if ($ids -isnot [array] -or $ids.Count -ne $proof.teams -or
                            @($ids | Sort-Object -Unique).Count -ne $proof.teams) { throw 'Invalid team set' }
                        foreach ($id in $ids) {
                            if (($id -isnot [long] -and $id -isnot [int]) -or $id -le 0) { throw 'Invalid team ID' }
                        }
                    }
                    if (Compare-Object $proof.requiredTeamIds $proof.registeredTeamIds) { throw 'Registration mismatch' }
                }
                $start = [DateTimeOffset]::Parse([string]$item.fetchedAt)
                $end = [DateTimeOffset]::Parse([string]$item.expiresAt)
                $days = if ($period -eq 'current') { 7 } else { 30 }
                if ($name -in 'schedule','standings') { $days = if ($period -eq 'current') { 1 } else { 7 } }
                if ($start -gt $checked -or $end -le $now -or $end -gt $start.AddDays($days)) {
                    throw "Invalid evidence time for $name"
                }
            }
        }
    }
}
