# =====================================================================
#  FreshCart - Start ALL microservices via PowerShell
#  Usage:  powershell -ExecutionPolicy Bypass -File scripts\start-services.ps1
#  Starts Eureka first, then all business services, then the Gateway.
# =====================================================================

$ErrorActionPreference = "Stop"

$Root   = "D:\CLASSWORK\ODD_SEM 2026-2027\SOA\hackathon project (BACKEND)\FreshCart"
$Mvnw   = Join-Path $Root "mvnw.cmd"

# ---------------------------------------------------------------- env vars
# JWT_SECRET — shared signing key across all services
if (-not $env:JWT_SECRET) {
    $env:JWT_SECRET = "k8T3mN9pQ2vW5xY7zA1bC4dE6fG8hI0jK2lM4nO6pQ8rS1tU3vW5xY7zA9bC2dE4"
    Write-Host "JWT_SECRET set to default (change for production)" -ForegroundColor Yellow
}

# FRESHCART_CORS_ORIGINS — allowed origins for the React frontend
if (-not $env:FRESHCART_CORS_ORIGINS) {
    $env:FRESHCART_CORS_ORIGINS = "http://localhost:5173,http://127.0.0.1:5173"
    Write-Host "FRESHCART_CORS_ORIGINS set to default" -ForegroundColor Yellow
}

Write-Host ""
Write-Host "###############################################################" -ForegroundColor Cyan
Write-Host "#  FreshCart - Starting all microservices via PowerShell" -ForegroundColor Cyan
Write-Host "#  JWT_SECRET   : $env:JWT_SECRET" -ForegroundColor Cyan
Write-Host "#  CORS_ORIGINS : $env:FRESHCART_CORS_ORIGINS" -ForegroundColor Cyan
Write-Host "###############################################################" -ForegroundColor Cyan
Write-Host ""

# ---------------------------------------------------------------- service list
$Services = @(
    @{ name = "service-registry";  port = 8761; order = 1 },
    @{ name = "auth-service";      port = 8001; order = 2 },
    @{ name = "user-service";      port = 8002; order = 2 },
    @{ name = "product-service";   port = 8003; order = 2 },
    @{ name = "inventory-service"; port = 8005; order = 2 },
    @{ name = "order-service";     port = 8004; order = 2 },
    @{ name = "api-gateway";       port = 8080; order = 3 }
) | Sort-Object order

# ---------------------------------------------------------------- helper functions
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

function Test-Health([int]$port) {
    try {
        $r = Invoke-RestMethod -Uri ("http://localhost:{0}/actuator/health" -f $port) -TimeoutSec 3 -ErrorAction Stop
        return ($r.status -eq "UP")
    }
    catch { return $false }
}

function Wait-Healthy([string]$name, [int]$port, [int]$TimeoutSec = 180) {
    $deadline = (Get-Date).AddSeconds($TimeoutSec)
    Write-Host ("  waiting for {0} (: {1}) ..." -f $name, $port) -NoNewline
    while ((Get-Date) -lt $deadline) {
        if (Test-Health $port) {
            Write-Host " UP" -ForegroundColor Green
            return $true
        }
        Start-Sleep -Seconds 3
    }
    Write-Host " NOT HEALTHY within $TimeoutSec s - check its console window" -ForegroundColor Yellow
    return $false
}

function Start-Service([string]$name, [int]$port) {
    $svcDir = Join-Path $Root $name
    if (-not (Test-Path $svcDir)) {
        Write-Host ("  ! missing folder: {0}" -f $svcDir) -ForegroundColor Red
        return $false
    }

    if (Test-Port $port) {
        Write-Host ("  {0} already running on :{1} - skipping" -f $name, $port) -ForegroundColor DarkYellow
        return $true
    }

    # Launch in a new PowerShell window so output is visible
    $cmdline = 'title FreshCart-{0} && cd "{1}" && "{2}" spring-boot:run' -f $name, $svcDir, $Mvnw
    $proc = Start-Process -FilePath "powershell.exe" `
                          -ArgumentList @("-NoExit", "-Command", $cmdline) `
                          -WorkingDirectory $svcDir `
                          -PassThru
    Write-Host ("  launched {0} on port {1} (PID {2})" -f $name, $port, $proc.Id) -ForegroundColor Gray
    return $true
}

# ---------------------------------------------------------------- start services
foreach ($svc in $Services) {
    $name = $svc.name
    $port = $svc.port

    Write-Host ""
    Write-Host ("Starting {0} ..." -f $name) -ForegroundColor Cyan

    $started = Start-Service $name $port
    if (-not $started) {
        Write-Host ("  SKIPPED: {0}" -f $name) -ForegroundColor Yellow
        continue
    }

    # Eureka and gateway need health checks; business services just need a moment
    if ($name -eq "service-registry") {
        Wait-Healthy $name $port 240
    }
    elseif ($name -eq "api-gateway") {
        Wait-Healthy $name $port 180
    }
    else {
        Start-Sleep -Seconds 4
        Write-Host "  started (check its console window)" -ForegroundColor Gray
    }
}

# ---------------------------------------------------------------- summary
Write-Host ""
Write-Host "=====================================================================" -ForegroundColor Green
Write-Host "  All FreshCart microservices launched!" -ForegroundColor Green
Write-Host "=====================================================================" -ForegroundColor Green
Write-Host ""
Write-Host "  Eureka ............ http://localhost:8761   (verify all 7 services UP)"
Write-Host "  API Gateway ....... http://localhost:8080   (main entry point)"
Write-Host "  Auth .............. http://localhost:8001   /swagger-ui.html"
Write-Host "  User .............. http://localhost:8002   /actuator/health"
Write-Host "  Product ........... http://localhost:8003   /swagger-ui.html"
Write-Host "  Order ............. http://localhost:8004   /swagger-ui.html"
Write-Host "  Inventory ......... http://localhost:8005   /swagger-ui.html"
Write-Host ""
Write-Host "  Frontend .......... http://localhost:5173   (npm run dev)"
Write-Host ""
Write-Host "  To stop:  Close each PowerShell window, or run:"
Write-Host "            Get-Process java | Stop-Process"
Write-Host ""
Write-Host "  Env vars set:"
Write-Host "    JWT_SECRET = $env:JWT_SECRET"
Write-Host "    FRESHCART_CORS_ORIGINS = $env:FRESHCART_CORS_ORIGINS"
Write-Host ""
