param(
    [ValidateSet('demo','free','real')] [string]$Mode = 'demo',
    [switch]$IsolationOnly,
    [switch]$Audit,
    [switch]$ProductionChecks,
    [switch]$Runtime
)
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot
if ((Get-Location).Path -ne $root) { throw 'Run from repository root' }
$files = @('--progress','quiet','-p','fav002test','-f','compose.yaml')
if ($Mode -ne 'demo') { $files += @('-f',"compose.$Mode.yaml") }
$files += @('-f','compose.test.yaml')
function Assert-Config($ok, $message) {
    if (!$ok) { throw $message }
}
if ($ProductionChecks) {
    Assert-Config (Test-Path compose.production.yaml) 'Production protections missing'
    $fixture = @{
        PUBLIC_ORIGIN='https://scores.example.org'; PUBLIC_HOST='scores.example.org'
        SES_REGION='us-east-1'; SES_FROM='mail@example.org'
        REAL_SYNC_ENABLED='true'; PRODUCTION_DB_VOLUME='isolated_fixture'; AUTH_SECRET_DIR='/fixture'
    }
    $original = @{}
    try {
        foreach ($name in $fixture.Keys) {
            $original[$name]=[Environment]::GetEnvironmentVariable($name)
            [Environment]::SetEnvironmentVariable($name,$fixture[$name])
        }
        foreach ($profile in 'real','free') {
            $model = docker compose -p authfixture -f compose.yaml -f "compose.$profile.yaml" -f compose.production.yaml config --format json
            Assert-Config ($LASTEXITCODE -eq 0) 'Production render failed'
            $model = $model | ConvertFrom-Json
            $s = $model.services
            $envs = $s.backend.environment
            function Test-ProductionModel {
                if ($s.mailpit -or $s.keygen -or $s.download -or $s.db.ports -or $s.backend.ports -or
                    $s.frontend.ports.Count -ne 1 -or $s.frontend.ports[0].host_ip -ne '127.0.0.1' -or
                    ($s.backend.volumes | Where-Object { $_.target -eq '/run/jwt' -and $_.type -ne 'tmpfs' }) -or
                    $s.frontend.secrets -or $envs.POSTGRES_PASSWORD -or $envs.SPRING_PROFILES_INCLUDE -ne 'production' -or
                    $envs.PUBLIC_ORIGIN -cne ('https://'+$envs.PUBLIC_HOST) -or
                    $envs.SPRING_MAIL_HOST -notmatch '^email-smtp\.[a-z0-9-]+\.amazonaws\.com$' -or
                    $envs.SPRING_MAIL_PORT -ne '587' -or $envs.JWT_PRIVATE_KEY_PATH -ne '/run/secrets/JWT_PRIVATE_KEY' -or
                    $model.volumes.football_pg19.name -ne 'isolated_fixture') {return $false}
                if ($envs.FOOTBALL_INGESTION_ENABLED -ne 'false' -or $envs.HIGHLIGHTLY_API_KEY -or $envs.API_FOOTBALL_KEY -or
                    ($profile -eq 'real' -and $s.backend.secrets.source -notcontains 'HIGHLIGHTLY_API_KEY') -or
                    ($profile -eq 'free' -and $s.backend.secrets.source -contains 'HIGHLIGHTLY_API_KEY')) {return $false}
                foreach ($secret in 'SMTP_USERNAME','SMTP_PASSWORD','JWT_PRIVATE_KEY','JWT_PUBLIC_KEY','WEB_PASSWORD','FLYWAY_PASSWORD') {
                    if ($s.backend.secrets.source -notcontains $secret) {return $false}
                }
                return $true
            }
            Assert-Config (Test-ProductionModel) 'Unsafe production model'
            foreach ($name in 'PUBLIC_ORIGIN','JWT_PRIVATE_KEY_PATH','SPRING_MAIL_HOST','SPRING_MAIL_PORT') {
                $value=$envs.$name
                $envs.$name='invalid'
                Assert-Config (!(Test-ProductionModel)) "Invalid $name accepted"
                $envs.$name=$value
            }
            foreach ($secret in 'JWT_PUBLIC_KEY','JWT_PRIVATE_KEY','SMTP_PASSWORD','SMTP_USERNAME') {
                $saved=$s.backend.secrets
                $s.backend.secrets=@($saved | Where-Object source -ne $secret)
                Assert-Config (!(Test-ProductionModel)) "Missing $secret accepted"
                $s.backend.secrets=$saved
            }
            $s | Add-Member NoteProperty mailpit 'active' -Force
            Assert-Config (!(Test-ProductionModel)) 'Mailpit enabled'
            $s.mailpit=$null
            $s.db | Add-Member NoteProperty ports @(5432) -Force
            Assert-Config (!(Test-ProductionModel)) 'Exposed DB'
        }
        # The servlet and database assertions exercise real cookies, key changes and SQL permissions.
        Push-Location backend
        try {
            $ErrorActionPreference='Continue'
            & .\mvnw.cmd verify '-Dit.test=ProductionPolicyIT,RoleMigrationIT' *> target/production-policy.log
            $ErrorActionPreference='Stop'
            Assert-Config ($LASTEXITCODE -eq 0) 'Cookie, rotation or role check failed'
        } finally { Pop-Location }
        Write-Output 'Production negative cases, cookie, key rotation and V9 roles OK'
    } finally {
        foreach ($name in $original.Keys) { [Environment]::SetEnvironmentVariable($name,$original[$name]) }
    }
    return
}
Assert-Config (Test-Path compose.test.yaml) 'Test isolation overlay missing'
# Never print rendered configuration (may contain interpolated secrets).
$json = docker compose @files config --format json
Assert-Config ($LASTEXITCODE -eq 0) 'Compose config failed'
$config = $json | ConvertFrom-Json
$services = $config.services
Assert-Config ($config.name -eq 'fav002test') 'Unexpected project'
Assert-Config ($config.volumes.football_pg19.name -eq 'fav002test_pg19') 'Shared DB volume'
Assert-Config ($services.backend.environment.SPRING_PROFILES_ACTIVE -eq $Mode) 'Wrong mode'
$database = $services.db.volumes | Where-Object target -eq '/var/lib/postgresql'
Assert-Config ($database.type -eq 'volume' -and $database.source -eq 'football_pg19') 'Wrong DB mount'
foreach ($service in $services.PSObject.Properties.Value) {
    foreach ($mount in $service.volumes) {
        if ($mount.type -eq 'bind') {
            $path = [IO.Path]::GetFullPath($mount.source)
            $expected = switch ($mount.target) {
                '/docker-entrypoint-initdb.d' { 'db/init' }
                '/init.mjs' { 'scripts/init-dev-jwt.mjs' }
                '/archive' { 'backend/target/fav002test/archive' }
                '/reports' { 'backend/target/fav002test/reports' }
                default { throw 'Unexpected bind mount' }
            }
            Assert-Config ($path -eq [IO.Path]::GetFullPath((Join-Path $PWD $expected))) 'Shared path'
            Assert-Config ($mount.read_only -or $mount.target -eq '/reports') 'Unexpected writable bind'
        } else {
            Assert-Config ($config.volumes.($mount.source).name -like 'fav002test_*') 'Shared volume'
        }
    }
}
Assert-Config (!$services.backend.secrets) 'Unexpected provider secret'
foreach ($folder in 'backend','backend/target','backend/target/fav002test','backend/target/fav002test/archive','backend/target/fav002test/reports') {
    if (Test-Path $folder) {
        Assert-Config (!((Get-Item $folder).Attributes -band [IO.FileAttributes]::ReparsePoint)) 'Unexpected link in test path'
    }
}
Assert-Config (!$services.download) 'Downloader must be inactive'
Assert-Config ($services.backend.environment.FOOTBALL_INGESTION_ENABLED -ne 'true') 'Real ingestion enabled'
Write-Output "$Mode isolation OK"
if ($IsolationOnly) { return }
$ports = @($services.mailpit.ports)
Assert-Config ($ports.Count -eq 1 -and $ports[0].host_ip -eq '127.0.0.1' -and
    $ports[0].target -eq 8025 -and $ports[0].published -eq '8025') 'Mailpit must be loopback only'
$backend = $services.backend
Assert-Config ($backend.environment.SPRING_MAIL_HOST -eq 'mailpit' -and
    $backend.environment.SPRING_MAIL_PORT -eq '1025') 'Expected internal SMTP only'
$writer = $services.keygen.volumes | Where-Object target -eq '/keys'
$reader = $backend.volumes | Where-Object target -eq '/run/jwt'
Assert-Config ($reader.read_only -and $writer.source -eq $reader.source -and
    $config.volumes.($reader.source).name -eq "fav002test_jwt_$Mode") 'JWT volume not isolated'
Assert-Config ($backend.depends_on.keygen.condition -eq 'service_completed_successfully') 'Missing keygen dependency'
Assert-Config (!$backend.environment.JWT_PRIVATE_KEY -and !$backend.environment.API_FOOTBALL_KEY -and !$backend.environment.HIGHLIGHTLY_API_KEY) 'Secrets in environment'
Assert-Config ((Get-Content backend/Dockerfile -Raw) -match '(?m)^USER 10001\s*$') 'Unexpected backend UID'
Write-Output "$Mode auth config OK"
if ($Audit) {
    $output = docker compose @files logs --no-color backend frontend | Out-String
    Assert-Config ($LASTEXITCODE -eq 0) 'Cannot inspect application logs'
    foreach ($image in 'fav002test-backend','fav002test-frontend') {
        $output += docker history --no-trunc $image | Out-String
        Assert-Config ($LASTEXITCODE -eq 0) 'Cannot inspect build history'
        $paths = docker run --rm --network none --entrypoint find $image /app -type f
        Assert-Config ($LASTEXITCODE -eq 0) 'Cannot inspect image files'
        Assert-Config (!($paths -match '(/\.env($|\.)|\.(pem|key|eml|p12|jks)$|/secrets/)')) 'Sensitive image path'
    }
    foreach ($line in (Get-Content -LiteralPath '.env' -ErrorAction SilentlyContinue)) {
        if ($line -match '^(HIGHLIGHTLY_API_KEY|API_FOOTBALL_KEY)=(.+)$') {
            $value=$Matches[2].Trim().Trim('"').Trim("'")
            if ($value.Length -ge 8) { Assert-Config (!$output.Contains($value)) 'Provider credential found' }
        }
    }
    Assert-Config (!$output.Contains($services.db.environment.POSTGRES_PASSWORD)) 'Database credential found'
    Assert-Config ($output -notmatch '(?i)(BEGIN (RSA )?PRIVATE KEY|#token=[\w-]{20,}|eyJ[\w-]+\.eyJ[\w-]+\.|@example\.test|smtp_password=\S+)') 'Sensitive data found'
    $traces = Get-ChildItem frontend/test-results,frontend/playwright-report -Recurse -File -Filter '*.zip' -ErrorAction SilentlyContinue
    Assert-Config (!$traces) 'Unexpected trace archive'
    Write-Output 'Application logs, image paths, history and absence of browser trace archives checked'
}
if (!$Runtime) { return }

function Get-KeyIdentity {
    $result = docker compose @files exec -T backend sh -ec 'test $(id -u) = 10001 && test -r /run/jwt/private.pem && test ! -w /run/jwt/private.pem && sha256sum /run/jwt/public.pem'
    Assert-Config ($LASTEXITCODE -eq 0 -and $result) 'Signing key permissions failed'
    return $result
}
$health = Invoke-RestMethod 'http://localhost:3000/api/v1/health' -TimeoutSec 15
Assert-Config ($health.mode -eq $Mode -and $health.status -eq 'UP') 'Unexpected running stack'
$identity = Get-KeyIdentity
docker compose @files run --rm --no-deps keygen | Out-Null
Assert-Config ($LASTEXITCODE -eq 0) 'Key validation failed'
docker compose @files restart backend | Out-Null
Assert-Config ($LASTEXITCODE -eq 0) 'Restart failed'
docker compose @files up -d --wait --no-build | Out-Null
Assert-Config ($LASTEXITCODE -eq 0) 'Health checks failed'
Assert-Config ((Get-KeyIdentity) -eq $identity) 'Development key changed'
$logs = docker compose @files logs --no-color 2>&1 | Out-String
$history = docker history --no-trunc fav002test-backend | Out-String
Assert-Config ($LASTEXITCODE -eq 0) 'Cannot inspect image'
foreach ($secret in @($services.db.environment.POSTGRES_PASSWORD, '-----BEGIN PRIVATE KEY-----', '-----BEGIN RSA PRIVATE KEY-----', 'Using generated security password')) {
    Assert-Config (!$logs.Contains($secret) -and !$history.Contains($secret)) 'Sensitive data detected'
}
Write-Output "$Mode restart, key permissions and log checks OK"
