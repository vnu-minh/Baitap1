package com.auction.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ProtocolTest {

    @Test
    void requestReturnsTypedArguments() {
        Request request = Request.of(Command.PLACE_BID, 7, 1500L);
        assertEquals(Command.PLACE_BID, request.getCommand());
        assertEquals(7, request.get(0, Integer.class));
        assertEquals(1500L, request.get(1, Long.class));
    }

    @Test
    void requestWithWrongTypeOrMissingArgumentFails() {
        Request request = Request.of(Command.LOGIN, "a");
        assertThrows(IllegalArgumentException.class, () -> request.get(0, Integer.class));
        assertThrows(IllegalArgumentException.class, () -> request.get(1, String.class));
    }

    @Test
    void requestUsesJsonEnvelope() throws Exception {
        Request request = Request.of(Command.PLACE_BID, 7, 1500L);
        String line = JsonProtocol.requestLine(request);
        JsonProtocol.WireMessage message = JsonProtocol.readLine(line);
        Request restored = JsonProtocol.readPayload(message.payload(), Request.class);
        assertEquals("REQUEST", message.type());
        assertEquals(7, restored.get(0, Integer.class));
        assertEquals(1500L, restored.get(1, Long.class));
    }

    @Test
    void responseFactories() {
        Response ok = Response.ok("data");
        assertTrue(ok.success());
        String data = ok.dataAs(String.class);
        assertEquals("data", data);
        Response fail = Response.fail("lỗi");
        assertFalse(fail.success());
        assertEquals("lỗi", fail.message());
        assertNull(fail.data());
        assertTrue(Response.ok().success());
    }
}
