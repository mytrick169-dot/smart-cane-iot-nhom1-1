package vn.edu.ptit.smartcane.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import vn.edu.ptit.smartcane.model.IncidentRecord;

class TelegramNotificationServiceTest {
    @Test
    void notifiesOnlySosEvents() {
        assertTrue(TelegramNotificationService.shouldNotify(
                new IncidentRecord("evt-sos", "cane-01", "SOS", Instant.now())));
        assertFalse(TelegramNotificationService.shouldNotify(
                new IncidentRecord("evt-cancel", "cane-01", "CANCEL", Instant.now())));
        assertFalse(TelegramNotificationService.shouldNotify(
                new IncidentRecord("evt-alert", "cane-01", "CANE_FALL_ALERT", Instant.now())));
    }

    @Test
    void formatsConciseVietnameseSosMessageWithoutGpsError() {
        IncidentRecord sos = new IncidentRecord("evt-1", "cane-01", "SOS", Instant.parse("2026-10-30T10:00:00Z"));
        String message = TelegramNotificationService.formatMessage(sos);
        assertTrue(message.contains("CẢNH BÁO SOS KHẨN CẤP"));
        assertTrue(message.contains("Thiết bị: cane-01"));
        assertTrue(message.contains("Mã sự kiện: evt-1"));
        assertFalse(message.contains("GPS"));
        assertFalse(message.contains("maps.google.com"));
    }

    @Test
    void prefersDeviceTimestampWhenPresent() {
        IncidentRecord event = new IncidentRecord("evt-3", "cane-01", "SOS", Instant.parse("2026-10-30T10:00:00Z"));
        event.deviceTimestamp = Instant.parse("2026-10-30T09:59:00Z");
        assertTrue(TelegramNotificationService.formatMessage(event).contains("2026-10-30T09:59:00Z"));
    }
}
