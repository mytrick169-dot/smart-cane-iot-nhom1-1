package vn.edu.ptit.smartcane.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.integration.mqtt.outbound.MqttPahoMessageHandler;
import org.springframework.integration.mqtt.support.MqttHeaders;
import org.springframework.messaging.Message;
import org.springframework.web.server.ResponseStatusException;

class CommandApiTest {

    @Test
    void publishesExactCancelSosRawPayloadForExistingFirmware() {
        MqttPahoMessageHandler mqtt = mock(MqttPahoMessageHandler.class);
        CommandApi api = new CommandApi(mqtt);

        Map<String, Object> res = api.cancelSos("cane-01");

        assertEquals("sent", res.get("status"));
        assertEquals("CANCEL_SOS", res.get("cmd"));

        ArgumentCaptor<Message<?>> captor = ArgumentCaptor.forClass(Message.class);
        verify(mqtt).handleMessage(captor.capture());
        assertEquals("CANCEL_SOS", captor.getValue().getPayload());
        assertEquals("smartcane/cane-01/commands", captor.getValue().getHeaders().get(MqttHeaders.TOPIC));
        assertEquals(1, captor.getValue().getHeaders().get(MqttHeaders.QOS));
    }

    @Test
    void acceptsCancelSosViaUnifiedEndpointAndRejectsInvalidInputs() {
        MqttPahoMessageHandler mqtt = mock(MqttPahoMessageHandler.class);
        CommandApi api = new CommandApi(mqtt);

        Map<String, Object> res = api.sendCommand("cane-01", new CommandApi.CommandRequest("CANCEL_SOS"));
        assertEquals("CANCEL_SOS", res.get("cmd"));

        ResponseStatusException badCmd = assertThrows(
                ResponseStatusException.class,
                () -> api.sendCommand("cane-01", new CommandApi.CommandRequest("UNKNOWN")));
        assertEquals(HttpStatus.BAD_REQUEST, badCmd.getStatusCode());

        ResponseStatusException badId = assertThrows(
                ResponseStatusException.class,
                () -> api.cancelSos("bad/id"));
        assertEquals(HttpStatus.BAD_REQUEST, badId.getStatusCode());
    }
}

