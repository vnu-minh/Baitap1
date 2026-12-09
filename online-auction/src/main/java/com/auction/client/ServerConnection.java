package com.auction.client;

import com.auction.observer.AuctionEvent;
import com.auction.protocol.JsonProtocol;
import com.auction.protocol.Request;
import com.auction.protocol.Response;
import com.auction.protocol.JsonProtocol.WireMessage;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Kết nối Socket tới server. Luồng đọc riêng nhận phản hồi và sự kiện đấu giá. */
public final class ServerConnection {
    private static final ServerConnection INSTANCE = new ServerConnection();
    private static final int CONNECT_TIMEOUT_MS = 3000;
    private static final int REPLY_TIMEOUT_SECONDS = 10;

    private final BlockingQueue<QueuedResponse> replies = new LinkedBlockingQueue<>();
    private final List<Consumer<AuctionEvent>> listeners = new CopyOnWriteArrayList<>();
    private Socket socket;
    private BufferedWriter out;
    private volatile long connectionGeneration;

    private record QueuedResponse(long generation, Response response) {
    }

    private ServerConnection() {
    }

    public static ServerConnection getInstance() {
        return INSTANCE;
    }

    public synchronized void connect(String host, int port) throws IOException {
        close();
        Socket newSocket = new Socket();
        newSocket.connect(new InetSocketAddress(host, port), CONNECT_TIMEOUT_MS);
        BufferedReader in = new BufferedReader(new InputStreamReader(
                newSocket.getInputStream(), StandardCharsets.UTF_8));
        BufferedWriter newOut = new BufferedWriter(new OutputStreamWriter(
                newSocket.getOutputStream(), StandardCharsets.UTF_8));
        socket = newSocket;
        out = newOut;
        long generation = ++connectionGeneration;
        Thread reader = new Thread(() -> readLoop(in, generation), "server-reader");
        reader.setDaemon(true);
        reader.start();
    }

    public synchronized Response send(Request request) {
        if (out == null) {
            return Response.fail("Chưa kết nối tới server");
        }
        long generation = connectionGeneration;
        try {
            replies.clear();
            out.write(JsonProtocol.requestLine(request));
            out.newLine();
            out.flush();
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(REPLY_TIMEOUT_SECONDS);
            while (true) {
                long remaining = deadline - System.nanoTime();
                if (remaining <= 0) {
                    close();
                    return Response.fail("Server không phản hồi, kết nối đã được đóng");
                }
                QueuedResponse queued = replies.poll(remaining, TimeUnit.NANOSECONDS);
                if (queued == null) {
                    close();
                    return Response.fail("Server không phản hồi, kết nối đã được đóng");
                }
                if (queued.generation() == generation) {
                    return queued.response();
                }
            }
        } catch (IOException e) {
            close();
            return Response.fail("Mất kết nối tới server");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            close();
            return Response.fail("Yêu cầu bị gián đoạn");
        }
    }

    public synchronized void close() {
        connectionGeneration++;
        if (socket != null) {
            try {
                socket.close();
            } catch (IOException ignored) {
                // Kết nối đã được đóng.
            }
        }
        socket = null;
        out = null;
        replies.clear();
    }

    public void addEventListener(Consumer<AuctionEvent> listener) {
        listeners.add(listener);
    }

    public void removeEventListener(Consumer<AuctionEvent> listener) {
        listeners.remove(listener);
    }

    private void readLoop(BufferedReader in, long generation) {
        try (in) {
            String line;
            while ((line = in.readLine()) != null) {
                if (generation != connectionGeneration) {
                    return;
                }
                WireMessage message = JsonProtocol.readLine(line);
                if ("RESPONSE".equals(message.type())) {
                    replies.offer(new QueuedResponse(generation,
                            JsonProtocol.readPayload(message.payload(), Response.class)));
                } else if ("EVENT".equals(message.type())) {
                    AuctionEvent event = JsonProtocol.readPayload(message.payload(), AuctionEvent.class);
                    for (Consumer<AuctionEvent> listener : listeners) {
                        listener.accept(event);
                    }
                }
            }
            if (generation == connectionGeneration) {
                replies.offer(new QueuedResponse(generation, Response.fail("Server đã đóng kết nối")));
            }
        } catch (IOException | RuntimeException e) {
            if (generation == connectionGeneration) {
                replies.offer(new QueuedResponse(generation, Response.fail("Mất kết nối tới server")));
            }
        }
    }
}
