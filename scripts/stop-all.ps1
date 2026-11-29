# =====================================================================
#  FreshCart - Stop ALL microservices started by start-all.ps1
#  Usage:  powershell -ExecutionPolicy Bypass -File scripts\stop-all.ps1
#  Kills the recorded console windows (PIDs in running-services.json)
#  plus any leftover java.exe running FreshCart classes.
# =====================================================================

$ErrorActionPreference = "SilentlyContinue"

$StateFile = Join-Path $PSScriptRoot "running-services.json"
$Killed = @()

Write-Host "Stopping FreshCart services ..."

# 1) Kill recorded cmd windows (tree = cmd + maven + app)
if (Test-Path $StateFile) {
    $state = Get-Content $StateFile | ConvertFrom-Json
    if ($state) {
        foreach ($prop in $state.PSObject.Properties) {
            $pidValue = [int]$prop.Value
            if ($pidValue -gt 0) {
                & taskkill /PID $pidValue /T /F 2>&1 | Out-Null
                $Killed += $prop.Name
            }
        }
    }
    Remove-Item $StateFile -Force
}

# 2) Cleanup: kill any leftover java.exe running FreshCart app classes
Get-CimInstance Win32_Process -Filter "Name='java.exe'" |
    Where-Object { $_.CommandLine -and $_.CommandLine -match "FreshCart" } |
    ForEach-Object {
        Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue
        $Killed += $_.ProcessId
    }

# 3) Cleanup: close any leftover FreshCart cmd windows
Get-CimInstance Win32_Process -Filter "Name='cmd.exe'" |
    Where-Object { $_.CommandLine -and $_.CommandLine -match "FreshCart" } |
    ForEach-Object {
        Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue
        $Killed += $_.ProcessId
    }

if ($Killed.Count -eq 0) {
    Write-Host "  Nothing was running (or already stopped)." -ForegroundColor Yellow
}
else {
    Write-Host ("  Stopped {0} process(es): {1}" -f $Killed.Count, ($Killed -join ", ")) -ForegroundColor Green
}
Write-Host "Done."