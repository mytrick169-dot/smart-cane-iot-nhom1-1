# 🦯 Smart Cane Care — Ứng Dụng Android Native Giám Sát Gậy Thông Minh (Nhóm 1.1 — PTIT)

> **Bài tập lớn Cuối kỳ môn IoT — Học viện Công nghệ Bưu chính Viễn thông (PTIT)**
> **Nhóm phát triển:** Nhóm 1.1 (tách từ Nhóm BTL 14 — Lớp 05) | **GVHD:** TS. Nguyễn Tài Tuyên
> **Nhánh triển khai:** `nhom-1.1` (kế thừa từ baseline giữa kỳ `feat/esp32-live-telemetry` commit `081f117`)

---

## 1. Tổng quan & Phân chia kế thừa (30%–70%)

Dự án hoàn thiện trọn bộ sản phẩm dạng mẫu gồm **Phần cứng (100% linh kiện đã mua) + Phần mềm nhúng (giữ nguyên bản đã kiểm thử `081f117`) + App Android Native thuần Java (`android-app/`)**:

- **Phần kế thừa (~65% từ nền tảng chung nhóm 4 người — `081f117`):**
  - **Giữ nguyên 100% phần cứng đã mua (KHÔNG mua thêm linh kiện ngoài)** và **giữ nguyên 100% firmware ESP32 `081f117`** (không cần sửa mạch hay nạp lại code mới lên ESP32):
    - 2× Cảm biến siêu âm **HC-SR04** (trước `< 50 cm`, dưới `> 25 cm`)
    - **MPU6050** (nghiêng `≥ 70°` giữ 10s → cảnh báo gậy đổ `CANE_FALL_ALERT`)
    - **GPS NEO-6M** (UART2, TinyGPSPlus, tuổi fix `≤ 10s`)
    - **Cảm biến mực nước** (ADC trung bình 8 mẫu + trễ hysteresis 120–180)
    - **Quang trở LDR (`DO`)** + **LED ban đêm** (`GPIO 32`)
    - **Motor rung DC 1027** (`GPIO 27`) + **Còi chip 5V** (`GPIO 14`) + **Nút nhấn SOS** (`GPIO 13`)
    - Nguồn **2× Pin 18650 + TP4056 + MT3608 5V**
  - Hạ tầng **Mosquitto MQTT (1883)** + **Spring Boot 3.3.13 (Java 21, cổng 8081)** + **PostgreSQL 16 (5433)** + **Telegram Bot tiếng Việt**.
- **Phần phát triển mới của Nhóm 1.1 (~35%) — Tập trung App Android Native thuần (khác hẳn Nhóm 1.2):**
  1. **Ứng dụng Android Native thuần bằng Java (`android-app/`, Package: `vn.edu.ptit.smartcane.care`, v1.2.0 — 4 Tab):**
     - Không dùng WebView / Capacitor, cài trực tiếp file **`.apk`** lên điện thoại Android, kết nối thẳng qua Wi-Fi / Hotspot 4G (không cần cắm dây USB `adb reverse`).
     - **Tab 1 — Giám sát trực tuyến (SSE Realtime) + Cảnh báo nguy hiểm đa cảm biến (#9):**
       - Nhận dữ liệu thời gian thực qua SSE `/api/devices/{id}/stream`, hiển thị đầy đủ 2 HC-SR04, góc nghiêng MPU6050 (+ đếm ngược ngã 10s), nước, LDR/LED, motor rung, GPS FIX + **nút mở Google Maps chỉ đường**.
       - **Đánh giá rủi ro đa cảm biến (`RiskAnalyzer`, 0–100 điểm):** Tổng hợp đồng thời Vật cản `<50cm` (`+30`), Hố `>25cm` (`+35`), Chạm nước (`+25`), Trời tối/LED (`+15`), Nghiêng mạnh `≥45°` (`+30`), SOS/Ngã (`+100`) → phân 4 mức (`🟢 An toàn` / `🟡 Cần chú ý` / `🟠 Nguy hiểm cao` / `🔴 Khẩn cấp`) và tự đọc cảnh báo giọng nói Tiếng Việt khi nguy hiểm tổ hợp `≥ 50`.
     - **Tab 2 — Hành trình & Kiểm tra an toàn (#12 & #15):**
       - **🩺 Tự kiểm tra thiết bị trước khi ra ngoài (#12):** 1 chạm quét 7 tiêu chí (`MQTT`, `HC-SR04 Trước`, `HC-SR04 Dưới`, `MPU6050`, `Nước`, `LDR/LED`, `GPS FIX`) → chấm điểm **Sẵn sàng (x/7)** và đọc kết quả bằng Tiếng Việt.
       - **🚶 Quản lý hành trình & Giờ dự kiến về nhà (#15):** Chọn nhanh thời gian (`30s Demo` / `15p` / `30p` / `60p`) → đếm ngược; quá giờ chưa bấm **🏠 Đã về nhà** → tự bật **Notification ưu tiên cao + Rung + Chuông + Giọng nói Tiếng Việt** kèm nút **📞 Gọi khẩn cấp 1 chạm** & **🗺️ Mở Google Maps**.
     - **Tính năng Native Android khi khẩn cấp (`SOS` / `CANE_FALL_ALERT` / Quá giờ về nhà):**
       - Notification `IMPORTANCE_HIGH`, Rung điện thoại thật (`Vibrator`), Chuông báo động (`RingtoneManager`), Đọc giọng nói Tiếng Việt (`TextToSpeech`), **Nút 🛑 Tắt còi SOS từ xa** (`CANCEL_SOS` khớp 100% firmware `081f117`) & **Nút 📞 Gọi khẩn cấp 1 chạm**.
     - **Tab 3 — Thống kê An toàn 24h & Lịch sử sự cố:** Dữ liệu thật từ PostgreSQL + nút mở Google Maps từng sự cố.
     - **Tab 4 — Cài đặt & Demo 3 kịch bản:** Lưu IP máy chủ, `cane-01`, SĐT khẩn cấp, bật/tắt Chuông/TTS, và 3 nút test nhanh (*🟢 An toàn*, *🟠 Đa cảm biến*, *🚨 Thử SOS*).
  2. **Backend bổ sung (`AnalyticsApi.java` + CORS LAN):**
     - Thêm endpoint `GET /api/devices/{id}/summary?hours=24` tổng hợp thống kê an toàn 24h từ PostgreSQL.
     - Mở CORS `originPatterns = "*"` và hỗ trợ đọc `.env` ở cả thư mục gốc lẫn `backend/`.
  3. **CI/CD Tự động build file `.apk` (`.github/workflows/build-android-apk.yml`):**
     - GitHub Actions tự chạy `mvn test` và biên dịch file **`SmartCane-Care-Nhom1.1-debug.apk`** để tải thẳng về cài trên điện thoại Android.

---

## 2. Kiến trúc hệ thống

```mermaid
flowchart LR
    ESP["🦯 Gậy ESP32 (Firmware V4 081f117)\n2x HC-SR04 • MPU6050 • GPS\nNước • LDR/LED • Motor • Còi • SOS"]
    MQTT["Mosquitto Broker\nTCP :1883"]
    subgraph BE["Spring Boot Backend (Java 21 — Port :8081)"]
        ING["MessageService\n(MQTT Uplink)"]
        SSE["RealtimeApi\n(SSE /stream)"]
        CMD["CommandApi\n(POST /cancel-sos)"]
        ANA["AnalyticsApi\n(GET /summary)"]
        TG["TelegramService\n(Tiếng Việt)"]
    end
    DB[("PostgreSQL 16\nPort :5433")]
    APP["📱 App Android Native (Java)\nSSE Live • Notification • Rung/Chuông\nTTS Tiếng Việt • Gọi 1 chạm • Google Maps"]
    TELE["📨 Telegram Bot"]

    ESP -- "telemetry (1s), events (QoS 1)" --> MQTT
    MQTT -- "CANCEL_SOS (QoS 1)" --> ESP
    MQTT <--> ING
    CMD --> MQTT
    ING --> DB
    ING --> SSE
    ING --> TG
    DB --> ANA
    SSE & ANA --> APP
    APP -- "POST /commands/cancel-sos" --> CMD
    TG --> TELE
```

---

## 3. Sơ đồ chân phần cứng (Giữ nguyên 100% mạch đã lắp — `firmware/include/PinConfig.h`)

| Linh kiện | Chân ESP32 | Vai trò |
| :--- | :--- | :--- |
| **HC-SR04 phía trước** | `TRIG: 25`, `ECHO: 26` | Vật cản `< 50 cm` → còi bíp + motor rung |
| **HC-SR04 hướng xuống** | `TRIG: 18`, `ECHO: 19` | Mép bậc/hố `> 25 cm` → cảnh báo |
| **MPU6050 (GY-521)** | `SDA: 21`, `SCL: 22` | Nghiêng `≥ 70°` giữ 10s → `CANE_FALL_ALERT` |
| **GPS NEO-6M** | `RX2: 16`, `TX2: 17` | Định vị tọa độ (9600 baud, fix age `≤ 10s`) |
| **Cảm biến nước** | `GPIO 35` (ADC1) | Trung bình 8 mẫu + hysteresis (120–180) |
| **Quang trở LDR** | `GPIO 34` (`DO`) | Phát hiện trời tối (`HIGH`) |
| **LED ban đêm** | `GPIO 32` (`220Ω`) | Tự động bật khi trời tối |
| **Nút nhấn SOS** | `GPIO 13` (`INPUT_PULLUP`) | Giữ 3s bật SOS; nhấn ngắn hủy (`CANCEL`) |
| **Còi chip 5V (S8050)** | `GPIO 14` | Hú liên tục khi SOS, bíp nhanh khi gặp vật cản |
| **Motor rung DC 1027** | `GPIO 27` | Rung liên tục khi SOS/ngã, `1s ON / 3s OFF` khi vật cản |

---

## 4. Cách tải & cài App Android (`.apk`) lên điện thoại

1. Mở trang GitHub của repo → vào tab **Actions** → chọn lần chạy mới nhất của **`Build Android APK & Test Backend`**.
2. Kéo xuống mục **Artifacts** → tải file **`SmartCane-Care-Nhom1.1-APK`** (giải nén ra file `SmartCane-Care-Nhom1.1-debug.apk`).
3. Chép sang điện thoại Android (hoặc tải trực tiếp trên điện thoại) → bấm cài đặt (*Cho phép cài đặt ứng dụng không rõ nguồn gốc*).
4. *(Hoặc mở thư mục `android-app/` trực tiếp bằng Android Studio và bấm Run để cài qua cáp USB.)*

---

## 5. Hướng dẫn chạy hệ thống Demo (Cắm ESP32 là chạy!)

### Bước 1: Mở Windows Firewall (chỉ chạy 1 lần với PowerShell Administrator)
```powershell
New-NetFirewallRule -DisplayName "SmartCane Demo 8081-1883" -Direction Inbound -Protocol TCP -LocalPort 8081,1883 -Action Allow
```

### Bước 2: Khởi động Backend & Hạ tầng (2 lệnh trên Laptop)
```powershell
# 1. Bật Mosquitto MQTT (1883) & PostgreSQL (5433)
docker compose --env-file .env -f infra/compose.yaml up -d

# 2. Chạy Backend Spring Boot (cổng 8081)
mvn -f backend/pom.xml spring-boot:run
```

### Bước 3: Kết nối trên App Android **Smart Cane Care**
1. Cho Laptop, Điện thoại Android và ESP32 dùng chung Wi-Fi 2.4GHz / Hotspot 4G.
2. Xem IPv4 của Laptop bằng lệnh `ipconfig` (ví dụ `192.168.1.129`).
3. Mở App **Smart Cane Care** trên điện thoại → sang tab **Cài đặt** → nhập `http://<IPv4-Laptop>:8081` → bấm **💾 Lưu & Kết Nối LIVE**.
4. Cắm nguồn cho gậy ESP32 → kiểm tra toàn bộ cảm biến nhảy realtime trên App, bấm giữ nút SOS 3s để xem điện thoại rung + hú chuông + đọc giọng nói tiếng Việt + mở Google Maps + bấm **🛑 Tắt còi SOS** để tắt còi trên gậy từ xa!

---

## 6. Kiểm thử Backend
```powershell
mvn -f backend/pom.xml test
```
Chạy đủ 4 bộ test: `CommandApiTest`, `AnalyticsApiTest`, `MessageServiceTest`, `TelegramNotificationServiceTest`.
