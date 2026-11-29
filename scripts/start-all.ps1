# =====================================================================
#  FreshCart - Start ALL microservices in the correct order
#  Usage:  powershell -ExecutionPolicy Bypass -File scripts\start-all.ps1
#  Starts Eureka first, then all business services, then the Gateway.
#  Each service runs in its own console window titled FreshCart-<name>.
#  PIDs are recorded in scripts\running-services.json so that
#  scripts\stop-all.ps1 can shut everything down later.
# =====================================================================

param(
    [int]$HealthTimeoutSec = 240
)

$ErrorActionPreference = "Stop"

$Root  = Split-Path -Parent $PSScriptRoot
$StateFile = Join-Path $PSScriptRoot "running-services.json"

$ServiceInfo = @(
    @{ name = "service-registry"; port = 8761 }
    @{ name = "auth-service";     port = 8001 }
    @{ name = "user-service";     port = 8002 }
    @{ name = "product-service";  port = 8003 }
    @{ name = "order-service";    port = 8004 }
    @{ name = "inventory-service"; port = 8005 }
    @{ name = "api-gateway";      port = 8080 }
)

function Get-ServicePort([string]$name) {
    return ($ServiceInfo | Where-Object { $_.name -eq $name }).port
}

function Test-Port([int]$port) {
    try {
        $client = New-Object System.Net.Sockets.TcpClient
        $async  = $client.BeginConnect("127.0.0.1", $port, $null, $null)
        $ok     = $async.AsyncWaitHandle.WaitOne(800)
        if ($ok) { $client.EndConnect($async) }
        $client.Close()
        return $ok
    }
    catch { return $false }
}

function Invoke-IsHealthy([int]$port) {
    try {
        $r = Invoke-RestMethod -Uri ("http://localhost:{0}/actuator/health" -f $port) -TimeoutSec 3 -ErrorAction Stop
        if ($r.status -eq "UP") { return $true }
    }
    catch { }
    return $false
}

function Wait-Healthy([string]$name, [int]$port) {
    $deadline = (Get-Date).AddSeconds($HealthTimeoutSec)
    Write-Host ("  waiting for {0} (: {1}) ..." -f $name, $port) -NoNewline
    while ((Get-Date) -lt $deadline) {
        if (Invoke-IsHealthy $port) {
            Write-Host " UP" -ForegroundColor Green
            return
        }
        Start-Sleep -Seconds 3
    }
    Write-Host " NOT HEALTHY within $HealthTimeoutSec s - check its window" -ForegroundColor Yellow
}

function Start-ServiceWindow([string]$name) {
    $svcDir = Join-Path $Root $name
    if (-not (Test-Path $svcDir)) {
        Write-Host ("  ! missing folder: {0}" -f $svcDir) -ForegroundColor Red
        return $null
    }
    $mvnw   = Join-Path $Root "mvnw.cmd"
    $cmdline = 'title FreshCart-{0} && "{1}" -f pom.xml spring-boot:run' -f $name, $mvnw
    $proc = Start-Process -FilePath "cmd.exe" `
                          -ArgumentList @("/k", $cmdline) `
                          -WorkingDirectory $svcDir `
                          -PassThru
    Write-Host ("  launched {0} (PID {1})" -f $name, $proc.Id) -ForegroundColor Gray
    return $proc.Id
}

# ---------------------------------------------------------------- banner
Write-Host ""
Write-Host "###############################################################" -ForegroundColor Cyan
Write-Host "#  FreshCart platform launcher" -ForegroundColor Cyan
Write-Host "#  Root: $Root" -ForegroundColor Cyan
Write-Host "###############################################################" -ForegroundColor Cyan
Write-Host ""

if (-not $env:JWT_SECRET) {
    Write-Host "ERROR: JWT_SECRET environment variable is required but not set." -ForegroundColor Red
    Write-Host "  Set it first:  $env:JWT_SECRET = '<your-base64-256-bit-secret>'" -ForegroundColor Yellow
    exit 1
}
if (-not $env:FRESHCART_CORS_ORIGINS) {
    Write-Host "ERROR: FRESHCART_CORS_ORIGINS environment variable is required but not set." -ForegroundColor Red
    Write-Host "  Set it first:  $env:FRESHCART_CORS_ORIGINS = 'http://localhost:5173,...'" -ForegroundColor Yellow
    exit 1
}

if (Test-Path $StateFile) { Remove-Item $StateFile -Force }

$running = @{}

# ------------------------------------------------- step 1 - service registry
Write-Host "[1/3] Service Registry (Eureka)" -ForegroundColor Cyan
if (Test-Port 8761) {
    Write-Host "  service-registry already running on :8761 - skipping" -ForegroundColor DarkYellow
}
else {
    $running["service-registry"] = Start-ServiceWindow "service-registry"
    Wait-Healthy "service-registry" 8761
}

# ------------------------------------------------- step 2 - business services
Write-Host "[2/3] Business services" -ForegroundColor Cyan
$business = @("auth-service", "user-service", "product-service", "inventory-service", "order-service")
foreach ($name in $business) {
    $port = Get-ServicePort $name
    if (Test-Port $port) {
        Write-Host ("  {0} already running on :{1} - skipping" -f $name, $port) -ForegroundColor DarkYellow
    }
    else {
        $running[$name] = Start-ServiceWindow $name
    }
}
Write-Host "  waiting for all business services to come up ..."
foreach ($name in $business) {
    Wait-Healthy $name (Get-ServicePort $name)
}

# ------------------------------------------------- step 3 - gateway (last)
Write-Host "[3/3] API Gateway (last)" -ForegroundColor Cyan
if (Test-Port 8080) {
    Write-Host "  api-gateway already running on :8080 - skipping" -ForegroundColor DarkYellow
}
else {
    $running["api-gateway"] = Start-ServiceWindow "api-gateway"
    Wait-Healthy "api-gateway" 8080
}

# ------------------------------------------------------- save running state
$running | ConvertTo-Json | Set-Content -Path $StateFile -Encoding UTF8

# ------------------------------------------------------- summary
Write-Host ""
Write-Host "=====================================================================" -ForegroundColor Green
Write-Host " FreshCart is (being) started. Open these:" -ForegroundColor Green
Write-Host "=====================================================================" -ForegroundColor Green
Write-Host ""
Write-Host "  Eureka ............ http://localhost:8761        (all services GREEN)"
Write-Host "  API Gateway ....... http://localhost:8080        (main entry point)"
Write-Host "  Auth .............. http://localhost:8001        /swagger-ui.html"
Write-Host "  User .............. http://localhost:8002        /actuator/health"
Write-Host "  Product ........... http://localhost:8003        /swagger-ui.html"
Write-Host "  Order ............. http://localhost:8004        /swagger-ui.html"
Write-Host "  Inventory ......... http://localhost:8005        /swagger-ui.html"
Write-Host ""
Write-Host "  Next steps:" -ForegroundColor Yellow
Write-Host "    1. Check http://localhost:8761  -> all 6 services show UP"
Write-Host "    2. Run the E2E demo:   powershell -ExecutionPolicy Bypass -File scripts\demo.ps1"
Write-Host "    3. Stop everything:    powershell -ExecutionPolicy Bypass -File scripts\stop-all.ps1"
Write-Host ""