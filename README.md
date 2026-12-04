# 🦯 Smart Cane IoT — Gậy Thông Minh Hỗ Trợ Người Khiếm Thị (Nhóm 1.1 — PTIT)

> **Bài tập lớn Cuối kỳ môn IoT — Học viện Công nghệ Bưu chính Viễn thông (PTIT)**
> **Nhóm phát triển:** Nhóm 1.1 (tách từ Nhóm BTL 14 — Lớp 05) | **GVHD:** TS. Nguyễn Tài Tuyên
> **Nhánh triển khai chính:** `feat/nhom1-1-minimal`

---

## 1. Giới thiệu & Định hướng phát triển Nhóm 1.1

Dự án xây dựng **sản phẩm mẫu hoàn chỉnh** gồm đủ 3 lớp **Phần cứng (ESP32) + Phần mềm nhúng & Backend (MQTT / Spring Boot / PostgreSQL / Telegram) + Ứng dụng di động (Mobile App PWA)** theo nguyên tắc **tối giản, ổn định, dễ lắp đặt và dễ trình diễn trực tiếp**:

- **Phần kế thừa (~60% nền tảng giữa kỳ):**
  - Kiến trúc thu thập dữ liệu thời gian thực: `ESP32 → Mosquitto MQTT → Spring Boot → PostgreSQL → SSE Realtime`.
  - Phần cứng cốt lõi ổn định: Vi điều khiển ESP32 DevKitC V4, cảm biến siêu âm HC-SR04 đo vật cản phía trước, nút nhấn khẩn cấp SOS, còi chip 5V qua transistor S8050, nguồn pin 18650 + TP4056 + mạch tăng áp 5V.
  - Cảnh báo khẩn cấp tự động qua Telegram Bot (mẫu tiếng Việt gọn gàng).
- **Phần phát triển mới & tối ưu (~40% của Nhóm 1.1):**
  - **Giao tiếp IoT 2 chiều (MQTT Downlink):** Cho phép người thân điều khiển ngược từ điện thoại xuống gậy qua topic `smartcane/{id}/commands` với 2 lệnh JSON thực tế:
    1. `{"cmd":"FIND_CANE"}` — Kích hoạt còi bíp nhịp trong **5 giây** (non-blocking) giúp tìm gậy thất lạc trong nhà.
    2. `{"cmd":"CANCEL_SOS"}` — Tắt báo động SOS đang kêu từ xa và đồng bộ sự kiện `CANCEL` về hệ thống.
  - **Ứng dụng Mobile App (PWA):** Đóng gói lại giao diện dọc thân thiện điện thoại, cài trực tiếp lên màn hình chính (có `manifest.json`, `sw.js`, icon PNG `192×192` và `512×512`).
  - **Triển khai 1 cổng duy nhất (`8081`):** Spring Boot phục vụ trực tiếp cả REST/SSE API lẫn giao diện PWA, tự động nhận `window.location.origin` giúp mở ngay trên điện thoại qua Hotspot 4G mà không cần cấu hình tay hay chạy thêm Live Server.
  - **Tinh gọn firmware & giao diện:** Loại bỏ toàn bộ cảm biến phụ gây nhiễu/phức tạp (MPU6050, GPS, HC-SR04 dưới, cảm biến nước, LDR, LED, motor rung), chỉ giữ đúng **3 linh kiện ngoại vi** để đảm bảo độ tin cậy cao nhất khi bảo vệ.

---

## 2. Kiến trúc hệ thống

```mermaid
flowchart LR
    subgraph CANE["Phần cứng Gậy Thông Minh (ESP32 DevKitC V4)"]
        US["HC-SR04 Trước\nGPIO 25 / 26"]
        BTN["Nút nhấn SOS\nGPIO 13"]
        BUZ["Còi chip 5V (S8050)\nGPIO 14"]
        ESP["ESP32 Firmware\n(ArduinoMqttClient)"]
        US --> ESP
        BTN --> ESP
        ESP --> BUZ
    end

    MQTT["Mosquitto Broker\nTCP :1883"]

    subgraph SERVER["Backend Server (Spring Boot 3.3 — Java 21 — Port :8081)"]
        API["REST API & CommandApi\n/api/devices/{id}/..."]
        SSE["SSE Realtime Stream\n/api/devices/{id}/stream"]
        STATIC["Static PWA Hosting\nfrontend/"]
        TG["Telegram Service\n(Async AFTER_COMMIT)"]
    end

    DB[("PostgreSQL 16\nPort :5433")]
    APP["📱 Mobile App PWA\n(Điện thoại / Chrome)"]
    TELE["📨 Telegram Bot\n(Người thân)"]

    ESP -- "Uplink: telemetry (1s)\nevents (QoS 1), status (LWT)" --> MQTT
    MQTT -- "Downlink: commands (QoS 1)\nFIND_CANE / CANCEL_SOS" --> ESP

    MQTT <--> API
    API --> DB
    API --> SSE
    API --> TG

    SSE -- "Realtime JSON" --> APP
    APP -- "POST /commands\n(FIND_CANE / CANCEL_SOS)" --> API
    STATIC -. "http://<IP>:8081" .-> APP
    TG -- "SOS Tiếng Việt" --> TELE
```

---

## 3. Phần cứng & Sơ đồ nối dây (Đúng 3 linh kiện ngoại vi)

### Danh sách linh kiện
| STT | Linh kiện | Số lượng | Vai trò |
| :-: | :--- | :-: | :--- |
| 1 | **ESP32 DevKitC V4** | 1 | Vi điều khiển trung tâm, kết nối Wi-Fi 2.4GHz & MQTT |
| 2 | **Cảm biến siêu âm HC-SR04** | 1 | Đo khoảng cách vật cản phía trước (ngưỡng cảnh báo `< 50 cm`) |
| 3 | **Nút nhấn nhả (Tactile Switch)** | 1 | Nhấn giữ `3s` bật SOS, nhấn ngắn để tắt báo động |
| 4 | **Còi chip 5V + Transistor S8050 + trở 1kΩ** | 1 | Phát âm báo vật cản, tìm gậy và còi hú SOS |
| 5 | **Pin 18650 + TP4056 + mạch tăng áp 5V + công tắc gạt** | 1 bộ | Nguồn di động gắn cố định trên thân gậy |

### Bảng sơ đồ chân ESP32 (`firmware/include/PinConfig.h`)
| Linh kiện | Chân linh kiện | Chân ESP32 | Lưu ý phần cứng quan trọng |
| :--- | :--- | :--- | :--- |
| **HC-SR04 phía trước** | `VCC` / `GND` | `5V` / `GND` | Cấp nguồn 5V ổn định |
| **HC-SR04 phía trước** | `TRIG` | **`GPIO 25`** | Output 3.3V kích trực tiếp |
| **HC-SR04 phía trước** | `ECHO` | **`GPIO 26`** | **Bắt buộc qua cầu chia áp** (ví dụ 1kΩ + 2kΩ) hạ 5V → ~3.3V để bảo vệ chân ESP32 |
| **Nút nhấn SOS** | 2 chân nút | **`GPIO 13`** & `GND` | Cấu hình `INPUT_PULLUP` (nhấn = `LOW`, nhả = `HIGH`) |
| **Còi chip 5V (S8050)** | Chân `B` (qua trở 1kΩ) | **`GPIO 14`** | Chân `C` nối cực âm còi (`-`), cực dương còi (`+`) nối `5V`, chân `E` nối `GND` |

---

## 4. Logic hoạt động Firmware ESP32

Toàn bộ logic nhúng nằm gọn trong [`firmware/src/main.cpp`](firmware/src/main.cpp) (~290 dòng, không sử dụng `delay()` dài gây treo vòng lặp):

1. **Đo khoảng cách vật cản (HC-SR04):**
   - Đọc mỗi `200 ms` (timeout `25 ms` ≈ 4m, lọc nhiễu ngoài `[2 cm, 400 cm]`).
   - Khi `frontCM > 0 && frontCM < 50.0 cm` → bật trạng thái `obstacleDanger`.
2. **Xử lý nút SOS (`GPIO 13`, chống dội `40 ms`):**
   - **Nhấn giữ liên tục `≥ 3 giây`:** Kích hoạt `sosActive = true`, tắt trạng thái tìm gậy nếu có, đẩy sự kiện `"SOS"` vào hàng đợi gửi MQTT QoS 1.
   - **Nhấn ngắn (nhả trước 3s):** Nếu đang hú SOS → tắt `sosActive = false` và gửi sự kiện `"CANCEL"`. Nếu đang kêu tìm gậy → tắt tìm gậy.
3. **Hàng đợi sự kiện an toàn (`EVENT_QUEUE_CAP = 8`):**
   - Nếu lúc bấm SOS mà Wi-Fi/MQTT tạm mất kết nối, sự kiện không bị mất; ngay khi MQTT nối lại, ESP32 tự gửi bù với `event_id` duy nhất (`cane-01-<MAC>-<bootNonce>-<counter>`).
4. **Hẹn giờ tìm gậy non-blocking (`FIND_CANE`):**
   - Khi nhận lệnh `{"cmd":"FIND_CANE"}` từ MQTT, ghi nhận `findCaneStartMs = now` và bật `findCaneActive = true`.
   - Kiểm tra hết 5 giây bằng phép trừ an toàn chống tràn `millis()`: `!(now - findCaneStartMs < 5000)`.
5. **Bảng thứ tự ưu tiên điều khiển còi chip 5V (`GPIO 14`):**

| Mức ưu tiên | Trạng thái | Kiểu phát âm của còi | Ghi chú |
| :-: | :--- | :--- | :--- |
| **1 (Cao nhất)** | `sosActive == true` | **Hú liên tục** (`HIGH`) | Không bao giờ bị `FIND_CANE` ghi đè hoặc tắt sau 5s |
| **2** | `findCaneActive == true` | **Bíp nhịp 0.2s ON / 0.2s OFF** | Tự tắt sau đúng `5 giây` |
| **3** | `obstacleDanger == true` (`< 50 cm`) | **Bíp nhanh 0.1s ON / 0.1s OFF** | Cảnh báo vật cản phía trước |
| **4** | Bình thường | **Im lặng** (`LOW`) | — |

---

## 5. Đặc tả giao thức MQTT (Uplink & Downlink)

Broker: **Eclipse Mosquitto** — cổng `1883` (`infra/mosquitto.conf`, chế độ LAN nội bộ).

| Chiều | Topic | QoS | Retain | Tần suất / Kích hoạt | Payload JSON mẫu |
| :--- | :--- | :-: | :-: | :--- | :--- |
| **ESP32 → Server** | `smartcane/cane-01/telemetry` | `0` | `false` | Mỗi `1 giây` | `{"device_id":"cane-01","distance_cm":42.5,"sos_active":false}` *(hoặc `"distance_cm":null`)* |
| **ESP32 → Server** | `smartcane/cane-01/events` | `1` | `false` | Khi bật/tắt SOS | `{"event_id":"cane-01-A1B2C3D4-12345678-1","device_id":"cane-01","type":"SOS"}` *(hoặc `"CANCEL"`)* |
| **ESP32 → Server** | `smartcane/cane-01/status` | `0` | `true` | Connect / LWT | `online` / `offline` |
| **Server → ESP32** | `smartcane/cane-01/commands` | `1` | `false` | Khi bấm nút trên App | `{"cmd":"FIND_CANE"}` hoặc `{"cmd":"CANCEL_SOS"}` |

---

## 6. Đặc tả Backend API (Spring Boot — Cổng `8081`)

- **Phục vụ tĩnh Mobile App PWA:** `GET /` (tự trỏ tới `frontend/index.html` qua cấu hình `spring.web.resources.static-locations: file:../frontend/,file:frontend/,classpath:/static/`).
- **CORS:** Mở `@CrossOrigin(originPatterns = "*")` trên toàn bộ controller để điện thoại truy cập mượt trong mạng LAN/Hotspot.

### Các Endpoint chính
| Method | Endpoint | Mô tả |
| :-: | :--- | :--- |
| `GET` | `/api/devices/{id}/status` | Trạng thái `online` (kiểm tra telemetry mới nhất trong 15s) |
| `GET` | `/api/devices/{id}/telemetry/latest` | Bản ghi khoảng cách & trạng thái SOS mới nhất |
| `GET` | `/api/devices/{id}/telemetry?from=&to=&limit=` | Lịch sử telemetry theo khoảng thời gian ISO-8601 |
| `GET` | `/api/devices/{id}/incidents?limit=15` | Danh sách sự kiện `SOS` / `CANCEL` gần nhất |
| `GET` | `/api/devices/{id}/stream` | Luồng **SSE Realtime** đẩy ngay các event `connected`, `status`, `telemetry`, `incident`, `heartbeat` |
| **`POST`** | **`/api/devices/{id}/commands`** | **Gửi lệnh 2 chiều xuống ESP32** (`id` validate theo `[A-Za-z0-9_-]{1,64}`, chỉ nhận `FIND_CANE` hoặc `CANCEL_SOS`) |

#### Ví dụ test lệnh 2 chiều bằng `curl`
```bash
# Gửi lệnh Tìm gậy (5 giây)
curl -X POST http://localhost:8081/api/devices/cane-01/commands \
  -H "Content-Type: application/json" \
  -d '{"cmd":"FIND_CANE"}'

# Phản hồi thành công (HTTP 200):
# {"status":"sent","deviceId":"cane-01","cmd":"FIND_CANE","topic":"smartcane/cane-01/commands"}

# Gửi lệnh Tắt báo động SOS từ xa
curl -X POST http://localhost:8081/api/devices/cane-01/commands \
  -H "Content-Type: application/json" \
  -d '{"cmd":"CANCEL_SOS"}'
```

### Cảnh báo Telegram (`TelegramNotificationService.java`)
- Chạy bất đồng bộ (`@Async`) sau khi sự kiện lưu thành công vào PostgreSQL (`@TransactionalEventListener(AFTER_COMMIT)`), tự thử lại tối đa 3 lần.
- Chỉ gửi cho sự kiện `SOS` với mẫu tiếng Việt gọn (không còn dòng báo lỗi thiếu GPS):
```text
🚨 CẢNH BÁO SOS KHẨN CẤP

Thiết bị: cane-01
Thời gian: 2026-12-04T06:30:00Z (UTC)
Vui lòng kiểm tra và hỗ trợ người sử dụng ngay.
Mã sự kiện: cane-01-XXXXXXXX-XXXXXXXX-1
```

---

## 7. Ứng dụng Mobile App PWA (`frontend/`)

- **Giao diện dọc tối ưu điện thoại:**
  - **2 thẻ số liệu:** Khoảng cách vật cản (`cm`, thanh mức & cảnh báo `< 50 cm`) và Trạng thái SOS (`AN TOÀN` / `KHẨN CẤP SOS` + trạng thái còi).
  - **Khu Điều khiển gậy (IoT 2 chiều):** 2 nút lớn dễ chạm **🔔 Tìm gậy (5s)** và **🛑 Tắt báo động SOS**, có khóa chống bấm lặp và dòng phản hồi trạng thái.
  - **Banner khẩn cấp đỏ:** Tự bật khi có SOS kèm nút tắt nhanh và âm báo trên trình duyệt.
  - **Lịch sử sự kiện thời gian thực** + **Bảng sơ đồ chân 3 linh kiện & MQTT topics**.
  - **Chế độ Demo Offline:** Bấm vào nút trạng thái Backend trên thanh tiêu đề để đổi URL Backend hoặc thử nhanh 3 trạng thái (*Bình thường / Vật cản 28cm / Báo động SOS*) khi chưa nối mạch thật.
- **PWA chuẩn cài đặt App:** Gồm `manifest.json`, `sw.js` (không cache `/api/`, đăng ký an toàn trong `if ('serviceWorker' in navigator)` để không báo lỗi trên HTTP LAN) và 2 icon PNG thật (`frontend/icons/icon-192.png`, `frontend/icons/icon-512.png`).

---

## 8. Cấu trúc mã nguồn dự án

```text
IOTcuoiki/
├── firmware/                         # Phần mềm nhúng ESP32 (PlatformIO / Arduino)
│   ├── platformio.ini                # Cấu hình board esp32dev + ArduinoMqttClient
│   ├── include/
│   │   ├── PinConfig.h               # Định nghĩa đúng 4 chân GPIO (25, 26, 13, 14)
│   │   ├── WifiSecrets.example.h     # File mẫu cấu hình Wi-Fi & IP MQTT Broker
│   │   └── WifiSecrets.h             # (Local, gitignored) Thông tin Wi-Fi thật khi nạp
│   └── src/
│       └── main.cpp                  # Logic đo HC-SR04, nút SOS, còi 5V & MQTT 2 chiều
├── backend/                          # Server Spring Boot 3.3.13 (Java 21, cổng 8081)
│   ├── pom.xml
│   └── src/
│       ├── main/java/vn/edu/ptit/smartcane/
│       │   ├── api/
│       │   │   ├── CommandApi.java   # POST /api/devices/{id}/commands (FIND_CANE / CANCEL_SOS)
│       │   │   └── ReadApi.java      # REST đọc status, telemetry, incidents (CORS *)
│       │   ├── config/               # MqttConfig (inbound + outbound QoS 1), TelegramAsyncConfig
│       │   ├── model/ & repo/        # JPA Entity & Repository (PostgreSQL)
│       │   ├── realtime/             # RealtimeApi (SSE /stream), RealtimeHub, RealtimeBridge
│       │   └── service/              # MessageService, TelegramNotificationService
│       ├── main/resources/
│       │   └── application.yml       # Cổng 8081, DB 5433, MQTT 1883, static-locations frontend/
│       └── test/java/...             # 17 Unit tests (CommandApiTest, MessageServiceTest, TelegramTest)
├── frontend/                         # Mobile App PWA (phục vụ trực tiếp qua cổng 8081)
│   ├── index.html                    # Giao diện dọc tối giản 2 thẻ + 2 nút điều khiển + log
│   ├── style.css                     # Dark-glassmorphism mobile-first CSS
│   ├── app.js                        # SSE realtime, REST fallback, gửi lệnh JSON, đăng ký SW
│   ├── manifest.json                 # Khai báo cài đặt PWA standalone
│   ├── sw.js                         # Service Worker tối giản (bypass /api/)
│   └── icons/                        # icon-192.png & icon-512.png
├── infra/
│   ├── compose.yaml                  # Docker Compose: Mosquitto (:1883) + PostgreSQL 16 (:5433)
│   └── mosquitto.conf                # Cấu hình Mosquitto LAN nội bộ
├── .env.example                      # Biến môi trường mẫu (copy thành .env)
└── README.md                         # Tài liệu kỹ thuật chi tiết (file này)
```

---

## 9. Hướng dẫn cài đặt & Chạy Demo từ A–Z

### Yêu cầu môi trường trên máy tính Windows
- **Docker Desktop** (để chạy Mosquitto + PostgreSQL)
- **Java 21 (JDK 21)** và **Apache Maven (`mvn`)**
- **VS Code + PlatformIO IDE** (hoặc Arduino IDE kèm thư viện `ArduinoMqttClient`) để nạp code ESP32
- **Điện thoại phát Hotspot 4G (băng tần 2.4 GHz)** dùng chung cho cả Laptop và ESP32 khi demo

### Bước 1: Chuẩn bị 2 file cấu hình cục bộ (không commit lên Git)
1. **File `.env` ở thư mục gốc** (copy từ `.env.example`):
   ```env
   POSTGRES_DB=smartcane
   POSTGRES_USER=smartcane
   POSTGRES_PASSWORD=smartcane123
   DB_URL=jdbc:postgresql://localhost:5433/smartcane
   DB_USER=smartcane
   DB_PASSWORD=smartcane123
   MQTT_URL=tcp://localhost:1883
   TELEGRAM_BOT_TOKEN=
   TELEGRAM_CHAT_ID=
   SERVER_PORT=8081
   ```
2. **File `firmware/include/WifiSecrets.h`** (copy từ `firmware/include/WifiSecrets.example.h`):
   - Chạy `ipconfig` trên PowerShell để xem địa chỉ **IPv4** của máy tính (ví dụ `192.168.137.1` hoặc `192.168.43.xxx` khi nối Hotspot 4G).
   ```cpp
   #pragma once
   #define WIFI_SSID "TEN_HOTSPOT_2_4GHZ"
   #define WIFI_PASSWORD "MAT_KHAU_HOTSPOT"
   #define MQTT_HOST "192.168.x.x"   // IPv4 của laptop
   #define MQTT_PORT 1883
   ```

### Bước 2: Mở Windows Firewall (chỉ cần chạy 1 lần với PowerShell Administrator)
```powershell
New-NetFirewallRule -DisplayName "SmartCane Demo 8081-1883" -Direction Inbound -Protocol TCP -LocalPort 8081,1883 -Action Allow
```

### Bước 3: Chạy đúng 3 lệnh khởi động hệ thống
```powershell
# Lệnh 1: Bật Mosquitto MQTT (1883) & PostgreSQL (5433)
docker compose --env-file .env -f infra/compose.yaml up -d

# Lệnh 2: Khởi động Backend Spring Boot + giao diện PWA trên cổng 8081
mvn -f backend/pom.xml spring-boot:run

# Lệnh 3: Nạp firmware vào ESP32 (mở cửa sổ terminal thứ 2 hoặc bấm Upload trong PlatformIO IDE)
pio run -d firmware -t upload
```

### Bước 4: Mở App trên điện thoại & cài PWA
1. Đảm bảo điện thoại và laptop đang chung mạng Wi-Fi / Hotspot 4G.
2. Mở **Chrome** trên điện thoại, truy cập: **`http://<IPv4-máy-tính>:8081`**.
3. Giao diện tự kết nối `LIVE` qua SSE (không cần gõ lại IP).
4. Bấm menu `⋮` của Chrome → **Thêm vào màn hình chính (Add to Home screen)** để mở toàn màn hình như Mobile App.

### Kiểm thử Unit Test Backend
```powershell
mvn -f backend/pom.xml test
# Kết quả kỳ vọng: Tests run: 17, Failures: 0, Errors: 0, Skipped: 0 — BUILD SUCCESS
```

---

## 10. Kịch bản kiểm thử khi bảo vệ trước giảng viên

| STT | Kịch bản demo | Thao tác | Kết quả mong đợi |
| :-: | :--- | :--- | :--- |
| **1** | **Cảnh báo vật cản (`< 50 cm`)** | Đưa tay / vật cản lại gần HC-SR04 dưới 50 cm | Còi trên gậy bíp nhanh `0.1s/0.1s`; thẻ **Khoảng Cách Vật Cản** trên điện thoại cập nhật thời gian thực và đổi sang đỏ `⚠️ VẬT CẢN GẦN` |
| **2** | **Báo động khẩn cấp SOS** | Nhấn giữ nút SOS trên gậy `3 giây` | Còi hú liên tục; App bật banner đỏ `🚨 CẢNH BÁO SOS KHẨN CẤP`, ghi lịch sử sự kiện; Telegram nhận thông báo SOS tiếng Việt |
| **3** | **Tìm gậy từ xa (`FIND_CANE`)** | Khi gậy ở trạng thái bình thường, bấm **🔔 Tìm gậy** trên điện thoại | App gửi `POST /commands` `{"cmd":"FIND_CANE"}` → ESP32 nhận lệnh qua MQTT, còi bíp nhịp đúng **5 giây** rồi tự tắt |
| **4** | **Tắt báo động từ xa (`CANCEL_SOS`)** | Khi gậy đang hú SOS, bấm **🛑 Tắt báo động SOS** trên điện thoại | ESP32 tắt còi ngay lập tức, gửi ngược event `CANCEL`; banner đỏ trên App tự tắt và ghi nhận lịch sử |
| **5** | **Kiểm tra an toàn ưu tiên SOS** | Khi gậy đang hú SOS, thử bấm **🔔 Tìm gậy** | Còi SOS vẫn tiếp tục hú liên tục, không bị `FIND_CANE` ghi đè hay tự tắt sau 5 giây |

---

## 11. Xử lý lỗi thường gặp khi Demo

- **ESP32 không kết nối được Wi-Fi:** Kiểm tra Hotspot điện thoại đang bật băng tần **2.4 GHz** (ESP32 không hỗ trợ 5 GHz) và đúng mật khẩu trong `WifiSecrets.h`.
- **ESP32 báo `[MQTT] Loi ket noi`:** Kiểm tra lại IP máy tính bằng `ipconfig`, cập nhật `MQTT_HOST` trong `WifiSecrets.h`, và chắc chắn đã chạy lệnh mở Firewall cổng `1883` + Docker Mosquitto đang chạy.
- **Điện thoại không mở được `http://<IP>:8081`:** Kiểm tra Backend đã chạy (`Started SmartCaneApplication`) và Windows Firewall đã mở cổng `8081`.
- **Backend báo lỗi kết nối DB khi khởi động:** Kiểm tra đã có file `.env` ở thư mục gốc và container `postgres` đang chạy (`docker ps`).
