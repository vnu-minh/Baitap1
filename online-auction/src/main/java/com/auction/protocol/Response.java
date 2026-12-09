package com.auction.protocol;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.type.CollectionType;
import java.util.List;

/** Phản hồi JSON của server cho một Request. */
public record Response(boolean success, String message, JsonNode data) {

    public static Response ok(Object data) {
        return new Response(true, "OK", data == null ? null : JsonProtocol.toTree(data));
    }

    public static Response ok() {
        return new Response(true, "OK", null);
    }

    public static Response fail(String message) {
        return new Response(false, message, null);
    }

    public <T> T dataAs(Class<T> type) {
        try {
            return JsonProtocol.readPayload(data, type);
        } catch (JsonProcessingException | IllegalArgumentException e) {
            throw new IllegalStateException("Không đọc được dữ liệu phản hồi", e);
        }
    }

    public <T> List<T> dataList(Class<T> elementType) {
        if (data == null || !data.isArray()) {
            throw new IllegalStateException("Dữ liệu phản hồi không phải danh sách");
        }
        CollectionType listType = JsonProtocol.mapper().getTypeFactory()
                .constructCollectionType(List.class, elementType);
        return JsonProtocol.mapper().convertValue(data, listType);
    }
}
