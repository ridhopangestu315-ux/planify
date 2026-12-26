param(
    [string]$Mode = '',
    [string]$PhoneAddress = '',
    [switch]$SkipBuild,
    [switch]$SkipInstall
)

$ErrorActionPreference = 'Continue'
$AdbPath = 'C:\Users\ridho\AppData\Local\Android\Sdk\platform-tools\adb.exe'
$BackendRoot = 'C:\laragon\www\planify_api'
$ProjectRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
$PackageName = 'com.example.planify'
$ConfigDirectory = Join-Path $env:LOCALAPPDATA 'Planify'
$ConfigPath = Join-Path $ConfigDirectory 'start-planify.json'
$LocalHealthUrl = 'http://127.0.0.1/planify_api/api/health'
$ApkPath = Join-Path $ProjectRoot 'app\build\outputs\apk\debug\app-debug.apk'

function Write-Status {
    param([string]$State, [string]$Message)
    $color = switch ($State) { 'PASS' { 'Green' } 'FAIL' { 'Red' } default { 'Yellow' } }
    Write-Host "[$State] $Message" -ForegroundColor $color
}
function Stop-PlanifySetup {
    param([Parameter(Mandatory = $true)][string]$Message)
    Write-Status 'FAIL' $Message
    exit 1
}
function Set-PlanifyUsbReverse {
    param([Parameter(Mandatory = $true)][string]$DeviceId)

    $primaryResult = @(& $AdbPath -s $DeviceId reverse tcp:80 tcp:80 2>&1)
    if ($LASTEXITCODE -eq 0) {
        $primaryList = @(& $AdbPath -s $DeviceId reverse --list 2>&1)
        if ($LASTEXITCODE -eq 0 -and (($primaryList -join ' ') -match 'tcp:80\s+tcp:80')) {
            return 80
        }
        Stop-PlanifySetup "ADB Reverse tcp:80 berhasil dipanggil tetapi tidak terverifikasi pada $DeviceId."
    }

    $primaryError = $primaryResult -join ' '
    if ($primaryError -notmatch 'cannot bind listener: Permission denied') {
        Stop-PlanifySetup "ADB Reverse gagal pada $DeviceId. $primaryError"
    }

    Write-Status 'WARN' "Perangkat $DeviceId menolak bind port device 80; mencoba device 8080 menuju Apache port 80."
    $fallbackResult = @(& $AdbPath -s $DeviceId reverse tcp:8080 tcp:80 2>&1)
    if ($LASTEXITCODE -ne 0) {
        Stop-PlanifySetup "ADB Reverse fallback tcp:8080 -> tcp:80 gagal pada $DeviceId. $($fallbackResult -join ' ')"
    }

    $fallbackList = @(& $AdbPath -s $DeviceId reverse --list 2>&1)
    if ($LASTEXITCODE -ne 0 -or -not (($fallbackList -join ' ') -match 'tcp:8080\s+tcp:80')) {
        Stop-PlanifySetup "ADB Reverse fallback tcp:8080 -> tcp:80 belum terverifikasi pada $DeviceId."
    }
    Write-Status 'PASS' "ADB Reverse terverifikasi pada $($DeviceId): device tcp:8080 -> host tcp:80."
    return 8080
}
function Read-LocalConfig {
    if (-not (Test-Path -LiteralPath $ConfigPath -PathType Leaf)) { return [PSCustomObject]@{} }
    try { return (Get-Content -LiteralPath $ConfigPath -Raw | ConvertFrom-Json) }
    catch {
        Write-Status 'WARN' "Konfigurasi lokal rusak dan akan diminta ulang ($($_.Exception.GetType().Name))."
        return [PSCustomObject]@{}
    }
}
function Save-LocalConfig {
    param([string]$LastMode, [string]$SavedPhoneAddress, [string]$SavedLaptopAddress)
    try {
        if (-not (Test-Path -LiteralPath $ConfigDirectory -PathType Container)) {
            New-Item -Path $ConfigDirectory -ItemType Directory -Force | Out-Null
        }
        [ordered]@{
            LastMode = $LastMode
            PhoneAddress = $SavedPhoneAddress
            LaptopAddress = $SavedLaptopAddress
        } | ConvertTo-Json | Set-Content -LiteralPath $ConfigPath -Encoding UTF8
    } catch { Write-Status 'WARN' 'Konfigurasi lokal tidak dapat disimpan; pengaturan sesi ini tetap dipakai.' }
}
function Get-AdbRows {
    $output = @(& $AdbPath devices -l 2>&1)
    if ($LASTEXITCODE -ne 0) { Stop-PlanifySetup "Gagal membaca perangkat ADB. $($output -join ' ')" }
    $rows = @()
    foreach ($line in $output) {
        if ("$line" -match '^\s*(\S+)\s+(device|offline|unauthorized)\b') {
            $id = $Matches[1]
            $state = $Matches[2]
            $kind = if ($id -match '^emulator-') { 'EMULATOR' }
                elseif ($id -match ':\d+$|_adb-tls-connect\._tcp$|^adb-') { 'WIFI' }
                else { 'USB' }
            $rows += [PSCustomObject]@{ Id = $id; State = $state; Kind = $kind }
        }
    }
    return $rows
}
function Select-Candidate {
    param([array]$Candidates, [string]$Prompt)
    if ($Candidates.Count -eq 0) { return $null }
    if ($Candidates.Count -eq 1) { return $Candidates[0] }
    Write-Host $Prompt -ForegroundColor Yellow
    for ($i = 0; $i -lt $Candidates.Count; $i++) {
        Write-Host ("  {0}. {1} [{2}]" -f ($i + 1), $Candidates[$i].Id, $Candidates[$i].Kind)
    }
    $selection = Read-Host 'Pilih nomor perangkat'
    $number = 0
    if (-not [int]::TryParse($selection, [ref]$number) -or $number -lt 1 -or $number -gt $Candidates.Count) {
        Stop-PlanifySetup 'Pilihan perangkat tidak valid.'
    }
    return $Candidates[$number - 1]
}
function Get-MdnsEndpoints {
    $output = @(& $AdbPath mdns services 2>&1)
    if ($LASTEXITCODE -ne 0) { return @() }
    $items = @()
    foreach ($line in $output) {
        if ("$line" -match '^\s*(\S+)\s+_adb-tls-connect\._tcp\s+((?:\d{1,3}\.){3}\d{1,3}:\d+)\b') {
            $items += [PSCustomObject]@{ Id = $Matches[2]; State = 'discovered'; Kind = 'WIFI'; Service = $Matches[1] }
        }
    }
    return @($items | Sort-Object Id -Unique)
}
function Test-PhoneAddress {
    param([string]$Address)
    if ($Address -notmatch '^((?:\d{1,3}\.){3}\d{1,3}):(\d{1,5})$') { return $false }
    $parsedIp = $null
    if (-not [System.Net.IPAddress]::TryParse($Matches[1], [ref]$parsedIp)) { return $false }
    $port = [int]$Matches[2]
    return $parsedIp.AddressFamily -eq [System.Net.Sockets.AddressFamily]::InterNetwork -and
        $Matches[1] -ne '127.0.0.1' -and
        -not $Matches[1].StartsWith('169.254.') -and
        $port -ge 1 -and $port -le 65535
}
function Get-LaptopIPv4 {
    try {
        $configs = @(Get-NetIPConfiguration | Where-Object {
            $_.NetAdapter.Status -eq 'Up' -and $_.IPv4DefaultGateway -and
            $_.NetAdapter.InterfaceAlias -notmatch 'Virtual|VPN|Loopback|vEthernet|WSL|Docker|TAP|TUN|Hyper-V|VMware|VirtualBox' -and
            $_.NetAdapter.InterfaceDescription -notmatch 'Virtual|VPN|Loopback|vEthernet|WSL|Docker|TAP|TUN|Hyper-V|VMware|VirtualBox'
        })
    } catch { Stop-PlanifySetup "Tidak dapat memeriksa adapter jaringan ($($_.Exception.GetType().Name))." }
    $candidates = @()
    foreach ($network in $configs) {
        foreach ($address in $network.IPv4Address) {
            $ip = $address.IPAddress
            if ($ip -and $ip -ne '127.0.0.1' -and -not $ip.StartsWith('169.254.')) {
                $candidates += [PSCustomObject]@{
                    Address = $ip; Alias = $network.NetAdapter.InterfaceAlias
                    Description = $network.NetAdapter.InterfaceDescription
                    Gateway = ($network.IPv4DefaultGateway.NextHop -join ', ')
                }
            }
        }
    }
    $candidates = @($candidates | Sort-Object Address -Unique)
    if ($candidates.Count -eq 0) { Stop-PlanifySetup 'Tidak ada IPv4 LAN aktif dengan gateway. Sambungkan laptop dan HP ke Wi-Fi yang sama.' }
    if ($candidates.Count -eq 1) { return $candidates[0] }
    Write-Host 'Pilih IP LAN yang satu jaringan dengan HP:' -ForegroundColor Yellow
    for ($i = 0; $i -lt $candidates.Count; $i++) {
        Write-Host ("  {0}. {1} | {2} | gateway {3}" -f ($i + 1), $candidates[$i].Address, $candidates[$i].Alias, $candidates[$i].Gateway)
    }
    $selection = Read-Host 'Pilih nomor adapter'
    $number = 0
    if (-not [int]::TryParse($selection, [ref]$number) -or $number -lt 1 -or $number -gt $candidates.Count) {
        Stop-PlanifySetup 'Pilihan adapter tidak valid.'
    }
    return $candidates[$number - 1]
}
function Test-Health {
    param([string]$Url, [string]$Label)
    $ProgressPreference = 'SilentlyContinue'
    try {
        $response = Invoke-WebRequest -Uri $Url -Method Get -UseBasicParsing -TimeoutSec 10
        if ([int]$response.StatusCode -ne 200) {
            Write-Status 'FAIL' "Health $Label HTTP $([int]$response.StatusCode)"
            return $false
        }
        $data = $response.Content | ConvertFrom-Json
        if ($data.success -ne $true -or $data.status -ne 'healthy') {
            Write-Status 'FAIL' "Health $Label bukan healthy."
            return $false
        }
        Write-Status 'PASS' "Health $Label HTTP 200."
        return $true
    } catch {
        $status = ''
        if ($_.Exception.Response) { try { $status = " HTTP $([int]$_.Exception.Response.StatusCode)" } catch {} }
        Write-Status 'FAIL' "Health $Label gagal$status ($($_.Exception.GetType().Name))."
        return $false
    }
}
function Connect-WifiDevice {
    param([string]$Address)
    if (-not (Test-PhoneAddress $Address)) {
        Stop-PlanifySetup "Alamat Wi-Fi tidak valid: $Address. Gunakan IP_HP:PORT_DEBUG, bukan pairing port."
    }
    $connect = @(& $AdbPath connect $Address 2>&1)
    if ($LASTEXITCODE -ne 0 -or ($connect -join ' ') -match 'failed|cannot connect') {
        Stop-PlanifySetup 'adb connect gagal. Untuk uji Wi-Fi murni, lepaskan kabel USB; periksa IP:port debugging, pairing, dan jaringan yang sama.'
    }
    $rows = @(Get-AdbRows)
    $connected = @($rows | Where-Object { $_.Id -eq $Address -and $_.State -eq 'device' } | Select-Object -First 1)
    if (-not $connected) { Stop-PlanifySetup 'Koneksi Wi-Fi belum berstatus device. Periksa status unauthorized/offline dan izin pada HP.' }
    return $connected[0]
}

Write-Host ''
Write-Host 'PLANIFY DEBUG STARTER' -ForegroundColor Cyan
Write-Host ''
$config = Read-LocalConfig
if ([string]::IsNullOrWhiteSpace($Mode)) {
    Write-Host 'Pilih metode koneksi:'
    Write-Host '  1. USB (ADB Reverse)'
    Write-Host '  2. WIFI (Wireless Debugging)'
    Write-Host '  3. AUTO (USB > Wi-Fi > Emulator)'
    $choice = Read-Host 'Pilihan [1-3]'
    $Mode = switch ($choice) { '1' { 'USB' } '2' { 'WIFI' } '3' { 'AUTO' } default { '' } }
}
$Mode = $Mode.ToUpperInvariant()
if ($Mode -notin @('USB', 'WIFI', 'AUTO')) { Stop-PlanifySetup 'Mode harus USB, WIFI, atau AUTO.' }

if (-not (Test-Path -LiteralPath $BackendRoot -PathType Container)) { Stop-PlanifySetup "Folder backend tidak ditemukan: $BackendRoot" }
Write-Status 'PASS' 'Folder backend ditemukan.'
$apache = @(Get-Process -Name 'httpd' -ErrorAction SilentlyContinue)
if ($apache.Count -eq 0) { Stop-PlanifySetup 'Apache Laragon belum berjalan. Jalankan Apache dari Laragon.' }
Write-Status 'PASS' "Apache berjalan ($($apache.Count) proses)."
$mysql = @(Get-Process -Name 'mysqld' -ErrorAction SilentlyContinue)
if ($mysql.Count -eq 0) { Stop-PlanifySetup 'MySQL/MariaDB Laragon belum berjalan. Jalankan service database.' }
Write-Status 'PASS' "MySQL/MariaDB berjalan ($($mysql.Count) proses)."
if (-not (Test-Path -LiteralPath $AdbPath -PathType Leaf)) { Stop-PlanifySetup "ADB tidak ditemukan: $AdbPath" }
Write-Status 'PASS' 'ADB ditemukan.'
$adbStart = @(& $AdbPath start-server 2>&1)
if ($LASTEXITCODE -ne 0) { Stop-PlanifySetup "ADB server gagal: $($adbStart -join ' ')" }
Write-Status 'PASS' 'ADB server berjalan.'

$rows = @(Get-AdbRows)
$usbDevices = @($rows | Where-Object { $_.Kind -eq 'USB' -and $_.State -eq 'device' })
$wifiDevices = @($rows | Where-Object { $_.Kind -eq 'WIFI' -and $_.State -eq 'device' })
$emulators = @($rows | Where-Object { $_.Kind -eq 'EMULATOR' -and $_.State -eq 'device' })
$mdnsEndpoints = @(Get-MdnsEndpoints)
$selected = $null
$resolvedMode = ''
$phoneAddressToSave = "$($config.PhoneAddress)"
$laptopAddressToSave = ''
$baseUrl = ''
$gradleTarget = ''

if ($Mode -eq 'USB') {
    $selected = Select-Candidate $usbDevices 'Pilih perangkat USB.'
    if (-not $selected) { Stop-PlanifySetup 'Tidak ada HP USB berstatus device. Sambungkan kabel, aktifkan USB Debugging, dan otorisasi komputer.' }
    $reversePort = Set-PlanifyUsbReverse -DeviceId $selected.Id
    Write-Status 'PASS' "USB $($selected.Id), ADB Reverse device tcp:$reversePort -> host tcp:80."
    $resolvedMode = 'USB'
    $baseUrl = if ($reversePort -eq 80) { 'http://127.0.0.1/planify_api/' } else { "http://127.0.0.1:$reversePort/planify_api/" }
    $gradleTarget = 'device'
} elseif ($Mode -eq 'WIFI') {
    $preferredAddress = $PhoneAddress
    if ([string]::IsNullOrWhiteSpace($preferredAddress)) { $preferredAddress = "$($config.PhoneAddress)" }
    $selected = @($wifiDevices | Where-Object { $_.Id -eq $preferredAddress } | Select-Object -First 1)
    if (-not $selected -and $wifiDevices.Count -gt 0) {
        $selected = Select-Candidate $wifiDevices 'Pilih perangkat Wireless Debugging.'
    }
    if (-not $selected) {
        $address = $preferredAddress
        if ([string]::IsNullOrWhiteSpace($address)) { $address = "$($config.PhoneAddress)" }
        if ([string]::IsNullOrWhiteSpace($address)) {
            if ($mdnsEndpoints.Count -gt 1) {
                $chosen = Select-Candidate $mdnsEndpoints 'Pilih endpoint Wireless Debugging yang terpair.'
                $address = $chosen.Id
            } elseif ($mdnsEndpoints.Count -eq 1) {
                $address = $mdnsEndpoints[0].Id
                Write-Status 'INFO' "Endpoint terpair ditemukan: $address"
            } else {
                Write-Host 'Pairing dilakukan manual pada HP; masukkan IP:port debugging utama, bukan pairing port.' -ForegroundColor Yellow
                $address = Read-Host 'IP_HP:PORT_DEBUG'
            }
        }
        $selected = Connect-WifiDevice $address
        $phoneAddressToSave = $address
    } else {
        Write-Status 'PASS' "Wireless Debugging terhubung: $($selected.Id)."
        if ($selected.Id -match '^\d{1,3}(?:\.\d{1,3}){3}:\d+$') { $phoneAddressToSave = $selected.Id }
        elseif ($mdnsEndpoints.Count -eq 1) { $phoneAddressToSave = $mdnsEndpoints[0].Id }
    }
    # Remove only Planify USB reverse mappings before switching to Wi-Fi mode.
    $removedReverse = $false
    foreach ($devicePort in @(80, 8080)) {
        $existingReverse = @(& $AdbPath -s $selected.Id reverse --list 2>&1)
        if (($existingReverse -join ' ') -match ("tcp:{0}\s+tcp:80" -f $devicePort)) {
            $removeReverse = @(& $AdbPath -s $selected.Id reverse --remove "tcp:$devicePort" 2>&1)
            if ($LASTEXITCODE -ne 0) { Stop-PlanifySetup "Gagal menghapus reverse mapping tcp:$devicePort lama pada mode Wi-Fi." }
            $existingReverse = @(& $AdbPath -s $selected.Id reverse --list 2>&1)
            if (($existingReverse -join ' ') -match ("tcp:{0}\s+tcp:80" -f $devicePort)) {
                Stop-PlanifySetup "Reverse mapping tcp:$devicePort masih aktif; Wi-Fi mode dihentikan."
            }
            $removedReverse = $true
        }
    }
    if ($removedReverse) { Write-Status 'PASS' 'Reverse mapping USB Planify dihapus; Wi-Fi memakai IP LAN.' }
    $resolvedMode = 'WIFI'; $laptop = Get-LaptopIPv4
    $laptopAddressToSave = $laptop.Address
    $baseUrl = "http://$($laptop.Address)/planify_api/"; $gradleTarget = 'device'
} else {
    if ($usbDevices.Count -gt 0) {
        $selected = Select-Candidate $usbDevices 'Beberapa HP USB tersedia.'
        $reversePort = Set-PlanifyUsbReverse -DeviceId $selected.Id
        Write-Status 'PASS' "AUTO memilih USB $($selected.Id), reverse device tcp:$reversePort -> host tcp:80."
        $resolvedMode = 'USB'
        $baseUrl = if ($reversePort -eq 80) { 'http://127.0.0.1/planify_api/' } else { "http://127.0.0.1:$reversePort/planify_api/" }
        $gradleTarget = 'device'
    } elseif ($wifiDevices.Count -gt 0) {
        $savedAddress = "$($config.PhoneAddress)"
        $selected = @($wifiDevices | Where-Object { $_.Id -eq $savedAddress } | Select-Object -First 1)
        if (-not $selected) { $selected = Select-Candidate $wifiDevices 'Beberapa HP Wi-Fi tersedia.' }
        Write-Status 'PASS' "AUTO memilih Wi-Fi $($selected.Id), tanpa ADB Reverse."
        if ($selected.Id -match '^\d{1,3}(?:\.\d{1,3}){3}:\d+$') { $phoneAddressToSave = $selected.Id }
        elseif ($mdnsEndpoints.Count -eq 1) { $phoneAddressToSave = $mdnsEndpoints[0].Id }
        $resolvedMode = 'WIFI'; $laptop = Get-LaptopIPv4
        $laptopAddressToSave = $laptop.Address
        $baseUrl = "http://$($laptop.Address)/planify_api/"; $gradleTarget = 'device'
    } elseif (-not [string]::IsNullOrWhiteSpace($PhoneAddress) -or
        -not [string]::IsNullOrWhiteSpace("$($config.PhoneAddress)") -or $mdnsEndpoints.Count -gt 0) {
        $address = $PhoneAddress
        if ([string]::IsNullOrWhiteSpace($address)) { $address = "$($config.PhoneAddress)" }
        if ([string]::IsNullOrWhiteSpace($address)) {
            if ($mdnsEndpoints.Count -gt 1) { $address = (Select-Candidate $mdnsEndpoints 'Pilih endpoint Wireless Debugging yang terpair.').Id }
            else { $address = $mdnsEndpoints[0].Id }
        }
        $selected = Connect-WifiDevice $address
        Write-Status 'PASS' "AUTO menyambungkan Wi-Fi $($selected.Id), tanpa ADB Reverse."
        $phoneAddressToSave = $address; $resolvedMode = 'WIFI'; $laptop = Get-LaptopIPv4
        $laptopAddressToSave = $laptop.Address
        $baseUrl = "http://$($laptop.Address)/planify_api/"; $gradleTarget = 'device'
    } elseif ($emulators.Count -gt 0) {
        $selected = Select-Candidate $emulators 'Beberapa emulator tersedia.'
        Write-Status 'PASS' "AUTO memilih emulator $($selected.Id)."
        $resolvedMode = 'EMULATOR'; $baseUrl = 'http://10.0.2.2/planify_api/'; $gradleTarget = 'emulator'
    } else {
        Stop-PlanifySetup 'Tidak ada perangkat USB, Wi-Fi, atau emulator berstatus device. Pair HP manual dahulu atau mulai emulator.'
    }
}
if (-not $selected -or $selected.State -ne 'device') { Stop-PlanifySetup "Target ADB tidak berstatus device: $($selected.Id)." }

if (-not (Test-Health $LocalHealthUrl 'laptop localhost')) {
    Stop-PlanifySetup 'API lokal gagal. Pastikan Apache, PHP, MySQL, dan router aktif.'
}
if ($resolvedMode -eq 'WIFI') {
    $lanHealthUrl = "http://$laptopAddressToSave/planify_api/api/health"
    if (-not (Test-Health $lanHealthUrl 'IP LAN laptop')) {
        Stop-PlanifySetup 'Akses LAN gagal. Periksa Firewall Private, Apache binding, dan jaringan yang sama; script tidak mengubah firewall.'
    }
    Write-Host "Health untuk browser HP: $lanHealthUrl" -ForegroundColor Cyan
}

Write-Host ''
Write-Host "Mode    : $resolvedMode"
Write-Host "Serial  : $($selected.Id)"
if ($resolvedMode -eq 'WIFI') { Write-Host "Laptop  : $laptopAddressToSave" }
Write-Host "Backend : $baseUrl"
Write-Host "Health  : $($baseUrl.TrimEnd('/'))/api/health"
Write-Host ''
Save-LocalConfig $resolvedMode $phoneAddressToSave $laptopAddressToSave

if (-not $SkipBuild) {
    $gradleArgs = @(':app:assembleDebug', "-PplanifyApiTarget=$gradleTarget")
    if ($gradleTarget -eq 'device') { $gradleArgs += "-PplanifyDeviceApiBaseUrl=$baseUrl" }
    Write-Host "Build Base URL: $baseUrl" -ForegroundColor Cyan
    Push-Location $ProjectRoot
    try {
        & (Join-Path $ProjectRoot 'gradlew.bat') @gradleArgs
        if ($LASTEXITCODE -ne 0) { Stop-PlanifySetup "assembleDebug gagal ($LASTEXITCODE)." }
    } finally { Pop-Location }
    Write-Status 'PASS' "APK dibangun untuk $resolvedMode."
} else {
    $buildConfigPath = Join-Path $ProjectRoot 'app\build\generated\source\buildConfig\debug\com\example\planify\BuildConfig.java'
    if (-not (Test-Path $buildConfigPath) -or -not (Select-String -Path $buildConfigPath -SimpleMatch $baseUrl -Quiet)) {
        Stop-PlanifySetup 'BuildConfig tidak cocok. Jalankan tanpa -SkipBuild.'
    }
    Write-Status 'PASS' 'BuildConfig cocok dengan mode terpilih.'
}
if (-not $SkipInstall) {
    if (-not (Test-Path -LiteralPath $ApkPath -PathType Leaf)) { Stop-PlanifySetup "APK tidak ditemukan: $ApkPath" }
    $freshRows = @(Get-AdbRows)
    if (-not @($freshRows | Where-Object { $_.Id -eq $selected.Id -and $_.State -eq 'device' })) {
        Stop-PlanifySetup "Perangkat $($selected.Id) terputus saat build. Script tidak mengganti mode; sambungkan kembali lalu jalankan ulang."
    }
    $install = @(& $AdbPath -s $selected.Id install -r $ApkPath 2>&1)
    if ($LASTEXITCODE -ne 0 -or ($install -join ' ') -notmatch 'Success') {
        Stop-PlanifySetup "Install -r gagal; data tidak dihapus. $($install -join ' ')"
    }
    Write-Status 'PASS' 'APK diperbarui dengan install -r, data aplikasi dipertahankan.'
    & $AdbPath -s $selected.Id shell am force-stop $PackageName 2>&1 | Out-Null
    $launch = @(& $AdbPath -s $selected.Id shell am start -n "$PackageName/.AktivitasPembuka" 2>&1)
    if ($LASTEXITCODE -ne 0) { Stop-PlanifySetup "Aplikasi gagal diluncurkan. $($launch -join ' ')" }
    Write-Status 'PASS' 'Aplikasi diluncurkan pada target terpilih.'
} else { Write-Status 'WARN' 'Install dan peluncuran dilewati.' }

Write-Host ''
Write-Status 'PASS' 'Startup Planify siap.'
