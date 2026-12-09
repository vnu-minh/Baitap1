package com.auction.protocol;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

/** Chuyển các thông điệp giữa client và server thành JSON theo từng dòng. */
public final class JsonProtocol {
    private static final ObjectMapper MAPPER = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);

    private JsonProtocol() {
    }

    public static ObjectMapper mapper() {
        return MAPPER;
    }

    public static JsonNode toTree(Object value) {
        return MAPPER.valueToTree(value);
    }

    public static String requestLine(Request request) throws JsonProcessingException {
        return MAPPER.writeValueAsString(new WireMessage("REQUEST", toTree(request)));
    }

    public static String serverLine(Object message) throws JsonProcessingException {
        String type;
        if (message instanceof Response) {
            type = "RESPONSE";
        } else if (message instanceof com.auction.observer.AuctionEvent) {
            type = "EVENT";
        } else {
            throw new IllegalArgumentException("Loại thông điệp không được hỗ trợ");
        }
        return MAPPER.writeValueAsString(new WireMessage(type, toTree(message)));
    }

    public static WireMessage readLine(String line) throws JsonProcessingException {
        return MAPPER.readValue(line, WireMessage.class);
    }

    public static <T> T readPayload(JsonNode payload, Class<T> type) throws JsonProcessingException {
        return MAPPER.treeToValue(payload, type);
    }

    public record WireMessage(String type, JsonNode payload) {
    }
}
