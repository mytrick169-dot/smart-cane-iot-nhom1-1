$ErrorActionPreference = "Continue"
Start-Transcript -Path (Join-Path $PSScriptRoot "last-hotspot-run.log") -Force | Out-Null

try {
    Write-Host "=================================================================" -ForegroundColor Cyan
    Write-Host "  SMART CANE CARE - NHOM 1.1 - LAPTOP HOTSPOT (192.168.137.1)" -ForegroundColor Cyan
    Write-Host "  On dinh 100% - KHONG bao gio tu tat Hotspot!" -ForegroundColor Cyan
    Write-Host "=================================================================" -ForegroundColor Cyan
    Write-Host ""

    # 1. Tat moi cua so Watchdog cu dang chay ngam + don sach IP phu 10.152.164.3
    Get-CimInstance Win32_Process -Filter "Name='powershell.exe'" -ErrorAction SilentlyContinue |
        Where-Object { $_.ProcessId -ne $PID -and $_.CommandLine -like "*Start-Laptop-Hotspot-Demo.ps1*" } |
        ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }
    Remove-NetIPAddress -IPAddress "10.152.164.3" -PolicyStore PersistentStore -Confirm:$false -ErrorAction SilentlyContinue
    Remove-NetIPAddress -IPAddress "10.152.164.3" -PolicyStore ActiveStore -Confirm:$false -ErrorAction SilentlyContinue

    # 2. Kiem tra Mobile Hotspot dang ON (mac dinh goc Windows: 192.168.137.1)
    $hsIp = Get-NetIPAddress -IPAddress "192.168.137.1" -AddressFamily IPv4 -ErrorAction SilentlyContinue | Select-Object -First 1
    if (-not $hsIp) {
        Write-Host "[1/4] HAY GAT NUT 'Mobile hotspot' (msi mobile / duygiang05, 2.4 GHz) SANG ON..." -ForegroundColor Yellow
        Start-Process "ms-settings:network-mobilehotspot"
        for ($i = 0; $i -lt 45; $i++) {
            Start-Sleep -Seconds 1
            $hsIp = Get-NetIPAddress -IPAddress "192.168.137.1" -AddressFamily IPv4 -ErrorAction SilentlyContinue | Select-Object -First 1
            if ($hsIp) { break }
        }
    }
    if (-not $hsIp) {
        Write-Host "[LOI] Chua thay Mobile Hotspot ON sau 45s. Hay bat Mobile hotspot roi chay lai!" -ForegroundColor Red
        return
    }
    Write-Host "[1/4] Mobile Hotspot ON on dinh tren '$($hsIp.InterfaceAlias)' (192.168.137.1)." -ForegroundColor Green

    # 3. Dam bao 1 Mosquitto Broker duy nhat mo 0.0.0.0:1883 + mo Firewall 1883/8081
    Write-Host "[2/4] Kiem tra Mosquitto (0.0.0.0:1883) & Firewall (1883, 8081)..." -ForegroundColor Cyan
    $mosqConf = "C:\Program Files\mosquitto\mosquitto.conf"
    if (Test-Path $mosqConf) {
        $confText = Get-Content -Path $mosqConf -Raw
        if ($confText -notmatch "(?m)^\s*listener\s+1883\s+0\.0\.0\.0") {
            Add-Content -Path $mosqConf -Value "`r`n# Smart Cane Care - Nhom 1.1 Demo LAN`r`nlistener 1883 0.0.0.0`r`nallow_anonymous true"
        }
    }
    $svc = Get-Service -Name "mosquitto" -ErrorAction SilentlyContinue
    if (-not $svc -or $svc.Status -ne "Running") {
        Start-Service -Name "mosquitto" -ErrorAction SilentlyContinue
        Start-Sleep -Seconds 1
    }
    netsh advfirewall firewall delete rule name="SmartCane Demo 8081-1883" 2>$null | Out-Null
    netsh advfirewall firewall add rule name="SmartCane Demo 8081-1883" dir=in action=allow protocol=TCP localport=1883,8081 profile=any | Out-Null
    Write-Host "      Mosquitto: $((Get-Service mosquitto).Status) | Firewall: DA MO" -ForegroundColor Green

    # 4. Kiem tra / khoi dong Backend Spring Boot (cong 8081)
    $existingBackend = Get-NetTCPConnection -LocalPort 8081 -State Listen -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($existingBackend) {
        Write-Host "[3/4] Backend Spring Boot da dang chay san tren cong 8081 (PID: $($existingBackend.OwningProcess))." -ForegroundColor Green
    } else {
        Write-Host "[3/4] Dang khoi dong Backend Spring Boot (cong 8081)..." -ForegroundColor Cyan
        $repoRoot = Split-Path -Parent $PSScriptRoot
        Start-Process powershell -WorkingDirectory $repoRoot -ArgumentList @(
            "-NoExit",
            "-Command",
            "`$env:MQTT_URL='tcp://127.0.0.1:1883'; `$env:MQTT_CLIENT_ID='smartcane-nhom11'; Write-Host 'Dang khoi dong Smart Cane Care Backend (Nhom 1.1)...' -ForegroundColor Cyan; mvn -f backend/pom.xml spring-boot:run '-Dspring-boot.run.profiles=local'"
        )
    }

    # 5. Nghe tin hieu LIVE tu gay ESP32 tren 192.168.137.1:1883
    Write-Host "[4/4] Dang nghe du lieu LIVE tu gay ESP32 tren 192.168.137.1:1883 (toi da 12s)..." -ForegroundColor Cyan
    $mosqSub = "C:\Program Files\mosquitto\mosquitto_sub.exe"
    if (Test-Path $mosqSub) {
        $msg = & $mosqSub -h 127.0.0.1 -p 1883 -t "smartcane/cane-01/telemetry" -C 1 -W 12 -v 2>$null
        if ($msg) {
            Write-Host ""
            Write-Host ">>> THANH CONG 100%! GAY ESP32 DANG GUI DU LIEU LIVE! <<<" -ForegroundColor Green
            Write-Host $msg -ForegroundColor White
        } else {
            Write-Host "[LUU Y] Chua thay telemetry trong 12s -> Hay bat nguon / bam nut RESET (EN) tren gay ESP32!" -ForegroundColor Yellow
        }
    }

    Write-Host ""
    Write-Host "=================================================================" -ForegroundColor Green
    Write-Host "  SAN SANG! TREN APP DIEN THOAI (da noi Wi-Fi msi mobile, TAT 4G):" -ForegroundColor Green
    Write-Host "  - Backend URL: http://192.168.137.1:8081" -ForegroundColor Yellow
    Write-Host "  - Bam 'Luu & Ket Noi LIVE' -> Di chuyen gay xem so truot cuc muot!" -ForegroundColor White
    Write-Host "=================================================================" -ForegroundColor Green
} catch {
    Write-Host "[LOI] $_" -ForegroundColor Red
} finally {
    Stop-Transcript | Out-Null
    Write-Host ""
    Read-Host "Nhan Enter de dong cua so nay"
}
