$ipCfg = Get-NetIPConfiguration -InterfaceAlias "Wi-Fi" -ErrorAction SilentlyContinue
$myIp = if ($ipCfg -and $ipCfg.IPv4Address) { $ipCfg.IPv4Address[0].IPAddress } else { "" }
if (-not $myIp) {
    $line = ipconfig | Select-String -Pattern "IPv4 Address.*:\s*(10\.\d+\.\d+\.\d+|192\.168\.\d+\.\d+)" | Select-Object -First 1
    if ($line) { $myIp = $line.Matches[0].Groups[1].Value }
}
if (-not $myIp) { Write-Host "Khong tim thay IP Wi-Fi"; exit 1 }
$parts = $myIp.Split('.')
$prefix = "$($parts[0]).$($parts[1]).$($parts[2])"
Write-Host "Dang quet dai mang ${prefix}.1..254 (IP may nay: $myIp)..."

# Async TCP connect scan port 1883 across all 254 IPs (takes ~1.5s total)
$tasks = @()
for ($i = 1; $i -le 254; $i++) {
    $ip = "${prefix}.${i}"
    $tcp = New-Object System.Net.Sockets.TcpClient
    try {
        $ar = $tcp.BeginConnect($ip, 1883, $null, $null)
        $tasks += [PSCustomObject]@{ Ip = $ip; Client = $tcp; Async = $ar }
    } catch {
        $tcp.Dispose()
    }
}

Start-Sleep -Milliseconds 1200

$foundBrokers = @()
foreach ($t in $tasks) {
    try {
        if ($t.Async.AsyncWaitHandle.WaitOne(10, $false) -and $t.Client.Connected) {
            $foundBrokers += $t.Ip
        }
    } catch {} finally {
        $t.Client.Close()
        $t.Client.Dispose()
    }
}

Write-Host ""
Write-Host "=== MQTT BROKER (CONG 1883 DANG MO) ==="
if ($foundBrokers.Count -gt 0) {
    foreach ($b in $foundBrokers) {
        $tag = if ($b -eq $myIp) { "(Chinh laptop nay)" } else { "<-- MAY DUY GIANG / BROKER!" }
        Write-Host "  $b : 1883  $tag"
    }
} else {
    Write-Host "  Khong tim thay cong 1883 nao khac dang mo."
}

Write-Host ""
Write-Host "=== CAC THIET BI DANG ONLINE TREN MANG (${prefix}.x) ==="
arp -a | Select-String -Pattern ([regex]::Escape($prefix) + "\.") | ForEach-Object {
    $l = $_.Line
    if ($l -match "fc-b4-67-6e-68-14") {
        Write-Host "$l   <-- GAY ESP32!"
    } else {
        Write-Host $l
    }
}
