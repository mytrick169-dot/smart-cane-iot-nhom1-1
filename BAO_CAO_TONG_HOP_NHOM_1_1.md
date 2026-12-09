# TÀI LIỆU TỔNG HỢP KỸ THUẬT & DỮ LIỆU VIẾT BÁO CÁO ĐỒ ÁN CUỐI KỲ IoT

> **Tên đề tài:** Hệ thống Gậy Thông Minh Hỗ Trợ Người Khiếm Thị & Ứng dụng Android Native Giám sát cho Người thân (**Smart Cane Care**)
> **Học phần:** Internet vạn vật (IoT) — Học viện Công nghệ Bưu chính Viễn thông (PTIT)
> **Nhóm thực hiện:** Nhóm 1.1 (tách từ Nhóm BTL 14 — Lớp 05)
> **Giảng viên hướng dẫn:** TS. Nguyễn Tài Tuyên
> **Kho mã nguồn (GitHub):** `https://github.com/mytrick169-dot/smart-cane-iot-nhom1-1`
> **Mục đích tài liệu:** Tài liệu này tổng hợp đầy đủ, chính xác 100% kiến trúc, phần cứng, phần mềm, thuật toán, API, kiểm thử và kịch bản triển khai thực tế từ mã nguồn để hỗ trợ biên soạn báo cáo đồ án cuối kỳ và chuẩn bị bảo vệ.

---

## CHƯƠNG 1. TỔNG QUAN ĐỀ TÀI & PHÂN CHIA KẾ THỪA

### 1.1. Đặt vấn đề & Mục tiêu
Người khiếm thị khi di chuyển ngoài trời thường đối mặt với nhiều rủi ro kết hợp cùng lúc (vật cản phía trước, hố sâu/bậc thang, trời tối, trượt ngã, đi lạc hoặc về nhà muộn). Trong giai đoạn giữa kỳ (BTL 14), nhóm 4 sinh viên đã hoàn thiện nguyên mẫu phần cứng gậy thông minh dùng ESP32 và luồng đẩy dữ liệu MQTT cơ bản lên trình duyệt web.

Ở giai đoạn **đồ án cuối kỳ**, nhóm tách thành **Nhóm 1.1** và **Nhóm 1.2** theo yêu cầu kế thừa **30%–70%** từ nền tảng chung. **Nhóm 1.1** lựa chọn hướng phát triển sản phẩm thực tiễn cho **người thân chăm sóc (Caregiver)** bằng một **ứng dụng di động Android Native viết bằng Java thuần (`Smart Cane Care`)**, tập trung vào:
1. **Không mua thêm linh kiện và không thay đổi firmware ESP32 V4 đã ổn định**, giúp cả 2 nhóm cùng demo trên duy nhất 1 cây gậy vật lý.
2. **Xử lý thông minh phía phần mềm (Software-Defined Intelligence):** Khai thác tối đa dữ liệu từ các cảm biến có sẵn để bổ sung 3 tính năng mới thiết thực (**#9 Đánh giá nguy hiểm đa cảm biến**, **#12 Tự kiểm tra thiết bị trước khi ra ngoài**, **#15 Hẹn giờ chuyến đi & Cảnh báo quá hạn về nhà**).
3. **Trải nghiệm Native Android thực sự** (không dùng WebView): Thông báo khẩn cấp độ ưu tiên cao (`IMPORTANCE_HIGH`), rung điện thoại, chuông báo động, đọc cảnh báo giọng nói tiếng Việt (`TextToSpeech`), gọi khẩn cấp 1 chạm, chỉ đường Google Maps, hủy còi SOS từ xa và **tự cập nhật ứng dụng qua mạng (In-App OTA)** nhờ CI/CD GitHub Actions.

### 1.2. Bảng phân định Phần kế thừa (~65%) vs Phần phát triển mới của Nhóm 1.1 (~35%)

| Hạng mục | Tỷ lệ | Chi tiết kỹ thuật | Tệp mã nguồn tương ứng |
| :--- | :---: | :--- | :--- |
| **Phần cứng gậy thông minh** | Kế thừa (~65% tổng hệ thống) | Giữ nguyên 100% mạch đã lắp: ESP32 DevKit, 2× HC-SR04, MPU6050, GPS NEO-6M, LDR + LED, Motor rung DC 1027, Còi 5V S8050, Nút nhấn SOS, 2× Pin 18650 + TP4056 + MT3608. *(Ghi chú: cảm biến mực nước được loại bỏ khỏi giao diện giám sát của Nhóm 1.1 để tập trung vào các cảm biến hoạt động ổn định nhất).* | `firmware/include/PinConfig.h`, `firmware/src/main.cpp` |
| **Firmware nhúng ESP32 V4** | Kế thừa | Giữ nguyên 100% firmware commit `081f117` (đọc cảm biến 200ms/lần, phát telemetry 1s/lần qua MQTT, phát sự kiện QoS 1, nhận lệnh `CANCEL_SOS`). | `firmware/src/main.cpp`, `firmware/src/SafetyModule.cpp` |
| **Hạ tầng truyền thông & Lưu trữ lõi** | Kế thừa | Mosquitto MQTT Broker (`1883`), Spring Boot 3.3.13 (Java 21), JPA entities (`TelemetryRecord`, `IncidentRecord`), SSE Hub (`RealtimeHub`), Telegram Bot tiếng Việt. | `backend/src/main/java/vn/edu/ptit/smartcane/service/MessageService.java`, `realtime/RealtimeHub.java` |
| **Ứng dụng Android Native (`Smart Cane Care`)** | **Phát triển mới (~35%)** | Viết mới hoàn toàn bằng **Java thuần** (compileSdk 35, minSdk 24), 4 Tab giao diện tối hiện đại, kết nối trực tiếp REST + SSE tới Backend qua mạng LAN/Wi-Fi. | `android-app/app/src/main/java/vn/edu/ptit/smartcane/care/*.java` |
| **3 Tính năng thông minh (#9, #12, #15)** | **Phát triển mới** | Thuật toán trộn rủi ro đa cảm biến `0–100` (`RiskAnalyzer`), tự kiểm tra 6 tiêu chí trước khi ra đường (`runSelfCheck`), hẹn giờ chuyến đi & báo động quá hạn về nhà (`MainActivity` + `AlertHelper`). | `RiskAnalyzer.java`, `MainActivity.java`, `AlertHelper.java` |
| **Hệ thống cảnh báo Native & OTA Self-Update** | **Phát triển mới** | `NotificationChannel` ưu tiên cao, `Vibrator`, `RingtoneManager`, `TextToSpeech` tiếng Việt; cơ chế tự cập nhật APK qua GitHub Releases `version.json` + `FileProvider` + CI/CD GitHub Actions. | `AlertHelper.java`, `UpdateManager.java`, `.github/workflows/main.yml` |
| **Backend mở rộng & Đóng gói Demo** | **Phát triển mới** | Thêm `AnalyticsApi` (`GET /summary?hours=24`), chuẩn hóa `CommandApi` (`CANCEL_SOS` QoS 1 + regex device ID), mở CORS `*`, profile `local` dùng H2 Embedded, Unit Test JUnit/MockMvc, bộ script 1-click demo chung 1 cây gậy (`BAT-DEMO-NHOM-1-1.bat`). | `AnalyticsApi.java`, `CommandApi.java`, `application-local.yml`, `tools/*.ps1`, `backend/src/test/...` |

---

## CHƯƠNG 2. KIẾN TRÚC TỔNG THỂ & PHẦN CỨNG KẾ THỪA

### 2.1. Sơ đồ kiến trúc End-to-End

```mermaid
flowchart TB
    subgraph HW["1. Thiết bị biên — Gậy ESP32 (Firmware V4)"]
        S1["2× HC-SR04 (Trước & Dưới)"]
        S2["MPU6050 I2C (Góc nghiêng/Ngã)"]
        S3["GPS NEO-6M UART2 (Tọa độ)"]
        S4["LDR DO + LED đêm"]
        S5["Nút SOS + Motor rung + Còi 5V"]
        MCU["ESP32 DevKit (Wi-Fi 2.4GHz)"]
        S1 & S2 & S3 & S4 & S5 --> MCU
    end

    subgraph BROKER["2. Trung gian truyền thông"]
        MOSQ["Eclipse Mosquitto MQTT Broker\nTCP 0.0.0.0:1883"]
    end

    subgraph BACKEND["3. Backend — Spring Boot 3.3.13 (Java 21, Port 8081)"]
        MS["MessageService (MQTT Inbound)"]
        HUB["RealtimeHub + RealtimeApi (SSE /stream)"]
        READ["ReadApi (REST Latest / History / Status)"]
        ANA["AnalyticsApi (GET /summary?hours=24)"]
        CMD["CommandApi (POST /commands, /cancel-sos)"]
        TG["TelegramNotificationService"]
        DB[("CSDL: PostgreSQL 16 hoặc H2 Embedded (profile local)")]
        MS --> DB
        MS --> HUB
        MS --> TG
        DB --> READ & ANA
    end

    subgraph MOBILE["4. Ứng dụng Android Native — Smart Cane Care (Java)"]
        API["ApiClient (REST + SSE Stream)"]
        RISK["RiskAnalyzer (#9 Risk Fusion, #12 Self-Check)"]
        UI["MainActivity (4 Tab + #15 Trip Timer)"]
        ALT["AlertHelper (Notification, Rung, Chuông, TTS Việt)"]
        OTA["UpdateManager (In-App OTA)"]
        API --> UI
        UI --> RISK & ALT & OTA
    end

    GH["GitHub Actions + GitHub Releases\n(Auto Build APK + version.json)"]

    MCU -- "Publish: smartcane/cane-01/telemetry (1s)\nsmartcane/cane-01/events (QoS 1)" --> MOSQ
    MOSQ -- "Subscribe: smartcane/cane-01/commands\nPayload: CANCEL_SOS (QoS 1)" --> MCU
    MOSQ <--> MS
    CMD -- "Publish QoS 1" --> MOSQ
    HUB & READ & ANA <--> API
    API -- "POST /commands/cancel-sos" --> CMD
    GH -. "Kiểm tra & tải APK tự động" .-> OTA
```

### 2.2. Bảng đấu nối phần cứng ESP32 (theo `firmware/include/PinConfig.h`)

| STT | Linh kiện / Mô-đun | Giao tiếp / Chân ESP32 | Thông số xử lý trong Firmware V4 |
| :-: | :--- | :--- | :--- |
| 1 | Siêu âm **HC-SR04 phía trước** | `TRIG: GPIO 25`, `ECHO: GPIO 26` | Ngưỡng vật cản `< 50.0 cm` → kích hoạt còi bíp + motor rung theo chu kỳ `1s ON / 3s OFF`. |
| 2 | Siêu âm **HC-SR04 hướng xuống** | `TRIG: GPIO 18`, `ECHO: GPIO 19` | Ngưỡng hố/mép bậc thang `> 25.0 cm` → phát hiện nguy cơ hụt chân. |
| 3 | Cảm biến gia tốc/con quay **MPU6050** | I2C `SDA: GPIO 21`, `SCL: GPIO 22` (`0x68`) | Tính góc nghiêng `tilt_angle`; nghiêng `≥ 70°` kéo dài 10 giây → phát sự kiện `CANE_FALL_ALERT` (QoS 1). |
| 4 | Định vị **GPS NEO-6M** | UART2 `RX2: GPIO 16`, `TX2: GPIO 17` (`9600 bps`) | Giải mã NMEA bằng `TinyGPSPlus`; chỉ đánh dấu `gps_valid=true` khi fix age `≤ 10.000 ms`. |
| 5 | Quang trở **LDR** & **Đèn LED ban đêm** | `LDR DO: GPIO 34`, `LED: GPIO 32` (trở 220Ω) | Phát hiện trời tối (`light_level = 1`) → tự động bật đèn LED cảnh báo ban đêm (`led_on = true`). |
| 6 | **Motor rung DC 1027** | `GPIO 27` | Rung nhịp khi có vật cản; rung liên tục khi `SOS` hoặc gậy đổ. |
| 7 | **Còi chip 5V** (kích qua Transistor S8050) | `GPIO 14` | Bíp nhanh khi gặp vật cản; hú liên tục khi `SOS` / `CANE_FALL_ALERT`. |
| 8 | **Nút nhấn SOS** | `GPIO 13` (`INPUT_PULLUP`) | Nhấn giữ 3 giây → gửi sự kiện `SOS`; nhấn ngắn khi đang báo động → hủy (`CANCEL`). |
| 9 | Hệ thống nguồn di động | 2× Pin Li-ion 18650 + mạch sạc TP4056 + mạch tăng áp MT3608 5V | Cấp nguồn 5V ổn định cho ESP32, cảm biến siêu âm, motor rung và còi. |

### 2.3. Giao thức MQTT & Định dạng bản tin JSON

- **Broker:** Eclipse Mosquitto (`TCP :1883`), hỗ trợ mạng LAN (`listener 1883 0.0.0.0`, `allow_anonymous true` trong môi trường demo nội bộ).
- **Danh sách Topic MQTT:**
  - `smartcane/{deviceId}/telemetry` (Uplink, chu kỳ 1 giây): Dữ liệu cảm biến định kỳ.
  - `smartcane/{deviceId}/events` (Uplink, QoS 1): Sự kiện khẩn cấp (`SOS`, `CANE_FALL_ALERT`, `CANCEL`).
  - `smartcane/{deviceId}/commands` (Downlink, QoS 1): Lệnh điều khiển từ người thân gửi xuống gậy (chuỗi thô `"CANCEL_SOS"`).
- **Ví dụ bản tin Telemetry chuẩn JSON:**
  ```json
  {
    "device_id": "cane-01",
    "distance_cm": 34.5,
    "distance_down_cm": 16.0,
    "tilt_angle": 12.0,
    "latitude": 20.980903,
    "longitude": 105.787438,
    "gps_valid": true,
    "light_level": 1,
    "led_on": true,
    "motor_on": true,
    "fall_warning": false,
    "sos_active": false
  }
  ```

---

## CHƯƠNG 3. THIẾT KẾ BACKEND SPRING BOOT & CƠ SỞ DỮ LIỆU

### 3.1. Công nghệ sử dụng
- **Ngôn ngữ & Framework:** Java 21 (Zulu JDK 21), Spring Boot `3.3.13`, Spring Data JPA, Spring Integration MQTT (Eclipse Paho).
- **Cơ sở dữ liệu linh hoạt 2 chế độ:**
  - Chế độ mặc định (Production / Docker): **PostgreSQL 16** (`localhost:5433/smartcane`).
  - Chế độ demo gọn nhẹ (`--spring.profiles.active=local`, file `backend/src/main/resources/application-local.yml`): **H2 File Database** (`jdbc:h2:file:./smartcane-local-db;MODE=PostgreSQL;AUTO_SERVER=TRUE`), chạy ngay không cần cài Docker hay PostgreSQL server.
- **Lắng nghe mạng LAN:** `server.address: 0.0.0.0`, `server.port: 8081`, mở `@CrossOrigin(originPatterns = "*")` trên toàn bộ API để app Android và các client LAN kết nối trực tiếp.

### 3.2. Danh sách API Backend (`backend/src/main/java/vn/edu/ptit/smartcane/`)

| Phương thức | Endpoint | Controller | Chức năng & Chi tiết triển khai |
| :---: | :--- | :--- | :--- |
| `GET` | `/api/devices/{id}/stream` | `RealtimeApi` | Kênh **Server-Sent Events (SSE)** đẩy liên tục các sự kiện `telemetry` và `incident` tới App Android theo thời gian thực ngay khi Backend nhận MQTT. |
| `GET` | `/api/devices/{id}/status` | `ReadApi` | Trả trạng thái `online` / `last_seen` dựa trên độ tươi dữ liệu (`ONLINE_THRESHOLD = 15s`). |
| `GET` | `/api/devices/{id}/telemetry/latest` | `ReadApi` | Lấy bản ghi cảm biến mới nhất của thiết bị (hoặc HTTP 404 nếu chưa có). |
| `GET` | `/api/devices/{id}/telemetry?from=&to=&limit=` | `ReadApi` | Truy vấn lịch sử telemetry theo khoảng thời gian ISO-8601 (tối đa 500 bản ghi). |
| `GET` | `/api/devices/{id}/incidents?limit=20` | `ReadApi` | Lấy lịch sử sự cố khẩn cấp (`SOS`, `CANE_FALL_ALERT`, `CANCEL`). |
| `GET` | `/api/devices/{id}/summary?hours=24` | **`AnalyticsApi` (Mới)** | Tổng hợp thống kê an toàn trong `1–168` giờ: tổng gói tin (`telemetryCount`), số lần gặp vật cản trước (`< 50cm`), số lần gặp hố/bậc (`> 25cm`), tỷ lệ đi ban đêm (`nightRatioPercent`), số lần motor rung, khoảng cách gần nhất (`minFrontDistanceCm`), góc nghiêng lớn nhất (`maxTiltAngle`), tổng số sự cố `SOS` / `CANE_FALL_ALERT` / `CANCEL`, và mảng tọa độ hành trình `gpsTrack` (tự động downsample tối đa 100 điểm). |
| `POST` | `/api/devices/{id}/commands/cancel-sos` | **`CommandApi` (Cập nhật)** | Kiểm tra định dạng `deviceId` bằng regex `[A-Za-z0-9_-]{1,64}`, xuất bản chuỗi `"CANCEL_SOS"` với **QoS 1** lên topic `smartcane/{id}/commands` để tắt còi/motor trên ESP32 từ xa. |
| `POST` | `/api/devices/{id}/commands` | **`CommandApi` (Cập nhật)** | Nhận JSON `{"cmd": "CANCEL_SOS"}`, từ chối mọi lệnh không hợp lệ bằng HTTP 400 (đảm bảo an toàn với firmware V4). |

### 3.3. Kiểm thử đơn vị Backend (Unit Testing)
Bộ kiểm thử tự động JUnit 5 + Spring MockMvc nằm trong `backend/src/test/java/vn/edu/ptit/smartcane/`:
- `AnalyticsApiTest.java`: Kiểm thử tính toán thống kê 24h, kiểm tra giới hạn `hours`, kiểm tra từ chối `deviceId` không hợp lệ và thuật toán downsample GPS track.
- `CommandApiTest.java`: Kiểm thử gửi lệnh `CANCEL_SOS` đúng topic/QoS 1, kiểm thử chặn lệnh lạ (HTTP 400) và chặn ký tự wildcard MQTT (`+`, `#`, `/`) trong `deviceId`.
- `MessageServiceTest.java`: Kiểm thử phân tích gói tin JSON telemetry/events, lọc gói tin lỗi và phát sự kiện lên `RealtimeHub`.
- `TelegramNotificationServiceTest.java`: Kiểm thử định dạng bản tin tiếng Việt và gửi bất đồng bộ.
- **Kết quả chạy `mvn -f backend/pom.xml test`:** **18/18 test case đạt (100% PASS)**.

---

## CHƯƠNG 4. THIẾT KẾ ỨNG DỤNG ANDROID NATIVE (`Smart Cane Care`)

### 4.1. Kiến trúc mã nguồn Android (`android-app/`)
- **Package:** `vn.edu.ptit.smartcane.care` | **Ngôn ngữ:** Java thuần | **SDK:** `compileSdk 35`, `targetSdk 35`, `minSdk 24` (Android 7.0+).
- **Cấu trúc 6 lớp Java cốt lõi (gọn nhẹ, dễ giải thích và bảo trì):**
  1. `MainActivity.java`: Điều phối giao diện 4 Tab (`BottomNavigationView`), vòng đời kết nối SSE (tự đồng bộ khi `onResume`, hiển thị nhịp gói tin `#seq`, phản hồi góc nghiêng tức thì `0ms` & trượt mượt siêu âm `90ms`), **Định vị GPS Lai (`Hybrid GPS` — ưu tiên GPS NEO-6M trên gậy, tự chuyển Android `LocationManager` A-GPS khi ở trong nhà)**, đồng hồ đếm ngược chuyến đi (#15), và 3 nút giả lập demo.
  2. `ApiClient.java`: Giao tiếp HTTP REST (`/status`, `/telemetry/latest`, `/summary`, `/incidents`, `/commands/cancel-sos`) tắt cache (`no-cache`) và luồng nền đọc **SSE (`/stream`)** tự động kết nối lại sau `800ms`.
  3. `RiskAnalyzer.java`: Cài đặt thuật toán **#9 Multi-Sensor Risk Fusion** và **#12 Pre-Trip Self-Check (6 tiêu chí)**.
  4. `AlertHelper.java`: Quản lý hệ thống cảnh báo Native Android (`NotificationChannel` mức `IMPORTANCE_HIGH`, `Vibrator` theo mẫu rung khẩn cấp `{0, 450, 200, 450, 200, 600}`, `RingtoneManager` phát chuông báo động, và `TextToSpeech` tiếng Việt `vi-VN`, có chống lặp cảnh báo trong 4 giây).
  5. `UpdateManager.java`: Quản lý tự cập nhật **In-App OTA** đọc `version.json` từ GitHub Releases `latest`, so sánh `remoteCode > BuildConfig.VERSION_CODE`, tải APK qua `HttpURLConnection` (hỗ trợ redirect GitHub CDN) và gọi trình cài đặt hệ thống qua `FileProvider`.
  6. `PrefsManager.java`: Lưu cấu hình người dùng bằng `SharedPreferences` (URL Backend mặc định `http://192.168.137.1:8081`, mã thiết bị `cane-01`, SĐT khẩn cấp mặc định `115`, tùy chọn bật/tắt Chuông & TTS).

### 4.2. Chi tiết 3 Tính năng Thông minh Phát triển mới của Nhóm 1.1

#### Tính năng #9 — Đánh Giá Nguy Hiểm Đa Cảm Biến (Multi-Sensor Risk Fusion)
Thay vì chỉ hiển thị từng con số cảm biến rời rạc, `RiskAnalyzer.evaluateRisk(...)` hợp nhất đồng thời tất cả tín hiệu để lượng hóa mức độ rủi ro theo thang điểm **`0 – 100`** (cắt trần tại 100):

| Yếu tố cảm biến phát hiện | Điều kiện kích hoạt | Trọng số cộng điểm |
| :--- | :--- | :---: |
| Khẩn cấp SOS hoặc Cảnh báo gậy đổ | `sosActive == true` hoặc `fallAlertActive == true` | **`+100`** |
| Vật cản phía trước gần | `0 < distance_cm < 50.0 cm` | **`+35`** |
| Hố sâu / mép bậc thang phía dưới | `distance_down_cm > 25.0 cm` | **`+35`** |
| Gậy nghiêng mạnh bất thường | `tilt_angle >= 45.0°` | **`+30`** |
| Di chuyển trong điều kiện trời tối | `light_level == 1` hoặc `led_on == true` | **`+20`** |

- **Phân ngưỡng 4 cấp độ trực quan:**
  - `0 – 24`: **🟢 AN TOÀN** — Các cảm biến ổn định.
  - `25 – 49`: **🟡 CẦN CHÚ Ý** — Xuất hiện 1 yếu tố đơn lẻ (ví dụ chỉ có vật cản trước hoặc chỉ trời tối).
  - `50 – 79`: **🟠 NGUY HIỂM CAO** — Có **từ 2 yếu tố nguy hiểm kết hợp đồng thời** (ví dụ: vật cản trước + trời tối = 55 điểm, hoặc vật cản + hố sâu = 70 điểm) → **Tự động phát giọng nói tiếng Việt (TTS)** cảnh báo chi tiết các yếu tố kết hợp.
  - `80 – 100`: **🔴 KHẨN CẤP** — Kích hoạt báo động SOS / Ngã hoặc tổ hợp 3+ rủi ro nghiêm trọng.

#### Tính năng #12 — Tự Kiểm Tra Thiết Bị Trước Khi Ra Đường (Pre-Trip Self-Check)
Trước khi người khiếm thị ra khỏi nhà, người thân chỉ cần bấm 1 nút trong Tab **An toàn**, hàm `RiskAnalyzer.runSelfCheck(...)` tự động đánh giá **6 tiêu chí phần cứng & kết nối**:
1. **Kết nối ESP32 & MQTT:** Kiểm tra trạng thái trực tuyến (`online == true`).
2. **HC-SR04 Phía trước (GPIO 25/26):** Kiểm tra đã có giá trị đo hợp lệ `> 0 cm`.
3. **HC-SR04 Hướng xuống (GPIO 18/19):** Kiểm tra đã có giá trị đo hợp lệ `> 0 cm`.
4. **MPU6050 Góc nghiêng (GPIO 21/22):** Kiểm tra cảm biến I2C phản hồi giá trị góc nghiêng.
5. **Quang trở LDR & Đèn LED ban đêm (GPIO 34/32):** Kiểm tra có dữ liệu trạng thái sáng/tối và LED.
6. **Định vị GPS Lai (`Hybrid GPS` — NEO-6M + A-GPS trong nhà):** Kiểm tra đã khóa vệ tinh (`gps_valid == true`) từ NEO-6M (GPIO 16/17) hoặc đã sẵn sàng định vị hỗ trợ trong nhà từ Android A-GPS (`LocationManager`).
- **Tiêu chuẩn kết luận:** Nếu thiết bị đang `online` và đạt **`≥ 4/6` tiêu chí** → kết luận **✅ GẬY SẴN SÀNG RA NGOÀI**, đồng thời đọc tóm tắt kết quả bằng **giọng nói tiếng Việt (TTS)**.

#### Tính năng #15 — Hẹn Giờ Chuyến Đi & Cảnh Báo Quá Hạn Về Nhà (Smart Trip Timer)
Giải quyết bài toán thực tế khi người khiếm thị đi dạo/đi chợ nhưng quá giờ dự kiến vẫn chưa về nhà (dù chưa bấm nút SOS):
- Người thân chọn nhanh thời lượng dự kiến: **`30 giây (Demo)`**, **`15 phút`**, **`30 phút`**, hoặc **`60 phút`**.
- Ứng dụng chạy `CountDownTimer` đếm ngược trực tiếp và cung cấp nút **🏠 Đã về nhà (Hủy hẹn giờ)**.
- Nếu đồng hồ về `00:00` mà người thân chưa xác nhận đã về nhà → ứng dụng tự động gọi `AlertHelper.triggerEmergencyAlert(...)`:
  - Bắn **Notification `IMPORTANCE_HIGH`** lên thanh trạng thái.
  - Kích hoạt **Rung + Chuông báo động + Đọc giọng nói tiếng Việt** cảnh báo quá giờ.
  - Hiển thị ngay nút **📞 Gọi khẩn cấp 1 chạm** và **🗺️ Mở Google Maps** dẫn thẳng tới tọa độ GPS mới nhất của cây gậy.

### 4.3. Quy trình CI/CD & Tự Cập Nhật Ứng Dụng Qua Mạng (In-App OTA)
- Tệp workflow `.github/workflows/main.yml` chạy tự động trên GitHub Actions mỗi khi có commit đẩy lên nhánh `main`:
  1. Thiết lập JDK 17 + Android SDK, tự động tăng mã phiên bản `VER_CODE = 10 + github.run_number`.
  2. Biên dịch và ký APK bằng keystore cố định `android-app/app/smartcane-dev.jks` để đảm bảo **không xung đột chữ ký số** khi cài đè bản mới.
  3. Sinh tệp `version.json` (chứa `versionCode`, `versionName`, `apkUrl`, `notes`) và phát hành tự động lên **GitHub Release tag `latest`**.
- Trên điện thoại, người dùng chỉ cần cài đặt file `.apk` **duy nhất 1 lần**. Mọi bản nâng cấp sau đó đều được `UpdateManager.java` tự phát hiện, tải về và cài đè ngay trong ứng dụng.

---

## CHƯƠNG 5. TRIỂN KHAI THỰC TẾ, DEMO CHUNG 1 GẬY & KẾT QUẢ KIỂM THỬ

### 5.1. Giải pháp Demo thực tế 2 nhóm chung 1 cây gậy (Không nạp lại ESP32)
Một bài toán thực tế quan trọng khi tách từ nhóm 4 người thành 2 nhóm (Nhóm 1.1 & Nhóm 1.2) là **cả 2 nhóm dùng chung 1 cây gậy vật lý duy nhất**, trong đó firmware ESP32 V4 được cấu hình cố định kết nối tới Wi-Fi điểm phát di động `msi mobile` (băng tần 2.4 GHz) và địa chỉ MQTT Broker `10.152.164.3:1883`.

Nhóm 1.1 đã giải quyết triệt để bài toán này bằng **bộ kịch bản tự động 1 chạm** (không sửa/nạp lại firmware):
- **`BAT-DEMO-NHOM-1-1.bat` → `tools/Enable-Demo-Nhom1-1.ps1`:**
  1. Xác nhận Laptop đã kết nối Wi-Fi `msi mobile` và kiểm tra tránh trùng IP `10.152.164.3`.
  2. Tự động gán IP tĩnh `10.152.164.3` (giữ nguyên Gateway động của hotspot) cho card Wi-Fi Laptop.
  3. Gộp về **1 tiến trình Windows Service Mosquitto duy nhất** mở trên `0.0.0.0:1883` (`allow_anonymous true`) — khắc phục hoàn toàn lỗi xung đột 2 broker (loopback vs LAN).
  4. Mở quy tắc Windows Firewall cho TCP `1883` và `8081` trên mọi Profile mạng (`Any`).
  5. Khởi chạy Backend Spring Boot (`profile local`, cổng `8081`) và kiểm tra trực tiếp gói tin LIVE từ ESP32.
- **`TAT-DEMO-TRA-IP-TU-DONG.bat` → `tools/Reset-WiFi-DHCP.ps1`:**
  - Trả card Wi-Fi Laptop về chế độ IP/DNS tự động (DHCP) sau khi kết thúc buổi demo để sử dụng mạng bình thường.

### 5.2. Bảng kết quả kiểm thử hệ thống

| STT | Hạng mục kiểm thử | Phương pháp kiểm thử | Kết quả |
| :-: | :--- | :--- | :---: |
| 1 | Kiểm thử đơn vị Backend (`mvn test`) | Chạy JUnit 5 + MockMvc cho `AnalyticsApiTest`, `CommandApiTest`, `MessageServiceTest`, `TelegramNotificationServiceTest`. | **ĐẠT (18/18 test pass)** |
| 2 | Kiểm tra phần cứng ESP32 qua Serial (`115200 bps`) | Cắm cổng USB CH340, xác nhận khởi động MPU6050 (`0x68`), đo HC-SR04 trước/dưới, đọc LDR, nhận chuỗi NMEA GPS, nối Wi-Fi `msi mobile`. | **ĐẠT (cảm biến hoạt động ổn định)** |
| 3 | Truyền dữ liệu End-to-End (MQTT → Backend → SSE → Android) | Bắn dữ liệu telemetry vào Mosquitto `1883` → quan sát cập nhật thời gian thực trên điện thoại Android qua Wi-Fi. | **ĐẠT (độ trễ < 1s, nhảy đủ thông số & điểm rủi ro)** |
| 4 | Tính năng #9 Risk Fusion | Kiểm thử tình huống vật cản `34.5 cm` (`+35`) + Trời tối/LED bật (`+20`) → điểm `55/100` (`🟠 NGUY HIỂM CAO`) + phát giọng nói tiếng Việt. | **ĐẠT** |
| 5 | Tính năng #12 Pre-Trip Self-Check | Kiểm tra quét 6 tiêu chí phần cứng/kết nối và đọc kết quả TTS. | **ĐẠT** |
| 6 | Tính năng #15 Smart Trip Timer | Chạy mốc `30s Demo` không bấm hủy → kích hoạt Notification ưu tiên cao + Rung + Chuông + TTS + Google Maps. | **ĐẠT** |
| 7 | Tự cập nhật In-App OTA qua GitHub Releases | Đẩy commit lên GitHub → Actions build APK v1.5.0 → mở app cũ tự hiện hộp thoại cập nhật và cài đè thành công không lỗi chữ ký. | **ĐẠT** |
| 8 | Định vị GPS Lai trong nhà (`Hybrid GPS`) & Độ nhạy góc nghiêng | Kiểm thử trong phòng học PTIT: app tự lấy tọa độ A-GPS thực tế (`20.980865, 105.787291`) & mở Google Maps; MPU6050 có tự hồi phục bus I2C chống nhiễu Motor rung, cập nhật mỗi `400ms`. | **ĐẠT** |

---

## CHƯƠNG 6. ĐÁNH GIÁ, HẠN CHẾ & HƯỚNG PHÁT TRIỂN

### 6.1. Ưu điểm đạt được
- **Tính thực tiễn & Kế thừa chuẩn mực:** Tận dụng 100% phần cứng đã lắp và firmware ESP32 V4 ổn định, không phát sinh chi phí linh kiện và không gây rủi ro hỏng mạch khi bảo vệ chung 2 nhóm.
- **Ứng dụng Android Native nhẹ, mượt, trực quan:** Giao diện tiếng Việt rõ ràng, cảnh báo đa giác quan (Hiển thị + Notification + Rung + Chuông + Giọng nói TTS) rất phù hợp cho người thân giám sát.
- **Quy trình kỹ thuật chuyên nghiệp:** Có kiểm thử đơn vị tự động (18/18), CI/CD tự động đóng gói APK, cập nhật OTA không cần cáp USB, và script tự động hóa cấu hình demo.

### 6.2. Hạn chế hiện tại
- Hệ thống hiện đang triển khai trên **mạng LAN / Wi-Fi cục bộ** (phụ thuộc điện thoại phát hotspot `msi mobile`), chưa triển khai lên máy chủ Cloud (VPS/MQTT TLS) để giám sát xuyên Internet từ xa.
- Khi thử nghiệm trong phòng kín, mô-đun GPS NEO-6M mất thời gian lấy tín hiệu vệ tinh (`GPS: NOFIX`), cần đưa ra khu vực thoáng ngoài trời để khóa tọa độ chính xác.
- Kênh truyền MQTT và HTTP trong môi trường demo nội bộ đang dùng kết nối không mã hóa (cleartext) để tối ưu độ trễ và tương thích firmware V4.

### 6.3. Hướng phát triển tương lai
1. **Triển khai Cloud & Bảo mật:** Đưa Backend Spring Boot + PostgreSQL + Mosquitto Broker (hỗ trợ MQTTS/TLS và xác thực user/pass) lên VPS/Cloud kèm HTTPS, đồng thời tích hợp **Firebase Cloud Messaging (FCM)** để nhận cảnh báo ngay cả khi ứng dụng Android bị đóng hoàn toàn.
2. **Nâng cấp định vị & Vùng an toàn (Geofencing):** Vẽ hàng rào địa lý trên bản đồ và tự động cảnh báo khi người khiếm thị đi ra khỏi bán kính an toàn quanh nhà.
3. **Tích hợp AI nhận diện vật cản & 4G/SIM trên gậy:** Bổ sung mô-đun SIM 4G (hoặc SIM7600) và camera mini nhận diện biển báo/đèn giao thông giúp gậy hoạt động độc lập hoàn toàn ngoài đường phố.

---

## PHỤ LỤC — DANH MỤC TỆP MÃ NGUỒN CHÍNH TRONG REPOSITORY

### A. Ứng dụng Android Native (`android-app/`)
- `android-app/app/src/main/java/vn/edu/ptit/smartcane/care/MainActivity.java` — Màn hình chính 4 Tab, luồng SSE, Trip Timer (#15), nút Demo & gọi khẩn cấp.
- `android-app/app/src/main/java/vn/edu/ptit/smartcane/care/RiskAnalyzer.java` — Thuật toán #9 Multi-Sensor Risk Fusion (`0–100`) & #12 Pre-Trip Self-Check (6 tiêu chí).
- `android-app/app/src/main/java/vn/edu/ptit/smartcane/care/AlertHelper.java` — Notification ưu tiên cao, Rung, Chuông báo động, TTS tiếng Việt.
- `android-app/app/src/main/java/vn/edu/ptit/smartcane/care/ApiClient.java` — Kết nối REST API & SSE `/stream`.
- `android-app/app/src/main/java/vn/edu/ptit/smartcane/care/UpdateManager.java` — In-App OTA Self-Update qua GitHub Releases.
- `android-app/app/src/main/java/vn/edu/ptit/smartcane/care/PrefsManager.java` — Lưu cấu hình `SharedPreferences`.
- `android-app/app/src/main/res/layout/activity_main.xml` — Giao diện XML 4 Tab Dark Theme.

### B. Backend Spring Boot (`backend/`)
- `backend/src/main/java/vn/edu/ptit/smartcane/api/AnalyticsApi.java` — API thống kê an toàn 24h (`GET /api/devices/{id}/summary`).
- `backend/src/main/java/vn/edu/ptit/smartcane/api/CommandApi.java` — API gửi lệnh hủy SOS từ xa (`CANCEL_SOS` QoS 1).
- `backend/src/main/java/vn/edu/ptit/smartcane/api/ReadApi.java` — API đọc trạng thái online, telemetry mới nhất, lịch sử & sự cố.
- `backend/src/main/java/vn/edu/ptit/smartcane/realtime/RealtimeApi.java` & `RealtimeHub.java` — Kênh đẩy thời gian thực SSE.
- `backend/src/main/java/vn/edu/ptit/smartcane/service/MessageService.java` — Xử lý bản tin MQTT vào DB và SSE.
- `backend/src/main/resources/application.yml` & `application-local.yml` — Cấu hình PostgreSQL & H2 Embedded (`local`).
- `backend/src/test/java/vn/edu/ptit/smartcane/...` — 4 bộ Unit Test (18/18 PASS).

### C. Firmware kế thừa, CI/CD & Kịch bản Demo
- `firmware/src/main.cpp`, `firmware/include/PinConfig.h`, `firmware/src/SafetyModule.cpp` — Firmware ESP32 V4 giữ nguyên từ commit `081f117`.
- `.github/workflows/main.yml` — CI/CD tự động build APK và phát hành GitHub Releases `latest` kèm `version.json`.
- `BAT-DEMO-NHOM-1-1.bat`, `TAT-DEMO-TRA-IP-TU-DONG.bat`, `tools/Enable-Demo-Nhom1-1.ps1`, `tools/Reset-WiFi-DHCP.ps1` — Bộ script tự động cấu hình mạng & chạy demo chung 1 cây gậy.
