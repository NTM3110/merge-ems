[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$runtimeRoot = Join-Path $PSScriptRoot '.runtime'

function Stop-RecordedProcess([string]$Name) {
	$pidFile = Join-Path $runtimeRoot "$Name.pid"
	if (-not (Test-Path -LiteralPath $pidFile)) {
		Write-Host "$Name is not recorded as running."
		return
	}
	$processId = [int](Get-Content -LiteralPath $pidFile)
	$process = Get-Process -Id $processId -ErrorAction SilentlyContinue
	if ($null -ne $process) {
		& taskkill.exe /PID $processId /T /F *> $null
		Write-Host "Stopped $Name (PID $processId)."
	} else {
		Write-Host "$Name was already stopped."
	}
	Remove-Item -LiteralPath $pidFile -Force
}

Stop-RecordedProcess 'frontend'
Stop-RecordedProcess 'openems'
