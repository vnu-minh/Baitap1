package com.auction.protocol;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;

/** Yêu cầu từ client gửi lên server: một lệnh kèm các tham số JSON. */
public final class Request {
    private Command command;
    private JsonNode[] args;

    public Request() {
    }

    @JsonCreator
    public Request(@JsonProperty("command") Command command,
                   @JsonProperty("args") JsonNode[] args) {
        this.command = command;
        this.args = args == null ? new JsonNode[0] : args;
    }

    public static Request of(Command command, Object... values) {
        JsonNode[] args = new JsonNode[values.length];
        for (int i = 0; i < values.length; i++) {
            args[i] = JsonProtocol.toTree(values[i]);
        }
        return new Request(command, args);
    }

    public Command getCommand() {
        return command;
    }

    public JsonNode[] getArgs() {
        return args;
    }

    public <T> T get(int index, Class<T> type) {
        if (args == null || index < 0 || index >= args.length || args[index] == null) {
            throw new IllegalArgumentException("Thiếu tham số " + index);
        }
        try {
            return JsonProtocol.readPayload(args[index], type);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Tham số không đúng định dạng", e);
        }
    }
}
