$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$dist = Join-Path $root 'frontend/dist'
if (-not (Test-Path (Join-Path $dist 'index.html'))) {
    throw 'Run npm run build in frontend before the passive scan.'
}

$reports = Join-Path $root 'quality-artifacts/zap'
New-Item -ItemType Directory -Path $reports -Force | Out-Null
$plan = Join-Path $PSScriptRoot 'zap-passive.yaml'
$caddy = Join-Path $root 'frontend/Caddyfile'
$web = 'ladux-quality-' + [Guid]::NewGuid().ToString('N').Substring(0, 12)
$network = 'backend_app-network'

docker run --detach --rm --name $web --network $network --network-alias ladux-quality-web `
    --env BACKEND_UPSTREAM=app:8081 `
    --mount "type=bind,source=$dist,target=/srv,readonly" `
    --mount "type=bind,source=$caddy,target=/etc/caddy/Caddyfile,readonly" caddy:2-alpine | Out-Null
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

try {
    docker run --rm --network $network `
        --mount "type=bind,source=$plan,target=/zap/zap-passive.yaml,readonly" `
        --mount "type=bind,source=$reports,target=/zap/reports" `
        ghcr.io/zaproxy/zaproxy:stable zap.sh -cmd -autorun /zap/zap-passive.yaml
    $zapExit = $LASTEXITCODE
} finally {
    docker stop $web | Out-Null
}
exit $zapExit
