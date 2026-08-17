[CmdletBinding()]
param(
	[switch]$SkipBackendBuild,
	[switch]$InstallFrontendDependencies
)

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest

$workspaceRoot = Split-Path -Parent $PSScriptRoot
$backendRoot = Join-Path $workspaceRoot 'maxiems'
$frontendRoot = Join-Path $workspaceRoot 'maxicom-bms-svelte'
$runtimeRoot = Join-Path $PSScriptRoot '.runtime'
$edgeLog = Join-Path $runtimeRoot 'openems.stdout.log'
$edgeErrorLog = Join-Path $runtimeRoot 'openems.stderr.log'
$frontendLog = Join-Path $runtimeRoot 'frontend.stdout.log'
$frontendErrorLog = Join-Path $runtimeRoot 'frontend.stderr.log'

function Get-ListeningProcessId([int]$Port) {
	$listener = Get-NetTCPConnection -State Listen -LocalPort $Port -ErrorAction SilentlyContinue |
		Select-Object -First 1
	if ($null -eq $listener) { return $null }
	return $listener.OwningProcess
}

function Assert-PortAvailable([int]$Port, [string]$Service) {
	$processId = Get-ListeningProcessId $Port
	if ($null -ne $processId) {
		$process = Get-Process -Id $processId -ErrorAction SilentlyContinue
		$name = if ($null -eq $process) { 'unknown process' } else { $process.ProcessName }
		throw "$Service cannot start: port $Port is already in use by $name (PID $processId). Run .\dev\stop.ps1 if it is a previous development instance."
	}
}

function Wait-ForPort([int]$Port, [string]$Service, [int]$TimeoutSeconds) {
	$deadline = (Get-Date).AddSeconds($TimeoutSeconds)
	while ((Get-Date) -lt $deadline) {
		if ($null -ne (Get-ListeningProcessId $Port)) { return }
		Start-Sleep -Milliseconds 500
	}
	throw "$Service did not open port $Port within $TimeoutSeconds seconds. Check the logs under $runtimeRoot."
}

function Stop-ProcessTree([int]$ProcessId) {
	if (Get-Process -Id $ProcessId -ErrorAction SilentlyContinue) {
		& taskkill.exe /PID $ProcessId /T /F *> $null
	}
}

if (-not (Test-Path -LiteralPath $backendRoot)) { throw "OpenEMS source was not found: $backendRoot" }
if (-not (Test-Path -LiteralPath $frontendRoot)) { throw "Svelte source was not found: $frontendRoot" }
if (-not (Get-Command java -ErrorAction SilentlyContinue)) { throw 'Java is required. Install/configure JDK 21 and put java on PATH.' }
if (-not (Get-Command npm.cmd -ErrorAction SilentlyContinue)) { throw 'Node.js/npm is required. Install Node.js and put npm on PATH.' }

New-Item -ItemType Directory -Path $runtimeRoot -Force | Out-Null
Assert-PortAvailable 8085 'OpenEMS Edge'
Assert-PortAvailable 5173 'Svelte frontend'

if (-not $SkipBackendBuild) {
	Write-Host 'Building OpenEMS Edge…'
	Push-Location $backendRoot
	try {
		& '.\gradlew.bat' buildEdge --console=plain
		if ($LASTEXITCODE -ne 0) { throw "OpenEMS Edge build failed with exit code $LASTEXITCODE." }
	} finally {
		Pop-Location
	}
}

$edgeJar = Join-Path $backendRoot 'build\openems-edge.jar'
if (-not (Test-Path -LiteralPath $edgeJar)) {
	$edgeJar = Join-Path $backendRoot 'io.openems.edge.application\generated\distributions\executable\EdgeApp.jar'
}
if (-not (Test-Path -LiteralPath $edgeJar)) {
	throw 'No OpenEMS Edge executable was found. Run .\dev\start.ps1 without -SkipBackendBuild.'
}

if ($InstallFrontendDependencies -or -not (Test-Path -LiteralPath (Join-Path $frontendRoot 'node_modules'))) {
	Write-Host 'Installing Svelte dependencies…'
	Push-Location $frontendRoot
	try {
		& npm.cmd ci
		if ($LASTEXITCODE -ne 0) { throw "npm ci failed with exit code $LASTEXITCODE." }
	} finally {
		Pop-Location
	}
}

$configDirectory = Join-Path $backendRoot 'config'
Write-Host "Starting OpenEMS Edge from $edgeJar"
$edgeArguments = @("-Dfelix.cm.dir=$configDirectory", '-jar', $edgeJar)
$edge = Start-Process -FilePath 'java' -WorkingDirectory $backendRoot -PassThru -WindowStyle Hidden -ArgumentList $edgeArguments -RedirectStandardOutput $edgeLog -RedirectStandardError $edgeErrorLog

try {
	Wait-ForPort 8085 'OpenEMS Edge' 45
	(Get-ListeningProcessId 8085) | Set-Content -LiteralPath (Join-Path $runtimeRoot 'openems.pid') -NoNewline
	Write-Host 'Starting Svelte development server…'
	$frontendArguments = @('run', 'dev', '--', '--host', '127.0.0.1', '--port', '5173', '--strictPort')
	$frontend = Start-Process -FilePath 'npm.cmd' -WorkingDirectory $frontendRoot -PassThru -WindowStyle Hidden -ArgumentList $frontendArguments -RedirectStandardOutput $frontendLog -RedirectStandardError $frontendErrorLog
	Wait-ForPort 5173 'Svelte frontend' 30
	(Get-ListeningProcessId 5173) | Set-Content -LiteralPath (Join-Path $runtimeRoot 'frontend.pid') -NoNewline
} catch {
	if (Test-Path -LiteralPath (Join-Path $runtimeRoot 'frontend.pid')) {
		$frontendId = [int](Get-Content -LiteralPath (Join-Path $runtimeRoot 'frontend.pid'))
		Stop-ProcessTree $frontendId
		Remove-Item -LiteralPath (Join-Path $runtimeRoot 'frontend.pid') -Force
	}
	Stop-ProcessTree $edge.Id
	$edgeListenerId = Get-ListeningProcessId 8085
	if ($null -ne $edgeListenerId) { Stop-ProcessTree $edgeListenerId }
	Remove-Item -LiteralPath (Join-Path $runtimeRoot 'openems.pid') -Force -ErrorAction SilentlyContinue
	throw
}

Write-Host ''
Write-Host 'MaxiEMS BMS development environment is running.' -ForegroundColor Green
Write-Host 'Frontend: http://127.0.0.1:5173/login'
Write-Host 'OpenEMS BMS WebSocket: ws://127.0.0.1:8085'
Write-Host "Logs: $runtimeRoot"
Write-Host 'Stop: .\dev\stop.ps1'
