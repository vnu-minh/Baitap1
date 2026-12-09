package com.auction.client.util;

import com.auction.protocol.Response;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javafx.application.Platform;

/** Chạy lời gọi mạng ở luồng nền, sau đó trả kết quả về luồng JavaFX. */
public final class Async {
    private static final ExecutorService POOL = Executors.newCachedThreadPool(task -> {
        Thread thread = new Thread(task, "client-async");
        thread.setDaemon(true);
        return thread;
    });

    private Async() {
    }

    public static void call(Supplier<Response> task, Consumer<Response> onDone) {
        POOL.submit(() -> {
            Response response;
            try {
                response = task.get();
            } catch (RuntimeException e) {
                response = Response.fail("Lỗi không mong muốn: " + e.getMessage());
            }
            Response result = response;
            Platform.runLater(() -> onDone.accept(result));
        });
    }
}
