$ErrorActionPreference = "Stop"

Write-Host "==========================================================" -ForegroundColor Cyan
Write-Host "   SMART CANE CARE - TRA WI-FI VE IP TU DONG (DHCP)" -ForegroundColor Cyan
Write-Host "==========================================================" -ForegroundColor Cyan
Write-Host ""

netsh interface ip set address name="Wi-Fi" dhcp | Out-Null
netsh interface ip set dns name="Wi-Fi" dhcp | Out-Null

Write-Host "[OK] Da tra Wi-Fi ve che do IP & DNS tu dong (DHCP)!" -ForegroundColor Green
Write-Host "Ban co the ket noi Wi-Fi nha/truong binh thuong hoac nhuong IP 10.152.164.3 lai cho Duy Giang." -ForegroundColor White
Write-Host ""
Read-Host "Nhan Enter de dong"
