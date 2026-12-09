# 🦯 Smart Cane Care — Ứng Dụng Android Native Giám Sát Gậy Thông Minh (Nhóm 1.1 — PTIT)

> **Bài tập lớn Cuối kỳ môn Internet vạn vật (IoT) — Học viện Công nghệ Bưu chính Viễn thông (PTIT)**
> **Nhóm phát triển:** Nhóm 1.1 (tách từ Nhóm BTL 14 — Lớp 05) | **GVHD:** TS. Nguyễn Tài Tuyên
> **Tài liệu tổng hợp chi tiết để viết báo cáo:** Xem [`BAO_CAO_TONG_HOP_NHOM_1_1.md`](./BAO_CAO_TONG_HOP_NHOM_1_1.md)

---

## 1. Tổng quan & Tỷ lệ kế thừa (65% Kế thừa / 35% Phát triển mới)

Dự án xây dựng trọn bộ sản phẩm dạng mẫu gồm **Phần cứng (100% linh kiện đã lắp ở giữa kỳ) + Firmware ESP32 V4 (giữ nguyên 100% không nạp lại) + Backend Spring Boot (Java 21) + Ứng dụng Android Native thuần Java (`android-app/`)**:

- **Phần kế thừa (~65% từ nền tảng chung giữa kỳ — commit `081f117`):**
  - **100% phần cứng và firmware ESP32 V4 giữ nguyên**, không mua thêm linh kiện và không cần nạp lại code lên mạch ESP32:
    - 2× Cảm biến siêu âm **HC-SR04** (phía trước `< 50 cm`, hướng xuống `> 25 cm`)
    - **MPU6050 (GY-521)** (đo góc nghiêng I2C `0x68`; nghiêng `≥ 70°` giữ 10s → cảnh báo gậy đổ `CANE_FALL_ALERT`)
    - **GPS NEO-6M** (UART2, TinyGPSPlus, tuổi fix `≤ 10s`)
    - **Quang trở LDR (`DO`)** + **LED ban đêm** (`GPIO 32`)
    - **Motor rung DC 1027** (`GPIO 27`) + **Còi chip 5V S8050** (`GPIO 14`) + **Nút nhấn SOS** (`GPIO 13`)
    - Nguồn **2× Pin 18650 + TP4056 + MT3608 5V**
  - Hạ tầng **Mosquitto MQTT (1883)** + **Spring Boot 3.3.13 (Java 21, cổng 8081)** + **PostgreSQL 16 / H2 Embedded (`local`)** + **Telegram Bot tiếng Việt**.
- **Phần phát triển mới của Nhóm 1.1 (~35%) — Tập trung Native Android App & Thông minh hóa cho người thân:**
  1. **Ứng dụng Android Native thuần Java (`android-app/`, Package `vn.edu.ptit.smartcane.care`, 4 Tab):**
     - **Tab 1 — Giám sát trực tuyến (SSE Realtime) + Đánh giá nguy hiểm đa cảm biến (#9) + GPS Lai (`Hybrid GPS`):**
       - Nhận dữ liệu thời gian thực qua SSE `/api/devices/{id}/stream` (bỏ cảm biến nước khỏi giao diện, phản hồi góc nghiêng tức thì `0ms` có đổi màu theo ngưỡng, tự nối lại SSE sau `800ms`).
       - **Định vị GPS Lai (Hybrid GPS):** Ngoài trời ưu tiên tọa độ vệ tinh từ **GPS NEO-6M** trên gậy; vào phòng kín không có sóng vệ tinh tự kích hoạt **Android A-GPS hỗ trợ trong nhà** (`LocationManager`) để mở Google Maps chỉ đường 1 chạm.
       - **Đánh giá rủi ro đa cảm biến (`RiskAnalyzer`, 0–100 điểm):** Vật cản `<50 cm` (`+35`), Hố/bậc `>25 cm` (`+35`), Gậy nghiêng `≥45°` (`+30`), Trời tối/LED bật (`+20`), SOS hoặc Ngã (`+100`) → phân 4 mức (`🟢 AN TOÀN` / `🟡 CẦN CHÚ Ý` / `🟠 NGUY HIỂM CAO` / `🔴 KHẨN CẤP`), tự phát giọng nói cảnh báo tiếng Việt (TTS) khi `≥ 50`.
     - **Tab 2 — An toàn & Hành trình (#12 & #15):**
       - **🩺 Tự kiểm tra thiết bị trước khi ra ngoài (#12):** Quét 6 tiêu chí (`MQTT`, `HC-SR04 Trước`, `HC-SR04 Dưới`, `MPU6050`, `LDR/LED`, `GPS NEO-6M`), đạt `≥ 4/6` & online → báo **Sẵn sàng** và đọc bằng giọng nói tiếng Việt.
       - **🚶 Hẹn giờ chuyến đi & Cảnh báo quá hạn về nhà (#15):** Chọn nhanh `30s Demo / 15p / 30p / 60p`; nếu hết giờ chưa bấm **🏠 Đã về nhà** → kích hoạt **Notification ưu tiên cao + Rung + Chuông báo động + Giọng nói tiếng Việt** kèm nút gọi khẩn cấp 1 chạm & mở Google Maps.
     - **Cảnh báo Native Android khi khẩn cấp (`AlertHelper`):** Notification `IMPORTANCE_HIGH`, Rung thật (`Vibrator`), Chuông báo động (`RingtoneManager`), Đọc giọng nói Tiếng Việt (`TextToSpeech`), **Tắt còi SOS từ xa (`CANCEL_SOS` QoS 1)** & **Gọi khẩn cấp 1 chạm**.
     - **Tab 3 — Thống kê An toàn 24h & Lịch sử sự cố:** Lấy dữ liệu tổng hợp từ `GET /api/devices/{id}/summary?hours=24` và danh sách sự cố kèm nút chỉ đường Google Maps.
     - **Tab 4 — Cài đặt, Demo 3 kịch bản & Tự cập nhật OTA (`UpdateManager`):** Cấu hình URL Backend (`http://192.168.137.1:8081`), `cane-01`, SĐT khẩn cấp, 3 nút giả lập demo, và **tự kiểm tra/tải/cài đè APK trực tiếp qua GitHub Releases (`latest/download/version.json`)**.
  2. **Backend bổ sung:**
     - `AnalyticsApi.java`: `GET /api/devices/{id}/summary?hours=24` (tổng hợp sự cố, cảnh báo vật cản/hố, tỷ lệ đi đêm, góc nghiêng tối đa, tọa độ GPS track đã downsample tối đa 100 điểm).
     - `CommandApi.java`: `POST /api/devices/{id}/commands` và `/commands/cancel-sos` gửi chuỗi thô `"CANCEL_SOS"` QoS 1 tương thích 100% firmware ESP32 V4.
     - `application-local.yml`: Profile `local` dùng H2 Embedded (`MODE=PostgreSQL`) giúp demo nhanh không cần cài Docker/PostgreSQL rời.
     - Mở CORS `originPatterns = "*"` và lắng nghe trên `0.0.0.0:8081`.
  3. **CI/CD & Kịch bản Demo 1 chạm:**
     - `.github/workflows/main.yml`: Tự động biên dịch APK với fixed dev keystore (`smartcane-dev.jks`) và phát hành tự động lên GitHub Releases `latest` kèm `version.json` cho OTA.
     - `PHAT-HOTSPOT-DEMO-NHOM-1-1.bat`, `NAP-CODE-GAY-TU-DONG.bat`, `BAT-DEMO-NHOM-1-1.bat`, `TAT-DEMO-TRA-IP-TU-DONG.bat`: Bộ công cụ demo 1 chạm (Mobile Hotspot `192.168.137.1`, đổi IP nhanh từ `WifiSecrets.h`, hoặc dùng chung mạng LAN `msi mobile`).

---

## 2. Kiến trúc hệ thống

```mermaid
flowchart LR
    ESP["🦯 Gậy ESP32 (Firmware V4 081f117)\n2x HC-SR04 • MPU6050 • GPS\nLDR/LED • Motor • Còi • SOS"]
    MQTT["Mosquitto MQTT Broker\nTCP 0.0.0.0:1883"]
    subgraph BE["Spring Boot Backend (Java 21 — Port :8081)"]
        ING["MessageService\n(MQTT Uplink)"]
        SSE["RealtimeApi\n(SSE /stream)"]
        CMD["CommandApi\n(POST /cancel-sos)"]
        ANA["AnalyticsApi\n(GET /summary)"]
        TG["TelegramNotificationService"]
    end
    DB[("PostgreSQL 16 / H2 Embedded\n(Profile local)")]
    APP["📱 App Android Native (Java)\nSSE Live • Risk Fusion • Self-Check\nTrip Timer • TTS/Rung/Chuông • OTA"]
    GH["🚀 GitHub Releases\n(version.json + APK OTA)"]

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
    GH -. "In-App OTA Update" .-> APP
```

---

## 3. Sơ đồ chân phần cứng (Kế thừa 100% từ `firmware/include/PinConfig.h`)

| Linh kiện | Chân ESP32 | Vai trò |
| :--- | :--- | :--- |
| **HC-SR04 phía trước** | `TRIG: 25`, `ECHO: 26` | Vật cản `< 50 cm` → còi bíp + motor rung |
| **HC-SR04 hướng xuống** | `TRIG: 18`, `ECHO: 19` | Mép bậc/hố `> 25 cm` → cảnh báo |
| **MPU6050 (GY-521)** | `SDA: 21`, `SCL: 22` (`0x68`) | Nghiêng `≥ 70°` giữ 10s → `CANE_FALL_ALERT` |
| **GPS NEO-6M** | `RX2: 16`, `TX2: 17` | Định vị tọa độ (9600 baud, fix age `≤ 10s`) |
| **Quang trở LDR** | `GPIO 34` (`DO`) | Phát hiện trời tối (`HIGH`) |
| **LED ban đêm** | `GPIO 32` (`220Ω`) | Tự động bật khi trời tối |
| **Nút nhấn SOS** | `GPIO 13` (`INPUT_PULLUP`) | Giữ 3s bật SOS; nhấn ngắn hủy (`CANCEL`) |
| **Còi chip 5V (S8050)** | `GPIO 14` | Hú liên tục khi SOS, bíp nhanh khi gặp vật cản |
| **Motor rung DC 1027** | `GPIO 27` | Rung liên tục khi SOS/ngã, `1s ON / 3s OFF` khi vật cản |

---

## 4. Tải & Cài đặt App Android + Chạy Demo

- **Tải APK trực tiếp:** Vào mục **Releases → `latest`** của repo và tải `SmartCane-Care-Nhom1.1-debug.apk`. Sau khi cài lần đầu, các bản cập nhật sau tự động báo và cài đè ngay trong app qua **OTA**.
- **Chạy Demo nhanh trên Windows (chung 1 gậy ESP32 trên Wi-Fi `msi mobile`):**
  1. Kết nối Laptop và Điện thoại vào Wi-Fi `msi mobile`.
  2. Chạy `BAT-DEMO-NHOM-1-1.bat` (quyền Admin) để đặt IP `10.152.164.3`, mở Mosquitto `0.0.0.0:1883`, mở Firewall và chạy Spring Boot (`local`).
  3. Mở app **Smart Cane Care → Cài đặt** → nhập `http://10.152.164.3:8081` → **💾 Lưu & Kết Nối LIVE**.
  4. Demo xong chạy `TAT-DEMO-TRA-IP-TU-DONG.bat` để trả Wi-Fi laptop về IP tự động (DHCP).
- **Chạy Unit Test Backend:**
  ```bash
  mvn -f backend/pom.xml test
  ```
