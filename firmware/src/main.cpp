#include <Arduino.h>
#include <string.h>
#include <WiFi.h>
#include <esp_system.h>
#include <ArduinoMqttClient.h>

#include "WifiSecrets.h" // File cau hinh WiFi/MQTT cuc bo (xem WifiSecrets.example.h)
#ifndef MQTT_USERNAME
#define MQTT_USERNAME ""
#endif
#ifndef MQTT_PASSWORD
#define MQTT_PASSWORD ""
#endif
#include "PinConfig.h"

// ================= CAU HINH MQTT & THONG SO =================
static const char* DEVICE_ID       = "cane-01";
static const char* TELEMETRY_TOPIC = "smartcane/cane-01/telemetry";
static const char* EVENT_TOPIC     = "smartcane/cane-01/events";
static const char* STATUS_TOPIC    = "smartcane/cane-01/status";
static const char* COMMAND_TOPIC   = "smartcane/cane-01/commands";

static constexpr float    OBSTACLE_LIMIT_CM      = 50.0f; // Vat can < 50 cm -> coi bip
static constexpr uint32_t SOS_HOLD_MS            = 3000;  // Giu nut SOS 3s -> kich hoat
static constexpr uint32_t DEBOUNCE_MS            = 40;
static constexpr uint32_t FIND_CANE_DURATION_MS  = 5000;  // Tim gay keu bip 5s
static constexpr uint32_t SENSOR_INTERVAL_MS     = 200;
static constexpr uint32_t TELEMETRY_INTERVAL_MS  = 1000;
static constexpr uint32_t RETRY_INTERVAL_MS      = 5000;
static constexpr uint32_t SERIAL_LOG_INTERVAL_MS = 1000;

WiFiClient network;
MqttClient mqtt(network);

// ================= TRANG THAI HE THONG =================
float    frontCM           = -1.0f;
bool     obstacleDanger    = false;
bool     sosActive         = false;
bool     findCaneActive    = false;
uint32_t findCaneStartMs   = 0;

// Chong doi & dem thoi gian nhan giu nut SOS
bool     btnLastRaw        = HIGH;
bool     btnStableState    = HIGH;
uint32_t btnLastChangeMs   = 0;
uint32_t btnPressedAtMs    = 0;
bool     sosHoldTriggered  = false;

// Hang doi su kien nho (chong mat SOS khi tam mat MQTT)
static constexpr uint8_t EVENT_QUEUE_CAP = 8;
const char* eventQueue[EVENT_QUEUE_CAP];
uint8_t  eventHead         = 0;
uint8_t  eventCount        = 0;
uint32_t eventCounter      = 0;
uint32_t bootNonce         = 0;

uint32_t lastWifiAttempt   = 0;
uint32_t lastMqttAttempt   = 0;
uint32_t lastSensorRead    = 0;
uint32_t lastTelemetrySend = 0;
uint32_t lastSerialLog     = 0;

// ================= HANG DOI SU KIEN =================
void enqueueEvent(const char* eventType) {
  if (eventCount >= EVENT_QUEUE_CAP) {
    eventHead = (eventHead + 1) % EVENT_QUEUE_CAP;
    eventCount--;
  }
  eventQueue[(eventHead + eventCount) % EVENT_QUEUE_CAP] = eventType;
  eventCount++;
}

// ================= DO KHOANG CACH HC-SR04 =================
float readFrontDistanceCm() {
  digitalWrite(Pin::HC_FRONT_TRIG, LOW);
  delayMicroseconds(2);
  digitalWrite(Pin::HC_FRONT_TRIG, HIGH);
  delayMicroseconds(10);
  digitalWrite(Pin::HC_FRONT_TRIG, LOW);

  unsigned long duration = pulseIn(Pin::HC_FRONT_ECHO, HIGH, 25000); // timeout 25ms (~4m)
  if (duration == 0) return -1.0f;

  float cm = duration * 0.0343f / 2.0f;
  if (cm < 2.0f || cm > 400.0f) return -1.0f;
  return cm;
}

// ================= XU LY NUT NHAN SOS =================
void updateSosButton(uint32_t now) {
  const bool raw = digitalRead(Pin::SOS_BUTTON);
  if (raw != btnLastRaw) {
    btnLastRaw = raw;
    btnLastChangeMs = now;
  }

  if (now - btnLastChangeMs >= DEBOUNCE_MS && raw != btnStableState) {
    btnStableState = raw;
    if (btnStableState == LOW) {
      // Bat dau nhan nut
      btnPressedAtMs = now;
      sosHoldTriggered = false;
    } else {
      // Tha nut -> nhan ngan huy SOS (hoac dung tim gay)
      if (!sosHoldTriggered) {
        if (sosActive) {
          sosActive = false;
          findCaneActive = false;
          enqueueEvent("CANCEL");
          Serial.println("[SOS] Da huy bao dong bang nut nhan!");
        } else if (findCaneActive) {
          findCaneActive = false;
          Serial.println("[FIND_CANE] Da tat bang nut nhan.");
        }
      }
    }
  }

  // Giu nut >= 3 giay -> kich hoat SOS
  if (btnStableState == LOW && !sosHoldTriggered && (now - btnPressedAtMs >= SOS_HOLD_MS)) {
    sosHoldTriggered = true;
    sosActive = true;
    findCaneActive = false;
    enqueueEvent("SOS");
    Serial.println("[SOS] KICH HOAT BAO DONG SOS KHAN CAP!");
  }
}

// ================= WI-FI & MQTT =================
bool publishMessage(const char* topic, const char* payload, uint8_t qos, bool retained = false) {
  if (!mqtt.beginMessage(topic, retained, qos)) return false;
  mqtt.print(payload);
  return mqtt.endMessage() != 0;
}

void ensureWifi(uint32_t now) {
  if (WiFi.status() == WL_CONNECTED) return;
  if (lastWifiAttempt != 0 && now - lastWifiAttempt < RETRY_INTERVAL_MS) return;
  lastWifiAttempt = now;
  Serial.printf("[WIFI] Dang ket noi toi %s...\n", WIFI_SSID);
  WiFi.mode(WIFI_STA);
  WiFi.disconnect(false, false);
  delay(50);
  WiFi.setAutoReconnect(true);
  WiFi.begin(WIFI_SSID, WIFI_PASSWORD);
}

void ensureMqtt(uint32_t now) {
  if (WiFi.status() != WL_CONNECTED || mqtt.connected()) return;
  if (lastMqttAttempt != 0 && now - lastMqttAttempt < RETRY_INTERVAL_MS) return;
  lastMqttAttempt = now;

  String clientId = String("smartcane-esp32-") + WiFi.macAddress();
  clientId.replace(":", "");
  Serial.printf("[MQTT] Dang ket noi %s:%d...\n", MQTT_HOST, MQTT_PORT);
  mqtt.setId(clientId.c_str());

  if (mqtt.connect(MQTT_HOST, MQTT_PORT)) {
    Serial.println("[MQTT] Ket noi thanh cong!");
    mqtt.subscribe(COMMAND_TOPIC, 1);
    Serial.printf("[MQTT] Da subscribe: %s\n", COMMAND_TOPIC);
    publishMessage(STATUS_TOPIC, "online", 0, true);
  } else {
    Serial.printf("[MQTT] Loi ket noi, ma=%d\n", mqtt.connectError());
  }
}

bool payloadHasCommand(const String& payload, const char* cmd) {
  if (payload == cmd) return true;
  String quoted = String("\"") + cmd + "\"";
  return payload.indexOf("\"cmd\"") >= 0 && payload.indexOf(quoted) >= 0;
}

void handleMqttCommand(uint32_t now) {
  const int messageSize = mqtt.parseMessage();
  if (messageSize <= 0) return;

  const String topic = mqtt.messageTopic();
  String payload;
  payload.reserve(static_cast<size_t>(messageSize));
  while (mqtt.available()) payload += static_cast<char>(mqtt.read());
  payload.trim();

  Serial.printf("[MQTT CMD] topic=%s payload=%s\n", topic.c_str(), payload.c_str());
  if (topic != COMMAND_TOPIC) return;

  if (payloadHasCommand(payload, "CANCEL_SOS")) {
    sosActive = false;
    findCaneActive = false;
    enqueueEvent("CANCEL");
    Serial.println("[MQTT CMD] Da thuc thi CANCEL_SOS");
  } else if (payloadHasCommand(payload, "FIND_CANE")) {
    findCaneActive = true;
    findCaneStartMs = now;
    Serial.println("[MQTT CMD] Da thuc thi FIND_CANE (5s)");
  }
}

void publishPendingEvents() {
  while (mqtt.connected() && eventCount > 0) {
    const char* type = eventQueue[eventHead];
    char eventId[80];
    char payload[200];
    const uint32_t macSuffix = static_cast<uint32_t>(ESP.getEfuseMac() & 0xFFFFFFFF);
    snprintf(eventId, sizeof(eventId), "cane-01-%08lX-%08lX-%lu",
             static_cast<unsigned long>(macSuffix),
             static_cast<unsigned long>(bootNonce),
             static_cast<unsigned long>(++eventCounter));

    snprintf(payload, sizeof(payload),
             "{\"event_id\":\"%s\",\"device_id\":\"%s\",\"type\":\"%s\"}",
             eventId, DEVICE_ID, type);

    const bool ok = publishMessage(EVENT_TOPIC, payload, 1);
    Serial.printf("[EVENT] %s -> %s\n", payload, ok ? "OK" : "FAILED");
    if (!ok) break;

    eventHead = (eventHead + 1) % EVENT_QUEUE_CAP;
    eventCount--;
  }
}

void publishTelemetry(uint32_t now) {
  if (!mqtt.connected() || now - lastTelemetrySend < TELEMETRY_INTERVAL_MS) return;
  lastTelemetrySend = now;

  char distBuf[16];
  if (frontCM > 0) {
    snprintf(distBuf, sizeof(distBuf), "%.1f", frontCM);
  } else {
    snprintf(distBuf, sizeof(distBuf), "null");
  }

  char json[160];
  snprintf(json, sizeof(json),
           "{\"device_id\":\"%s\",\"distance_cm\":%s,\"sos_active\":%s}",
           DEVICE_ID, distBuf, sosActive ? "true" : "false");

  const bool ok = publishMessage(TELEMETRY_TOPIC, json, 0);
  Serial.printf("[TELEMETRY] %s %s\n", ok ? "OK" : "FAILED", json);
}

// ================= SETUP =================
void setup() {
  Serial.begin(115200);
  bootNonce = esp_random();
  if (bootNonce == 0) bootNonce = micros();

  // Cau hinh 3 linh kien ngoai vi
  pinMode(Pin::HC_FRONT_TRIG, OUTPUT);
  pinMode(Pin::HC_FRONT_ECHO, INPUT);
  digitalWrite(Pin::HC_FRONT_TRIG, LOW);

  pinMode(Pin::SOS_BUTTON, INPUT_PULLUP);
  btnLastRaw = digitalRead(Pin::SOS_BUTTON);
  btnStableState = btnLastRaw;

  pinMode(Pin::BUZZER_DRIVER, OUTPUT);
  digitalWrite(Pin::BUZZER_DRIVER, LOW);

  Serial.println("===========================================");
  Serial.println("  SMART CANE IoT - NHOM 1.1 (MINIMAL)      ");
  Serial.println("  HC-SR04 (25/26) | SOS (13) | Buzzer (14) ");
  Serial.println("===========================================");

  WiFi.mode(WIFI_STA);
  mqtt.setKeepAliveInterval(60000);
  mqtt.setConnectionTimeout(1000);
  if (strlen(MQTT_USERNAME) > 0) {
    mqtt.setUsernamePassword(MQTT_USERNAME, MQTT_PASSWORD);
  }
  const char* willPayload = "offline";
  mqtt.beginWill(STATUS_TOPIC, static_cast<unsigned short>(strlen(willPayload)), true, 0);
  mqtt.print(willPayload);
  mqtt.endWill();

  ensureWifi(millis());
}

// ================= LOOP =================
void loop() {
  const uint32_t now = millis();

  // 1. Cap nhat nut SOS (giu 3s bat, nhan ngan tat)
  updateSosButton(now);

  // 2. Doc cam bien HC-SR04 truoc moi 200ms
  if (now - lastSensorRead >= SENSOR_INTERVAL_MS) {
    lastSensorRead = now;
    frontCM = readFrontDistanceCm();
    obstacleDanger = (frontCM > 0 && frontCM < OBSTACLE_LIMIT_CM);
  }

  // 3. Kiem tra het han tim gay 5 giay (an toan tran millis)
  if (findCaneActive && !(now - findCaneStartMs < FIND_CANE_DURATION_MS)) {
    findCaneActive = false;
  }

  // 4. Dieu khien coi chip 5V (Uu tien: SOS > FIND_CANE > Vat can < 50cm)
  bool buzzerOn = false;
  if (sosActive) {
    buzzerOn = true; // Hu lien tuc
  } else if (findCaneActive) {
    buzzerOn = (((now - findCaneStartMs) % 400) < 200); // Bip tim gay 0.2s ON / 0.2s OFF
  } else if (obstacleDanger) {
    buzzerOn = ((now % 200) < 100); // Bip vat can 0.1s ON / 0.1s OFF
  }
  digitalWrite(Pin::BUZZER_DRIVER, buzzerOn ? HIGH : LOW);

  // 5. Duy tri Wi-Fi, MQTT, nhan lenh & gui du lieu
  if (WiFi.status() != WL_CONNECTED) {
    ensureWifi(now);
  } else {
    ensureMqtt(now);
    if (mqtt.connected()) {
      handleMqttCommand(now);
      publishTelemetry(now);
      publishPendingEvents();
    }
  }

  // 6. Log Serial moi 1 giay de kiem tra nhanh
  if (now - lastSerialLog >= SERIAL_LOG_INTERVAL_MS) {
    lastSerialLog = now;
    Serial.printf("[STATUS] Dist: %.1f cm (Danger:%s) | SOS:%s | Find:%s | Buzzer:%s | MQTT:%s\n",
                  frontCM, obstacleDanger ? "YES" : "NO",
                  sosActive ? "ON" : "OFF",
                  findCaneActive ? "ON" : "OFF",
                  buzzerOn ? "ON" : "OFF",
                  mqtt.connected() ? "ONLINE" : "OFFLINE");
  }

  delay(5);
}
