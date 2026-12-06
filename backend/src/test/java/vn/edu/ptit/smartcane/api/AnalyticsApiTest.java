package vn.edu.ptit.smartcane.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import vn.edu.ptit.smartcane.model.IncidentRecord;
import vn.edu.ptit.smartcane.model.TelemetryRecord;
import vn.edu.ptit.smartcane.repo.IncidentRepository;
import vn.edu.ptit.smartcane.repo.TelemetryRepository;

class AnalyticsApiTest {

    @Test
    void summarizesSafetyMetricsAndGpsTrack() {
        TelemetryRepository telemetryRepo = mock(TelemetryRepository.class);
        IncidentRepository incidentRepo = mock(IncidentRepository.class);
        AnalyticsApi api = new AnalyticsApi(telemetryRepo, incidentRepo);

        Instant now = Instant.now();
        TelemetryRecord r1 = new TelemetryRecord("cane-01", now.minusSeconds(10));
        r1.distanceCm = 32.0;
        r1.downDistanceCm = 30.0;
        r1.waterDetected = true;
        r1.ledOn = true;
        r1.motorOn = true;
        r1.tiltAngle = 15.0;
        r1.gpsValid = true;
        r1.latitude = 20.9647;
        r1.longitude = 105.7877;

        TelemetryRecord r2 = new TelemetryRecord("cane-01", now.minusSeconds(20));
        r2.distanceCm = 90.0;
        r2.downDistanceCm = 15.0;
        r2.waterDetected = false;
        r2.ledOn = false;
        r2.motorOn = false;
        r2.tiltAngle = 72.5;
        r2.gpsValid = false;

        when(telemetryRepo.findByDeviceIdAndReceivedAtBetweenOrderByReceivedAtDesc(
                eq("cane-01"), any(), any(), any())).thenReturn(List.of(r1, r2));

        IncidentRecord sos = new IncidentRecord("e1", "cane-01", "SOS", now.minusSeconds(30));
        IncidentRecord fall = new IncidentRecord("e2", "cane-01", "CANE_FALL_ALERT", now.minusSeconds(40));
        when(incidentRepo.findByDeviceIdOrderByReceivedAtDesc(eq("cane-01"), any()))
                .thenReturn(List.of(sos, fall));

        Map<String, Object> summary = api.summary("cane-01", 24);
        assertEquals(2, summary.get("telemetryCount"));
        assertEquals(1, summary.get("frontObstacleCount"));
        assertEquals(1, summary.get("downHazardCount"));
        assertEquals(1, summary.get("waterEventCount"));
        assertEquals(1, summary.get("motorActiveCount"));
        assertEquals(50.0, summary.get("nightRatioPercent"));
        assertEquals(32.0, summary.get("minFrontDistanceCm"));
        assertEquals(72.5, summary.get("maxTiltAngle"));
        assertEquals(1, summary.get("sosCount"));
        assertEquals(1, summary.get("fallAlertCount"));
        assertEquals(1, ((List<?>) summary.get("gpsTrack")).size());
    }
}
