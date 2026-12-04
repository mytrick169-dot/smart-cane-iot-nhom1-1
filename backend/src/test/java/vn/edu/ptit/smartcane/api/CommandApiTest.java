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
    void sendsFindCaneJsonCommandWithQos1() {
        MqttPahoMessageHandler mqtt = mock(MqttPahoMessageHandler.class);
        CommandApi api = new CommandApi(mqtt);

        Map<String, Object> res = api.sendCommand("cane-01", new CommandApi.CommandRequest("FIND_CANE"));

        assertEquals("sent", res.get("status"));
        assertEquals("cane-01", res.get("deviceId"));
        assertEquals("FIND_CANE", res.get("cmd"));
        assertEquals("smartcane/cane-01/commands", res.get("topic"));

        ArgumentCaptor<Message<?>> captor = ArgumentCaptor.forClass(Message.class);
        verify(mqtt).handleMessage(captor.capture());
        assertEquals("{\"cmd\":\"FIND_CANE\"}", captor.getValue().getPayload());
        assertEquals("smartcane/cane-01/commands", captor.getValue().getHeaders().get(MqttHeaders.TOPIC));
        assertEquals(1, captor.getValue().getHeaders().get(MqttHeaders.QOS));
    }

    @Test
    void sendsCancelSosJsonCommand() {
        MqttPahoMessageHandler mqtt = mock(MqttPahoMessageHandler.class);
        CommandApi api = new CommandApi(mqtt);

        Map<String, Object> res = api.sendCommand("cane-02", new CommandApi.CommandRequest("cancel_sos"));

        assertEquals("CANCEL_SOS", res.get("cmd"));
        ArgumentCaptor<Message<?>> captor = ArgumentCaptor.forClass(Message.class);
        verify(mqtt).handleMessage(captor.capture());
        assertEquals("{\"cmd\":\"CANCEL_SOS\"}", captor.getValue().getPayload());
        assertEquals("smartcane/cane-02/commands", captor.getValue().getHeaders().get(MqttHeaders.TOPIC));
    }

    @Test
    void rejectsInvalidCommandAndInvalidDeviceId() {
        MqttPahoMessageHandler mqtt = mock(MqttPahoMessageHandler.class);
        CommandApi api = new CommandApi(mqtt);

        ResponseStatusException badCmd = assertThrows(
                ResponseStatusException.class,
                () -> api.sendCommand("cane-01", new CommandApi.CommandRequest("REBOOT")));
        assertEquals(HttpStatus.BAD_REQUEST, badCmd.getStatusCode());

        ResponseStatusException badId = assertThrows(
                ResponseStatusException.class,
                () -> api.sendCommand("bad/id", new CommandApi.CommandRequest("FIND_CANE")));
        assertEquals(HttpStatus.BAD_REQUEST, badId.getStatusCode());
    }
}
