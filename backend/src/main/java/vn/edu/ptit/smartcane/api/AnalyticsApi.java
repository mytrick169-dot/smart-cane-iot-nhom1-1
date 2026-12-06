package vn.edu.ptit.smartcane.api;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import vn.edu.ptit.smartcane.model.IncidentRecord;
import vn.edu.ptit.smartcane.model.TelemetryRecord;
import vn.edu.ptit.smartcane.repo.IncidentRepository;
import vn.edu.ptit.smartcane.repo.TelemetryRepository;

@RestController
@RequestMapping("/api/devices")
@CrossOrigin(originPatterns = "*")
public class AnalyticsApi {

    private static final String DEVICE_ID_REGEX = "[A-Za-z0-9_-]{1,64}";
    private static final double FRONT_LIMIT_CM = 50.0;
    private static final double DOWN_LIMIT_CM = 25.0;
    private static final int MAX_TELEMETRY_SCAN = 5000;
    private static final int MAX_TRACK_POINTS = 100;

    private final TelemetryRepository telemetry;
    private final IncidentRepository incidents;

    public AnalyticsApi(TelemetryRepository telemetry, IncidentRepository incidents) {
        this.telemetry = telemetry;
        this.incidents = incidents;
    }

    @GetMapping("/{id}/summary")
    public Map<String, Object> summary(
            @PathVariable String id,
            @RequestParam(defaultValue = "24") int hours) {
        if (id == null || !id.matches(DEVICE_ID_REGEX)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid device id");
        }
        int clampedHours = Math.max(1, Math.min(hours, 168));
        Instant now = Instant.now();
        Instant from = now.minus(Duration.ofHours(clampedHours));

        List<TelemetryRecord> rows = telemetry.findByDeviceIdAndReceivedAtBetweenOrderByReceivedAtDesc(
                id, from, now, PageRequest.of(0, MAX_TELEMETRY_SCAN));
        List<IncidentRecord> recentIncidents = incidents.findByDeviceIdOrderByReceivedAtDesc(
                id, PageRequest.of(0, 200));

        int frontObstacleCount = 0;
        int downHazardCount = 0;
        int waterEventCount = 0;
        int nightSampleCount = 0;
        int motorActiveCount = 0;
        Double minFrontDistanceCm = null;
        Double maxTiltAngle = null;
        List<Map<String, Object>> validGpsDesc = new ArrayList<>();

        for (TelemetryRecord r : rows) {
            if (r.distanceCm != null && r.distanceCm > 0) {
                if (r.distanceCm < FRONT_LIMIT_CM) frontObstacleCount++;
                if (minFrontDistanceCm == null || r.distanceCm < minFrontDistanceCm) {
                    minFrontDistanceCm = r.distanceCm;
                }
            }
            if (r.downDistanceCm != null && r.downDistanceCm > DOWN_LIMIT_CM) downHazardCount++;
            if (Boolean.TRUE.equals(r.waterDetected)) waterEventCount++;
            if (Boolean.TRUE.equals(r.ledOn)) nightSampleCount++;
            if (Boolean.TRUE.equals(r.motorOn)) motorActiveCount++;
            if (r.tiltAngle != null && (maxTiltAngle == null || r.tiltAngle > maxTiltAngle)) {
                maxTiltAngle = r.tiltAngle;
            }
            if (Boolean.TRUE.equals(r.gpsValid) && r.latitude != null && r.longitude != null) {
                Map<String, Object> pt = new LinkedHashMap<>();
                pt.put("lat", r.latitude);
                pt.put("lng", r.longitude);
                pt.put("receivedAt", r.receivedAt);
                validGpsDesc.add(pt);
            }
        }

        int sosCount = 0;
        int fallAlertCount = 0;
        int cancelCount = 0;
        for (IncidentRecord inc : recentIncidents) {
            if (inc.receivedAt != null && inc.receivedAt.isBefore(from)) continue;
            if ("SOS".equals(inc.type)) sosCount++;
            else if ("CANE_FALL_ALERT".equals(inc.type)) fallAlertCount++;
            else if ("CANCEL".equals(inc.type)) cancelCount++;
        }

        Collections.reverse(validGpsDesc);
        double nightRatioPercent = rows.isEmpty()
                ? 0.0
                : Math.round((nightSampleCount * 1000.0) / rows.size()) / 10.0;

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("deviceId", id);
        response.put("hours", clampedHours);
        response.put("telemetryCount", rows.size());
        response.put("frontObstacleCount", frontObstacleCount);
        response.put("downHazardCount", downHazardCount);
        response.put("waterEventCount", waterEventCount);
        response.put("nightRatioPercent", nightRatioPercent);
        response.put("motorActiveCount", motorActiveCount);
        response.put("minFrontDistanceCm", minFrontDistanceCm);
        response.put("maxTiltAngle", maxTiltAngle);
        response.put("sosCount", sosCount);
        response.put("fallAlertCount", fallAlertCount);
        response.put("cancelCount", cancelCount);
        response.put("gpsTrack", downsample(validGpsDesc, MAX_TRACK_POINTS));
        return response;
    }

    private static List<Map<String, Object>> downsample(List<Map<String, Object>> points, int maxPoints) {
        if (points.size() <= maxPoints) return points;
        List<Map<String, Object>> result = new ArrayList<>(maxPoints);
        double step = (double) (points.size() - 1) / (maxPoints - 1);
        for (int i = 0; i < maxPoints; i++) {
            result.add(points.get((int) Math.round(i * step)));
        }
        return result;
    }
}
