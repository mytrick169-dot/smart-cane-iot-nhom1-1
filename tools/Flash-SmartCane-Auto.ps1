$ErrorActionPreference = "Stop"

Write-Host "==========================================================" -ForegroundColor Cyan
Write-Host "  SMART CANE CARE - NAP CODE GAY TU DONG TU WifiSecrets.h" -ForegroundColor Cyan
Write-Host "==========================================================" -ForegroundColor Cyan
Write-Host ""

$repoRoot = Split-Path -Parent $PSScriptRoot
$secretsSrc = Join-Path $repoRoot "firmware\include\WifiSecrets.h"
$sketchDir = Join-Path $PSScriptRoot "dual-firmware-sketch"
$buildDir = Join-Path $sketchDir "build"
$cli = "C:\Program Files\Arduino IDE\resources\app\lib\backend\resources\arduino-cli.exe"

if (-not (Test-Path $secretsSrc)) {
    Write-Host "[LOI] Khong tim thay $secretsSrc" -ForegroundColor Red
    Read-Host "Nhan Enter de dong"
    exit 1
}

# 1. Hien thi & dong bo WifiSecrets.h vao thu muc bien dich
Write-Host "[1/4] Doc cau hinh tu firmware/include/WifiSecrets.h:" -ForegroundColor Cyan
Get-Content $secretsSrc | ForEach-Object { Write-Host "      $_" -ForegroundColor Yellow }
$utf8NoBom = New-Object System.Text.UTF8Encoding $false
[System.IO.File]::WriteAllText((Join-Path $sketchDir "WifiSecrets.h"), [System.IO.File]::ReadAllText($secretsSrc), $utf8NoBom)

# 2. Tu dong tim cong COM cua ESP32 (CH340 / CP210x)
$com = $null
$pnp = Get-CimInstance Win32_PnPEntity -ErrorAction SilentlyContinue |
    Where-Object { $_.Name -match "CH340|CP210|USB-SERIAL|UART" -and $_.Name -match "\(COM(\d+)\)" } |
    Select-Object -First 1
if ($pnp -and $pnp.Name -match "\(COM(\d+)\)") {
    $com = "COM$($Matches[1])"
} else {
    $com = [System.IO.Ports.SerialPort]::GetPortNames() |
        Where-Object { $_ -notin @('COM3','COM4','COM5','COM6','COM9','COM10','COM11','COM12') } |
        Select-Object -First 1
}
if (-not $com) {
    Write-Host "[LOI] Chua tim thay cong USB cua gay ESP32! Hay cam cap USB gay vao Laptop roi chay lai." -ForegroundColor Red
    Read-Host "Nhan Enter de dong"
    exit 1
}
Write-Host "[2/4] Da tim thay gay ESP32 tren cong: $com" -ForegroundColor Green

# 3. Bien dich (giu nguyen full esp32dev_dual + 400ms + tu hoi phuc MPU6050)
Write-Host "[3/4] Dang bien dich firmware (~15 giay)..." -ForegroundColor Cyan
& $cli compile --fqbn esp32:esp32:esp32 `
    --build-property "compiler.cpp.extra_flags=-DENABLE_DUAL_DEMO=1 -DENABLE_V5_PROTOCOL=1 -DENABLE_VOICE_MOCK=0 -DENABLE_V5_REAL=0 -DENABLE_LTE=0 -DENABLE_VOICE=0 -DENABLE_VOICE_RECOGNITION=0 -DENABLE_WIFI_LOCATION=0 -DENABLE_BATTERY_MONITOR=0" `
    --output-dir $buildDir $sketchDir
if ($LASTEXITCODE -ne 0) {
    Write-Host "[LOI] Bien dich that bai!" -ForegroundColor Red
    Read-Host "Nhan Enter de dong"
    exit 1
}

# 4. Nap thang vao ESP32
Write-Host "[4/4] Dang nap code vao gay ESP32 tren $com (~10 giay)..." -ForegroundColor Cyan
& $cli upload -p $com --fqbn esp32:esp32:esp32 --input-dir $buildDir
if ($LASTEXITCODE -ne 0) {
    Write-Host "[LOI] Nap code that bai! Hay giu nut BOOT neu can roi chay lai." -ForegroundColor Red
    Read-Host "Nhan Enter de dong"
    exit 1
}

Write-Host ""
Write-Host ">>> NAP CODE GAY THANH CONG 100%! <<<" -ForegroundColor Green
Write-Host "Buoc tiep theo: Chay Backend + nhap dung IP tren WifiSecrets.h vao App dien thoai (cong 8081)!" -ForegroundColor Yellow
Read-Host "Nhan Enter de dong"
