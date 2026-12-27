<#
  Runs the LANCI gateway (nginx) on your machine, in front of services you started yourself.
  It forwards each request to the right service by path (the routes are those of nginx/nginx.conf, the one
  source of truth): /api/v1/auth and /.well-known to identity, /api/v1/opportunities, /company, /business,
  /applications and /portfolio to marketplace, /api/v1/ai to the assistant. Rate limits, request id and
  security headers apply as in production.

  .\deploy\gateway.ps1                 start on http://localhost:8080 (services on 18081, 18083, 18084)
  .\deploy\gateway.ps1 -Identity 8081 -Marketplace 8083 -Ai 8084     services on their default ports
  .\deploy\gateway.ps1 stop            stop it
  .\deploy\gateway.ps1 status          is it running, and does each service answer through it
#>
param(
  [ValidateSet('start', 'stop', 'status')][string]$Action = 'start',
  [int]$Port = 8080,
  [int]$Identity = 18081,
  [int]$Marketplace = 18083,
  [int]$Ai = 18084
)

$name = 'lanci-gateway'
$image = 'nginx:1.27.2-alpine'

function Stop-Gateway { docker rm -f $name 2>$null | Out-Null }

switch ($Action) {
  'stop' { Stop-Gateway; Write-Host 'Gateway stopped.'; return }
  'status' {
    docker ps --filter "name=$name" --format '{{.Names}}  {{.Status}}  {{.Ports}}'
    foreach ($check in @('/healthz', '/.well-known/jwks.json', '/api/v1/opportunities?size=1')) {
      try { $code = (Invoke-WebRequest "http://localhost:$Port$check" -UseBasicParsing -TimeoutSec 5).StatusCode }
      catch { $code = if ($_.Exception.Response) { [int]$_.Exception.Response.StatusCode } else { 'no answer' } }
      Write-Host ('{0,-34} {1}' -f $check, $code)
    }
    return
  }
}

# The production file finds services through Consul; here they are processes on this machine, which the
# container reaches at host.docker.internal. Everything else in the file is kept as it is.
$conf = (Get-Content (Join-Path $PSScriptRoot 'nginx/nginx.conf') -Raw) `
  -replace '(?m)^\s*(resolver|resolver_timeout)\b.*\r?\n', '' `
  -replace '(?m)^\s*set \$(identity|marketplace|ai) .*\r?\n', '' `
  -replace '\$identity:8081', "host.docker.internal:$Identity" `
  -replace '\$marketplace:8083', "host.docker.internal:$Marketplace" `
  -replace '\$ai:8084', "host.docker.internal:$Ai"
$file = Join-Path $env:TEMP 'lanci-gateway.conf'
[IO.File]::WriteAllText($file, $conf, (New-Object Text.UTF8Encoding $false))

Stop-Gateway
# IPv6 off inside the container: host.docker.internal also resolves to an IPv6 address that nothing answers on,
# and nginx then marks the whole upstream down under parallel requests (502 and 504 on a page that sends several).
docker run -d --name $name --sysctl net.ipv6.conf.all.disable_ipv6=1 -p "${Port}:8080" -v "${file}:/etc/nginx/nginx.conf:ro" $image | Out-Null
Start-Sleep -Seconds 2
if (-not (docker ps --filter "name=$name" -q)) {
  docker logs $name
  throw 'The gateway did not start (see the log above).'
}
Write-Host "Gateway running: http://localhost:$Port"
Write-Host "  identity    -> host.docker.internal:$Identity"
Write-Host "  marketplace -> host.docker.internal:$Marketplace"
Write-Host "  assistant   -> host.docker.internal:$Ai"
Write-Host 'Stop it with: .\deploy\gateway.ps1 stop'
