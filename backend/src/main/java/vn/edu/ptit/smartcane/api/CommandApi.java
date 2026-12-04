package vn.edu.ptit.smartcane.api;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.integration.mqtt.outbound.MqttPahoMessageHandler;
import org.springframework.integration.mqtt.support.MqttHeaders;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/devices")
@CrossOrigin(originPatterns = "*")
public class CommandApi {

    private static final String DEVICE_ID_REGEX = "[A-Za-z0-9_-]{1,64}";
    private static final Set<String> ALLOWED_COMMANDS = Set.of("FIND_CANE", "CANCEL_SOS");

    private final MqttPahoMessageHandler mqtt;

    public CommandApi(MqttPahoMessageHandler mqtt) {
        this.mqtt = mqtt;
    }

    public record CommandRequest(String cmd) {}

    @PostMapping("/{id}/commands")
    public Map<String, Object> sendCommand(
            @PathVariable String id,
            @RequestBody(required = false) CommandRequest request) {
        if (id == null || !id.matches(DEVICE_ID_REGEX)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid device id");
        }
        String cmd = (request == null || request.cmd() == null)
                ? ""
                : request.cmd().trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_COMMANDS.contains(cmd)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Unsupported command. Allowed: FIND_CANE, CANCEL_SOS");
        }

        String topic = "smartcane/" + id + "/commands";
        String payload = "{\"cmd\":\"" + cmd + "\"}";
        mqtt.handleMessage(MessageBuilder.withPayload(payload)
                .setHeader(MqttHeaders.TOPIC, topic)
                .setHeader(MqttHeaders.QOS, 1)
                .build());

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("status", "sent");
        response.put("deviceId", id);
        response.put("cmd", cmd);
        response.put("topic", topic);
        return response;
    }
}
