# FreshCart End-to-End Demo Script (Windows PowerShell 5.1+)
# Run after all 7 services are up (local or docker compose).
# Usage:  powershell -ExecutionPolicy Bypass -File scripts\demo.ps1
# Optionally: powershell ... -GatewayBase http://localhost:8080

param(
    [string]$GatewayBase = "http://localhost:8080"
)

$ErrorActionPreference = "Stop"

function Write-Step([string]$title) {
    Write-Host ""
    Write-Host ("=" * 70) -ForegroundColor Cyan
    Write-Host ("== " + $title) -ForegroundColor Cyan
    Write-Host ("=" * 70) -ForegroundColor Cyan
}

function Invoke-Api {
    param(
        [string]$Method,
        [string]$Path,
        [hashtable]$Body,
        [string]$Token
    )
    $uri = "$GatewayBase$Path"
    $headers = @{}
    if ($Token) { $headers["Authorization"] = "Bearer $Token" }

    try {
        if ($Body) {
            $json = $Body | ConvertTo-Json -Depth 5
            $resp = Invoke-RestMethod -Method $Method -Uri $uri -Headers $headers `
                -ContentType "application/json" -Body $json
        }
        else {
            $resp = Invoke-RestMethod -Method $Method -Uri $uri -Headers $headers
        }
        return @{ Status = [int]200; Body = $resp }
    }
    catch {
        $status = 0
        if ($_.Exception.Response) { $status = [int]$_.Exception.Response.StatusCode }
        return @{ Status = $status; Body = $_.Exception.Message }
    }
}

function Show-Result([string]$label, $result, [string]$pick) {
    if ($result.Status -in 200, 201) {
        Write-Host "  OK ($($result.Status))  $label" -ForegroundColor Green
        if ($pick) {
            $value = $result.Body.$pick
            Write-Host ("      -> " + $pick + ": " + $value) -ForegroundColor DarkGray
        }
    }
    else {
        Write-Host "  FAIL ($($result.Status))  $label" -ForegroundColor Red
        Write-Host "      $($result.Body)" -ForegroundColor DarkGray
    }
}

Write-Host ""
Write-Host "##############################################################" -ForegroundColor Yellow
Write-Host "#  FRESHCART - END-TO-END MICROSERVICES DEMO                 #" -ForegroundColor Yellow
Write-Host "#  Gateway: $GatewayBase" -ForegroundColor Yellow
Write-Host "##############################################################" -ForegroundColor Yellow

# ---------------------------------------------------------------- register
Write-Step "1. Public registration always creates CUSTOMER (no privilege escalation)"
$email = "demo$([int](Get-Date -Format 'HHmmss'))@example.com"
$reg = Invoke-Api POST "/api/auth/register" @{ name = "Demo User"; email = $email; password = "123456"; role = "ADMIN" }
Show-Result "register with role=ADMIN requested" $reg
Write-Host ("      -> effective role: " + $reg.Body.role) -ForegroundColor DarkGray

# ---------------------------------------------------------------- login
Write-Step "2. Login: customer / admin / manager"
$customer = (Invoke-Api POST "/api/auth/login" @{ email = "raj@gmail.com"; password = "123456" }).Body
$admin    = (Invoke-Api POST "/api/auth/login" @{ email = "admin@freshcart.com"; password = "admin123" }).Body
$manager  = (Invoke-Api POST "/api/auth/login" @{ email = "manager@freshcart.com"; password = "manager123" }).Body
$custToken = $customer.token
$adminToken = $admin.token
$mgrToken = $manager.token
$userId = $customer.userId
Write-Host "  customer: role = $($customer.role), userId = $userId, token = $($custToken.Substring(0,20))..." -ForegroundColor DarkGray
Write-Host "  admin:    role = $($admin.role), token = $($adminToken.Substring(0,20))..." -ForegroundColor DarkGray
Write-Host "  manager:  role = $($manager.role), token = $($mgrToken.Substring(0,20))..." -ForegroundColor DarkGray

# ---------------------------------------------------------------- public products
Write-Step "3. Public product browsing (no token needed)"
$prod = Invoke-Api GET "/api/products"
Show-Result "GET /api/products (public)" $prod
$search = Invoke-Api GET "/api/products/search?name=milk"
Show-Result "GET /api/products/search?name=milk" $search
$avail = Invoke-Api GET "/api/products/available"
Show-Result "GET /api/products/available" $avail

# ---------------------------------------------------------------- RBAC negatives
Write-Step "4. RBAC enforcement (customer hitting ADMIN/manager endpoints)"
$r1 = Invoke-Api POST "/api/products" @{ name = "Hack"; category = "Nope"; price = 1 } $custToken
Show-Result "customer POST /api/products (expect 403)" $r1
$r2 = Invoke-Api GET "/api/users" $null $custToken
Show-Result "customer GET /api/users (expect 403)" $r2
$r3 = Invoke-Api GET "/api/inventory/low-stock" $null $custToken
Show-Result "customer GET /api/inventory/low-stock (expect 403)" $r3
$r4 = Invoke-Api GET "/api/orders" $null "not-a-valid-token"
Show-Result "invalid JWT GET /api/orders (expect 401)" $r4

# ---------------------------------------------------------------- admin creates product
Write-Step "5. ADMIN creates a product"
$newProd = Invoke-Api POST "/api/products" @{ name = "Organic Apples (Demo)"; description = "Fresh"; category = "Fruits"; brand = "FreshCart"; price = 120; discount = 10; quantity = 100; unit = "kg"; isAvailable = $true } $adminToken
Show-Result "admin POST /api/products (expect 201)" $newProd

# ---------------------------------------------------------------- cart
Write-Step "6. Cart management (customer)"
$cart = Invoke-Api POST "/api/cart/add" @{ userId = $userId; productId = 1; quantity = 2 } $custToken
Show-Result "POST /api/cart/add product 1 x2" $cart
$cartView = Invoke-Api GET "/api/cart/$userId" $null $custToken
Show-Result "GET /api/cart/$userId" $cartView

# ---------------------------------------------------------------- order + saga
Write-Step "7. Place order (reserves stock) with payment PENDING"
$order = Invoke-Api POST "/api/orders" @{
    userId = $userId
    items = @(@{ productId = 1; quantity = 2 })
    deliveryAddress = "Vijayawada"
} $custToken
Show-Result "POST /api/orders" $order "paymentStatus"
$orderId = $order.Body.orderId
Write-Host "      -> orderId: $orderId, status: $($order.Body.status)" -ForegroundColor DarkGray

Write-Step "8. Simulate payment -> PAID, then track"
$pay = Invoke-Api PUT "/api/orders/$orderId/pay" $null $custToken
Show-Result "PUT /api/orders/$orderId/pay" $pay "paymentStatus"
$track = Invoke-Api GET "/api/orders/$orderId/tracking" $null $custToken
Show-Result "GET /api/orders/$orderId/tracking" $track "currentStatus"

# ---------------------------------------------------------------- inventory
Write-Step "9. Inventory reservation visible (manager)"
$inv1 = Invoke-Api GET "/api/inventory/1" $null $mgrToken
Show-Result "GET /api/inventory/1 (available after reservation)" $inv1 "availableQuantity"
Write-Host ("      -> reserved: " + $inv1.Body.reservedQuantity) -ForegroundColor DarkGray
$low = Invoke-Api GET "/api/inventory/low-stock" $null $mgrToken
Show-Result "GET /api/inventory/low-stock" $low

# ---------------------------------------------------------------- restock
Write-Step "10. Manager restocks product 2"
$restock = Invoke-Api POST "/api/inventory/restock" @{ productId = 2; quantity = 50; storeId = "VJA-01" } $mgrToken
Show-Result "POST /api/inventory/restock product 2 +50" $restock "availableQuantity"

Write-Step "DONE. Summary: gateway $GatewayBase | eureka http://localhost:8761"