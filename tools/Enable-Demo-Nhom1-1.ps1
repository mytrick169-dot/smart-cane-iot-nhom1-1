$ErrorActionPreference = "Continue"
Start-Transcript -Path (Join-Path $PSScriptRoot "last-run.log") -Force | Out-Null

try {
    Write-Host "==========================================================" -ForegroundColor Cyan
    Write-Host "   SMART CANE CARE - NHOM 1.1 - BAT CHE DO DEMO LIVE" -ForegroundColor Cyan
    Write-Host "==========================================================" -ForegroundColor Cyan
    Write-Host ""

    # 1. Kiem tra Wi-Fi hien tai
    $wlanInfo = netsh wlan show interfaces
    $ssidLine = $wlanInfo | Select-String -Pattern "^\s*SSID\s*:\s*(.+)$" | Select-Object -First 1
    $ssid = if ($ssidLine) { $ssidLine.Matches[0].Groups[1].Value.Trim() } else { "" }

    if ($ssid -ne "msi mobile") {
        Write-Host "[CANH BAO] Laptop hien KHONG ket noi vao Wi-Fi 'msi mobile' (hien tai: '$ssid')." -ForegroundColor Yellow
        Write-Host "Hay ket noi Laptop vao Wi-Fi 'msi mobile' cua Duy Giang truoc roi chay lai file nay!" -ForegroundColor Yellow
        return
    }
    Write-Host "[1/6] Da ket noi Wi-Fi: $ssid" -ForegroundColor Green

    # 2. Tu dong lay Gateway hien tai va kiem tra trung IP 10.152.164.3
    $targetIp = "10.152.164.3"
    $ipCfg = Get-NetIPConfiguration -InterfaceAlias "Wi-Fi" -ErrorAction SilentlyContinue
    $currentIp = if ($ipCfg -and $ipCfg.IPv4Address) { $ipCfg.IPv4Address[0].IPAddress } else { "" }
    $gateway = if ($ipCfg -and $ipCfg.IPv4DefaultGateway) { $ipCfg.IPv4DefaultGateway[0].NextHop } else { "10.152.164.235" }

    if ($currentIp -ne $targetIp) {
        Write-Host "[2/6] Dang kiem tra xem IP $targetIp co dang bi may khac dung khong..." -ForegroundColor Cyan
        $pingOut = ping -n 1 -w 800 $targetIp
        if ($LASTEXITCODE -eq 0 -and ($pingOut -match "TTL=")) {
            Write-Host "[LOI TRUNG IP] IP $targetIp dang duoc may khac (laptop Duy Giang) su dung!" -ForegroundColor Red
            Write-Host "Hay bao Duy Giang NGAT Wi-Fi tren laptop cua ban ay (van giu dien thoai phat 'msi mobile'), roi chay lai file nay!" -ForegroundColor Yellow
            return
        }

        Write-Host "[2/6] Dat IP tinh cho Wi-Fi thanh $targetIp (Gateway: $gateway)..." -ForegroundColor Cyan
        netsh interface ip set address name="Wi-Fi" static $targetIp 255.255.255.0 $gateway
        netsh interface ip set dns name="Wi-Fi" static 8.8.8.8
        netsh interface ip add dns name="Wi-Fi" 1.1.1.1 index=2
        Start-Sleep -Seconds 2
    } else {
        Write-Host "[2/6] Wi-Fi da mang san IP $targetIp (Gateway: $gateway)." -ForegroundColor Green
    }

    # 3. Cau hinh 1 Mosquitto Broker duy nhat lang nghe 0.0.0.0:1883
    Write-Host "[3/6] Cau hinh & khoi dong lai Mosquitto (0.0.0.0:1883)..." -ForegroundColor Cyan
    Stop-Service -Name "mosquitto" -Force -ErrorAction SilentlyContinue
    Get-Process -Name "mosquitto" -ErrorAction SilentlyContinue | Stop-Process -Force -ErrorAction SilentlyContinue
    Start-Sleep -Milliseconds 700

    $mosqConf = "C:\Program Files\mosquitto\mosquitto.conf"
    if (Test-Path $mosqConf) {
        $confText = Get-Content -Path $mosqConf -Raw
        if ($confText -notmatch "(?m)^\s*listener\s+1883\s+0\.0\.0\.0") {
            Add-Content -Path $mosqConf -Value "`r`n# Smart Cane Care - Nhom 1.1 Demo LAN`r`nlistener 1883 0.0.0.0`r`nallow_anonymous true"
        }
    }

    Start-Service -Name "mosquitto"
    Start-Sleep -Seconds 1
    $svc = Get-Service -Name "mosquitto"
    Write-Host "      Mosquitto service: $($svc.Status) (0.0.0.0:1883)" -ForegroundColor Green

    # 4. Mo Windows Firewall cho cong 1883 va 8081 (moi profile mang)
    Write-Host "[4/6] Mo Windows Firewall cho cong 1883 (MQTT) va 8081 (Backend)..." -ForegroundColor Cyan
    netsh advfirewall firewall delete rule name="SmartCane Demo 8081-1883" 2>$null | Out-Null
    netsh advfirewall firewall add rule name="SmartCane Demo 8081-1883" dir=in action=allow protocol=TCP localport=1883,8081 profile=any | Out-Null
    Write-Host "      Firewall: DA MO (TCP 1883, 8081 - Profile Any)" -ForegroundColor Green

    # 5. Khoi dong lai Backend Spring Boot (profile local)
    Write-Host "[5/6] Kiem tra va khoi dong Backend Spring Boot (cong 8081)..." -ForegroundColor Cyan
    $oldBackends = Get-NetTCPConnection -LocalPort 8081 -State Listen -ErrorAction SilentlyContinue | Select-Object -ExpandProperty OwningProcess -Unique
    foreach ($procId in $oldBackends) {
        if ($procId -gt 0) {
            Stop-Process -Id $procId -Force -ErrorAction SilentlyContinue
        }
    }
    Start-Sleep -Milliseconds 700

    $repoRoot = Split-Path -Parent $PSScriptRoot
    Start-Process powershell -WorkingDirectory $repoRoot -ArgumentList @(
        "-NoExit",
        "-Command",
        "`$env:MQTT_URL='tcp://127.0.0.1:1883'; `$env:MQTT_CLIENT_ID='smartcane-nhom11'; Write-Host 'Dang khoi dong Smart Cane Care Backend (Nhom 1.1)...' -ForegroundColor Cyan; mvn -f backend/pom.xml spring-boot:run '-Dspring-boot.run.profiles=local'"
    )

    # 6. Kiem tra du lieu LIVE tu gay ESP32 (toi da 8 giay)
    Write-Host "[6/6] Dang nghe tin hieu LIVE tu gay ESP32 tren ${targetIp}:1883 (toi da 8s)..." -ForegroundColor Cyan
    $mosqSub = "C:\Program Files\mosquitto\mosquitto_sub.exe"
    if (Test-Path $mosqSub) {
        $msg = & $mosqSub -h 127.0.0.1 -p 1883 -t "smartcane/#" -C 1 -W 8 -v 2>$null
        if ($msg) {
            Write-Host ""
            Write-Host ">>> THANH CONG! DA NHAN DUOC DU LIEU LIVE TU GAY ESP32! <<<" -ForegroundColor Green
            Write-Host $msg -ForegroundColor White
        } else {
            Write-Host ""
            Write-Host "[LUU Y] Chua thay goi tin trong 8s (co the gay dang cho ket noi lai MQTT)." -ForegroundColor Yellow
            Write-Host "Hay bam nut RESET (EN) tren gay ESP32 hoac rut/cam lai day nguon gay!" -ForegroundColor Yellow
        }
    }

    Write-Host ""
    Write-Host "==========================================================" -ForegroundColor Green
    Write-Host "   SAN SANG DEMO! THONG SO TREN APP DIEN THOAI CUA BAN:" -ForegroundColor Green
    Write-Host "   1. Dien thoai bat Wi-Fi: msi mobile" -ForegroundColor White
    Write-Host "   2. Mo app Smart Cane Care -> Cai dat" -ForegroundColor White
    Write-Host "   3. Backend URL: http://10.152.164.3:8081" -ForegroundColor Yellow
    Write-Host "   4. Bam 'Luu & Ket Noi LIVE' (cho Backend bao Started)" -ForegroundColor White
    Write-Host "   * Demo xong nho chay: TAT-DEMO-TRA-IP-TU-DONG.bat" -ForegroundColor Cyan
    Write-Host "==========================================================" -ForegroundColor Green
} catch {
    Write-Host "[LOI] $_" -ForegroundColor Red
} finally {
    Stop-Transcript | Out-Null
    Write-Host ""
    Read-Host "Nhan Enter de dong cua so nay"
}
