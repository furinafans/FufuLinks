param (
    [switch]$Background
)

$ErrorActionPreference = 'Stop'
$configPath = Join-Path $PSScriptRoot '.env.local'
$targetPath = Join-Path $PSScriptRoot 'backend/target'
$jarPath = Join-Path $targetPath 'fufulinks.jar'

if (-not (Test-Path -LiteralPath $configPath -PathType Leaf)) {
    throw 'Copy .env.example to .env.local and fill in your MySQL settings.'
}
if (-not (Test-Path -LiteralPath $jarPath -PathType Leaf)) {
    throw 'Build the backend first: mvn -f backend/pom.xml package'
}

$settings = @{}
Get-Content -LiteralPath $configPath -Encoding UTF8 | ForEach-Object {
    if ($_ -match '^(FUFULINKS_[A-Z_]+)=(.*)$') {
        $settings[$Matches[1]] = $Matches[2]
    }
}
# 兼容旧版本的 .env.local，仅从本地文件迁移旧键，不从进程环境读取生产配置。
foreach ($field in 'URL', 'USERNAME', 'PASSWORD') {
    $localKey = "FUFULINKS_LOCAL_DB_$field"
    $legacyKey = "FUFULINKS_DB_$field"
    if (-not $settings.ContainsKey($localKey) -and $settings.ContainsKey($legacyKey)) {
        $settings[$localKey] = $settings[$legacyKey]
    }
}
if (-not $settings['FUFULINKS_LOCAL_DB_USERNAME']) {
    throw 'Set FUFULINKS_LOCAL_DB_USERNAME in .env.local.'
}
$settings['SPRING_PROFILES_ACTIVE'] = 'local'

$previous = @{}
try {
    # Pass credentials via the child process environment and restore this shell afterward.
    foreach ($name in $settings.Keys) {
        $previous[$name] = [Environment]::GetEnvironmentVariable($name, 'Process')
        [Environment]::SetEnvironmentVariable($name, $settings[$name], 'Process')
    }

    $javaPath = (Get-Command java -CommandType Application | Select-Object -First 1).Source
    if ($Background) {
        Start-Process -FilePath $javaPath -ArgumentList @('-jar', ('"{0}"' -f $jarPath)) `
            -WorkingDirectory $PSScriptRoot -WindowStyle Hidden -PassThru `
            -RedirectStandardOutput (Join-Path $targetPath 'fufulinks-stdout.log') `
            -RedirectStandardError (Join-Path $targetPath 'fufulinks-stderr.log')
    } else {
        & $javaPath -jar $jarPath
        if ($LASTEXITCODE -ne 0) {
            throw "FufuLinks exited with code $LASTEXITCODE."
        }
    }
} finally {
    foreach ($name in $previous.Keys) {
        [Environment]::SetEnvironmentVariable($name, $previous[$name], 'Process')
    }
}
