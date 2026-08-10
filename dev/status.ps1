[CmdletBinding()]
param()

$runtimeRoot = Join-Path $PSScriptRoot '.runtime'

function Show-ServiceStatus([string]$Name, [int]$Port) {
	$pidFile = Join-Path $runtimeRoot "$Name.pid"
	$recordedId = if (Test-Path -LiteralPath $pidFile) { Get-Content -LiteralPath $pidFile } else { 'not recorded' }
	$listener = Get-NetTCPConnection -State Listen -LocalPort $Port -ErrorAction SilentlyContinue | Select-Object -First 1
	$status = if ($null -eq $listener) { 'stopped' } else { "listening (PID $($listener.OwningProcess))" }
	Write-Host "$Name : $status; recorded PID: $recordedId"
}

Show-ServiceStatus 'openems' 8085
Show-ServiceStatus 'frontend' 5173
