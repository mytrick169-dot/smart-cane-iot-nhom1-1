param(
    [string]$BrokerIp = "",
    [string]$StaticIp = ""
)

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

    $ipCfg = Get-NetIPConfiguration -InterfaceAlias "Wi-Fi" -ErrorAction SilentlyContinue
    $currentIp = if ($ipCfg -and $ipCfg.IPv4Address) { $ipCfg.IPv4Address[0].IPAddress } else { "" }
    $gateway = if ($ipCfg -and $ipCfg.IPv4DefaultGateway) { $ipCfg.IPv4DefaultGateway[0].NextHop } else { "" }

    if (-not $currentIp -or -not $gateway) {
        Write-Host "[LOI] Card Wi-Fi chua co IP/Gateway hop le (SSID: '$ssid')." -ForegroundColor Red
        Write-Host "Hay chay TAT-DEMO-TRA-IP-TU-DONG.bat roi ket noi lai Wi-Fi 'msi mobile'!" -ForegroundColor Yellow
        return
    }

    $gwParts = $gateway.Split('.')
    $subnetPrefix = "$($gwParts[0]).$($gwParts[1]).$($gwParts[2])"
    Write-Host "[1/5] Wi-Fi: '$ssid' | IP: $currentIp | Gateway: $gateway (Dai mang: ${subnetPrefix}.x)" -ForegroundColor Green

    # 2. Xu ly IP an toan (KHONG BAO GIO ep IP khac dai mang lam rot Wi-Fi)
    $finalLaptopIp = $currentIp
    $mqttUrl = "tcp://127.0.0.1:1883"

    if ($BrokerIp) {
        $mqttUrl = "tcp://${BrokerIp}:1883"
        Write-Host "[2/5] Che do dung chung MQTT Broker cua Duy Giang: $mqttUrl (Giu nguyen Wi-Fi DHCP $currentIp)" -ForegroundColor Green
    } else {
        $desiredStatic = $StaticIp
        if (-not $desiredStatic -and $subnetPrefix -eq "10.152.164") {
            $desiredStatic = "10.152.164.3"
        }

        if ($desiredStatic) {
            $targetParts = $desiredStatic.Split('.')
            $targetPrefix = "$($targetParts[0]).$($targetParts[1]).$($targetParts[2])"
            if ($targetPrefix -ne $subnetPrefix) {
                Write-Host "[CANH BAO] IP tinh $desiredStatic KHAC dai mang hien tai (${subnetPrefix}.x) -> BO QUA doi IP de khong bi rot Wi-Fi!" -ForegroundColor Yellow
            } elseif ($currentIp -ne $desiredStatic) {
                Write-Host "[2/5] Kiem tra IP $desiredStatic tren mang ${subnetPrefix}.x..." -ForegroundColor Cyan
                $pingOut = ping -n 1 -w 800 $desiredStatic
                if ($LASTEXITCODE -eq 0 -and ($pingOut -match "TTL=")) {
                    Write-Host "[LOI TRUNG IP] IP $desiredStatic dang duoc may khac (laptop Duy Giang) su dung!" -ForegroundColor Red
                    Write-Host "Ban co the chay lai voi tham so: -BrokerIp $desiredStatic (hoac bao Duy Giang ngat Wi-Fi laptop)." -ForegroundColor Yellow
                    return
                }
                Write-Host "[2/5] Dat IP tinh cho Wi-Fi thanh $desiredStatic (Gateway: $gateway)..." -ForegroundColor Cyan
                netsh interface ip set address name="Wi-Fi" static $desiredStatic 255.255.255.0 $gateway | Out-Null
                netsh interface ip set dns name="Wi-Fi" static $gateway | Out-Null
                Start-Sleep -Seconds 2
                $finalLaptopIp = $desiredStatic
            } else {
                Write-Host "[2/5] Wi-Fi da mang san IP $desiredStatic." -ForegroundColor Green
                $finalLaptopIp = $desiredStatic
            }
        } else {
            Write-Host "[2/5] Luu y: Hom nay 'msi mobile' doi sang dai mang ${subnetPrefix}.x (khong phai 10.152.164.x)." -ForegroundColor Yellow
            Write-Host "      Giu nguyen IP Laptop $currentIp de KHONG bi mat Wi-Fi!" -ForegroundColor Yellow
        }
    }

    # 3. Cau hinh Mosquitto (khi dung Broker tren may nay)
    if (-not $BrokerIp) {
        Write-Host "[3/5] Cau hinh & khoi dong Mosquitto (0.0.0.0:1883)..." -ForegroundColor Cyan
        Stop-Service -Name "mosquitto" -Force -ErrorAction SilentlyContinue
        Get-Process -Name "mosquitto" -ErrorAction SilentlyContinue | Stop-Process -Force -ErrorAction SilentlyContinue
        Start-Sleep -Milliseconds 600

        $mosqConf = "C:\Program Files\mosquitto\mosquitto.conf"
        if (Test-Path $mosqConf) {
            $confText = Get-Content -Path $mosqConf -Raw
            if ($confText -notmatch "(?m)^\s*listener\s+1883\s+0\.0\.0\.0") {
                Add-Content -Path $mosqConf -Value "`r`n# Smart Cane Care - Nhom 1.1 Demo LAN`r`nlistener 1883 0.0.0.0`r`nallow_anonymous true"
            }
        }
        Start-Service -Name "mosquitto"
        Start-Sleep -Seconds 1
        Write-Host "      Mosquitto service: $((Get-Service mosquitto).Status) (0.0.0.0:1883)" -ForegroundColor Green
    } else {
        Write-Host "[3/5] Bo qua Mosquitto noi bo (ket noi thang toi $mqttUrl)." -ForegroundColor Cyan
    }

    # 4. Mo Windows Firewall cho cong 1883 va 8081
    Write-Host "[4/5] Mo Windows Firewall cho cong 1883 va 8081..." -ForegroundColor Cyan
    netsh advfirewall firewall delete rule name="SmartCane Demo 8081-1883" 2>$null | Out-Null
    netsh advfirewall firewall add rule name="SmartCane Demo 8081-1883" dir=in action=allow protocol=TCP localport=1883,8081 profile=any | Out-Null
    Write-Host "      Firewall: DA MO (TCP 1883, 8081 - Profile Any)" -ForegroundColor Green

    # 5. Khoi dong lai Backend Spring Boot (cong 8081)
    Write-Host "[5/5] Khoi dong Backend Spring Boot (cong 8081, MQTT: $mqttUrl)..." -ForegroundColor Cyan
    $oldBackends = Get-NetTCPConnection -LocalPort 8081 -State Listen -ErrorAction SilentlyContinue | Select-Object -ExpandProperty OwningProcess -Unique
    foreach ($procId in $oldBackends) {
        if ($procId -gt 0) {
            Stop-Process -Id $procId -Force -ErrorAction SilentlyContinue
        }
    }
    Start-Sleep -Milliseconds 600

    $repoRoot = Split-Path -Parent $PSScriptRoot
    Start-Process powershell -WorkingDirectory $repoRoot -ArgumentList @(
        "-NoExit",
        "-Command",
        "`$env:MQTT_URL='$mqttUrl'; `$env:MQTT_CLIENT_ID='smartcane-nhom11'; Write-Host 'Dang khoi dong Smart Cane Care Backend (Nhom 1.1)...' -ForegroundColor Cyan; mvn -f backend/pom.xml spring-boot:run '-Dspring-boot.run.profiles=local'"
    )

    Write-Host ""
    Write-Host "==========================================================" -ForegroundColor Green
    Write-Host "   SAN SANG DEMO! THONG SO TREN APP DIEN THOAI CUA BAN:" -ForegroundColor Green
    Write-Host "   1. Dien thoai bat Wi-Fi: $ssid (TAT 4G)" -ForegroundColor White
    Write-Host "   2. Mo app Smart Cane Care -> Cai dat" -ForegroundColor White
    Write-Host "   3. Backend URL: http://${finalLaptopIp}:8081" -ForegroundColor Yellow
    Write-Host "   4. Bam 'Luu & Ket Noi LIVE' (cho Backend bao Started)" -ForegroundColor White
    Write-Host "==========================================================" -ForegroundColor Green
} catch {
    Write-Host "[LOI] $_" -ForegroundColor Red
} finally {
    Stop-Transcript | Out-Null
    Write-Host ""
    Read-Host "Nhan Enter de dong cua so nay"
}
