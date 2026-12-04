#pragma once

// Smart Cane IoT (Nhom 1.1 Minimal) - GPIO configuration (ESP32 DevKitC V4)
// Chi dung 3 linh kien ngoai vi: HC-SR04 truoc, Nut SOS, Coi chip 5V (S8050)

namespace Pin {
  constexpr int HC_FRONT_TRIG = 25; // HC-SR04 phia truoc - TRIG
  constexpr int HC_FRONT_ECHO = 26; // HC-SR04 phia truoc - ECHO (qua chia ap 3.3V)
  constexpr int SOS_BUTTON    = 13; // Nut nhan SOS (INPUT_PULLUP, nhan noi GND)
  constexpr int BUZZER_DRIVER = 14; // Coi chip 5V dieu khien qua transistor S8050
}
