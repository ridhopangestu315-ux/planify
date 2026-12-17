# Planify local Android connection bootstrap (ADB Reverse)
$ErrorActionPreference = 'Stop'

$AdbPath = 'C:\Users\ridho\AppData\Local\Android\Sdk\platform-tools\adb.exe'
$BackendRoot = 'C:\laragon\www\planify_api'
$HealthUrl = 'http://127.0.0.1/planify_api/api/health'

function Stop-PlanifySetup {
    param([Parameter(Mandatory = $true)][string]$Message)
    Write-Host "[GAGAL] $Message" -ForegroundColor Red
    exit 1
}

Write-Host 'Memeriksa layanan Laragon...' -ForegroundColor Cyan

if (-not (Test-Path -LiteralPath $BackendRoot -PathType Container)) {
    Stop-PlanifySetup "Folder backend tidak ditemukan: $BackendRoot"
}

$ApacheProcesses = @(Get-Process -Name 'httpd' -ErrorAction SilentlyContinue)
if ($ApacheProcesses.Count -eq 0) {
    Stop-PlanifySetup 'Apache Laragon belum berjalan. Jalankan Apache dari Laragon, lalu ulangi script ini.'
}
Write-Host "[OK] Apache terdeteksi (httpd.exe, $($ApacheProcesses.Count) proses)." -ForegroundColor Green

$MySqlProcesses = @(Get-Process -Name 'mysqld' -ErrorAction SilentlyContinue)
if ($MySqlProcesses.Count -eq 0) {
    Stop-PlanifySetup 'MySQL Laragon belum berjalan. Jalankan MySQL dari Laragon, lalu ulangi script ini.'
}
Write-Host "[OK] MySQL terdeteksi (mysqld.exe, $($MySqlProcesses.Count) proses)." -ForegroundColor Green

if (-not (Test-Path -LiteralPath $AdbPath -PathType Leaf)) {
    Stop-PlanifySetup "ADB tidak ditemukan di lokasi yang diharapkan: $AdbPath"
}
Write-Host "[OK] ADB ditemukan: $AdbPath" -ForegroundColor Green

try {
    $AdbStartOutput = & $AdbPath start-server 2>&1
    if ($LASTEXITCODE -ne 0) {
        Stop-PlanifySetup "Gagal menjalankan ADB server. $($AdbStartOutput -join ' ')"
    }

    $DeviceOutput = @(& $AdbPath devices -l 2>&1)
    if ($LASTEXITCODE -ne 0) {
        Stop-PlanifySetup "Gagal membaca daftar perangkat ADB. $($DeviceOutput -join ' ')"
    }
} catch {
    Stop-PlanifySetup "Perintah ADB gagal: $($_.Exception.Message)"
}

$ConnectedDevices = @(
    $DeviceOutput | ForEach-Object {
        if ($_ -match '^\s*(\S+)\s+device(?:\s|$)') { $Matches[1] }
    }
)

if ($ConnectedDevices.Count -eq 0) {
    Write-Host ($DeviceOutput -join [Environment]::NewLine)
    Stop-PlanifySetup 'Tidak ada HP berstatus device. Sambungkan USB, aktifkan USB Debugging, terima dialog otorisasi pada HP, lalu jalankan ulang script.'
}
if ($ConnectedDevices.Count -gt 1) {
    Write-Host ($DeviceOutput -join [Environment]::NewLine)
    Stop-PlanifySetup 'Lebih dari satu perangkat berstatus device. Lepaskan perangkat lain agar script memilih perangkat dengan aman.'
}

$DeviceId = $ConnectedDevices[0]
Write-Host "[OK] Perangkat Android terdeteksi: $DeviceId (status device)." -ForegroundColor Green

$ReverseOutput = & $AdbPath -s $DeviceId reverse tcp:80 tcp:80 2>&1
if ($LASTEXITCODE -ne 0) {
    Stop-PlanifySetup "Gagal mengaktifkan ADB Reverse. $($ReverseOutput -join ' ')"
}

$ReverseList = @(& $AdbPath -s $DeviceId reverse --list 2>&1)
if ($LASTEXITCODE -ne 0 -or -not (($ReverseList -join ' ') -match 'tcp:80\s+tcp:80')) {
    Write-Host ($ReverseList -join [Environment]::NewLine)
    Stop-PlanifySetup 'ADB Reverse belum terverifikasi. Pastikan perangkat mengizinkan USB Debugging.'
}
Write-Host '[OK] ADB Reverse aktif: tcp:80 -> tcp:80.' -ForegroundColor Green

Write-Host "Menguji health check: $HealthUrl" -ForegroundColor Cyan
try {
    $HealthResponse = Invoke-WebRequest -UseBasicParsing -Uri $HealthUrl -TimeoutSec 10
    $HttpStatus = [int]$HealthResponse.StatusCode
    Write-Host "HTTP status: $HttpStatus"

    if ($HttpStatus -ne 200) {
        Stop-PlanifySetup "Health check mengembalikan HTTP $HttpStatus."
    }

    $HealthData = $HealthResponse.Content | ConvertFrom-Json
    Write-Host "Respons health: $($HealthResponse.Content)"

    if ($HealthData.success -ne $true -or $HealthData.status -ne 'healthy') {
        Stop-PlanifySetup 'Health check merespons, tetapi status aplikasi belum healthy.'
    }
    if ($HealthData.PSObject.Properties.Name -contains 'database' -and $HealthData.database -ne 'connected') {
        Stop-PlanifySetup 'API hidup, tetapi koneksi database belum terverifikasi.'
    }
} catch {
    if ($_.Exception.Response) {
        try {
            $HttpStatus = [int]$_.Exception.Response.StatusCode
            Write-Host "HTTP status: $HttpStatus"
        } catch {
            # Tidak semua exception menyediakan HTTP status.
        }
    }
    Stop-PlanifySetup "Health check gagal diakses: $($_.Exception.Message)"
}

Write-Host ''
Write-Host '[SUKSES] Apache, MySQL, ADB, perangkat Android, ADB Reverse, dan health check Planify siap.' -ForegroundColor Green
