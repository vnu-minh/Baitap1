package com.auction.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.auction.model.Auction;
import com.auction.model.ItemType;
import com.auction.model.Role;
import com.auction.model.UserInfo;
import com.auction.observer.AuctionEvent;
import com.auction.observer.EventType;
import com.auction.protocol.AuctionForm;
import com.auction.protocol.Command;
import com.auction.protocol.JsonProtocol;
import com.auction.protocol.RegisterForm;
import com.auction.protocol.Request;
import com.auction.protocol.Response;
import com.auction.protocol.JsonProtocol.WireMessage;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Kiểm thử luồng client-server bằng kết nối Socket và dữ liệu JSON thật. */
class ServerIntegrationTest {

    private static final class TestClient {
        private final Socket socket;
        private final BufferedWriter out;
        private final BlockingQueue<Response> replies = new LinkedBlockingQueue<>();
        private final BlockingQueue<AuctionEvent> events = new LinkedBlockingQueue<>();
        private volatile boolean closed;

        TestClient(int port) throws IOException, InterruptedException {
            Socket connected = null;
            for (int attempt = 0; attempt < 50 && connected == null; attempt++) {
                try {
                    connected = new Socket("localhost", port);
                } catch (IOException e) {
                    Thread.sleep(100);
                }
            }
            assertNotNull(connected, "Không kết nối được tới server thử nghiệm");
            socket = connected;
            out = new BufferedWriter(new OutputStreamWriter(
                    socket.getOutputStream(), StandardCharsets.UTF_8));
            BufferedReader in = new BufferedReader(new InputStreamReader(
                    socket.getInputStream(), StandardCharsets.UTF_8));
            Thread reader = new Thread(() -> readLoop(in));
            reader.setDaemon(true);
            reader.start();
        }

        private void readLoop(BufferedReader in) {
            try (in) {
                String line;
                while ((line = in.readLine()) != null) {
                    WireMessage message = JsonProtocol.readLine(line);
                    if ("RESPONSE".equals(message.type())) {
                        replies.add(JsonProtocol.readPayload(message.payload(), Response.class));
                    } else if ("EVENT".equals(message.type())) {
                        events.add(JsonProtocol.readPayload(message.payload(), AuctionEvent.class));
                    }
                }
            } catch (IOException | RuntimeException e) {
                closed = true;
            }
        }

        Response call(Command command, Object... args) throws IOException, InterruptedException {
            sendRaw(JsonProtocol.requestLine(Request.of(command, args)));
            Response response = replies.poll(5, TimeUnit.SECONDS);
            assertNotNull(response, "Server không trả lời lệnh " + command);
            return response;
        }

        AuctionEvent nextEvent() throws InterruptedException {
            return events.poll(5, TimeUnit.SECONDS);
        }

        void sendRaw(String line) {
            try {
                synchronized (out) {
                    out.write(line);
                    out.newLine();
                    out.flush();
                }
            } catch (IOException e) {
                closed = true;
            }
        }

        void close() throws IOException {
            socket.close();
        }
    }

    @Test
    void fullAuctionFlowOverRealSockets(@TempDir Path dir) throws Exception {
        int port = freePort();
        AuctionServer server = startServer(port, dir.resolve("auction.db"));
        TestClient seller = new TestClient(port);
        TestClient bidder = new TestClient(port);
        try {
            assertFalse(seller.call(Command.LIST_AUCTIONS).success());
            assertTrue(seller.call(Command.REGISTER,
                    new RegisterForm("sam", "pass1234", "0912345678", "sam@gmail.com", Role.SELLER)).success());
            assertTrue(bidder.call(Command.REGISTER,
                    new RegisterForm("bob", "pass1234", "0912345679", "bob@gmail.com", Role.BIDDER)).success());
            assertFalse(bidder.call(Command.REGISTER,
                    new RegisterForm("root", "pass1234", "0912345670", "root@gmail.com", Role.ADMIN)).success());
            assertFalse(bidder.call(Command.REGISTER,
                    new RegisterForm("carol", "pass1234", "sdt-sai", "carol@gmail.com", Role.BIDDER)).success());
            assertFalse(bidder.call(Command.REGISTER,
                    new RegisterForm("bob2", "pass1234", "0912345671", "bob@gmail.com", Role.BIDDER)).success());
            assertFalse(bidder.call(Command.LOGIN, "bob", "sai-mat-khau").success());
            UserInfo sellerInfo = seller.call(Command.LOGIN, "sam", "pass1234").dataAs(UserInfo.class);
            assertEquals(Role.SELLER, sellerInfo.role());
            assertTrue(bidder.call(Command.LOGIN, "bob", "pass1234").success());

            AuctionForm form = new AuctionForm(ItemType.ELECTRONICS, "Laptop", "Mới", 1000, "Dell", 0, 600);
            Auction auction = seller.call(Command.CREATE_AUCTION, form).dataAs(Auction.class);
            Response bid = bidder.call(Command.PLACE_BID, auction.getId(), 1500L);
            assertTrue(bid.success());
            assertFalse(bidder.call(Command.PLACE_BID, auction.getId(), 1200L).success());
            assertFalse(seller.call(Command.PLACE_BID, auction.getId(), 9999L).success());

            AuctionEvent bidderEvent = nextEventOfType(bidder, EventType.NEW_BID);
            AuctionEvent sellerEvent = nextEventOfType(seller, EventType.NEW_BID);
            assertNotNull(bidderEvent);
            assertNotNull(sellerEvent);
            assertEquals(1500, bidderEvent.auction().getCurrentPrice());

            List<Auction> all = seller.call(Command.LIST_AUCTIONS).dataList(Auction.class);
            assertEquals(1, all.size());
            assertTrue(seller.call(Command.CANCEL_AUCTION, auction.getId()).success());
        } finally {
            seller.close();
            bidder.close();
            server.stop();
        }
    }

    @Test
    void autoBiddingWorksAcrossRealSocketsWithoutRevealingMaximum(@TempDir Path dir) throws Exception {
        int port = freePort();
        AuctionServer server = startServer(port, dir.resolve("auction-auto-bid.db"));
        TestClient seller = new TestClient(port);
        TestClient bob = new TestClient(port);
        TestClient carol = new TestClient(port);
        try {
            assertTrue(seller.call(Command.REGISTER,
                    new RegisterForm("seller", "pass1234", "0912345678", "seller@demo.vn", Role.SELLER)).success());
            assertTrue(bob.call(Command.REGISTER,
                    new RegisterForm("bob", "pass1234", "0912345679", "bob@demo.vn", Role.BIDDER)).success());
            assertTrue(carol.call(Command.REGISTER,
                    new RegisterForm("carol", "pass1234", "0912345680", "carol@demo.vn", Role.BIDDER)).success());
            seller.call(Command.LOGIN, "seller", "pass1234");
            UserInfo bobInfo = bob.call(Command.LOGIN, "bob", "pass1234").dataAs(UserInfo.class);
            carol.call(Command.LOGIN, "carol", "pass1234");

            AuctionForm form = new AuctionForm(ItemType.ELECTRONICS, "Phone", "", 1000, "Apple", 0, 600);
            Auction auction = seller.call(Command.CREATE_AUCTION, form).dataAs(Auction.class);
            Response autoResponse = bob.call(Command.CONFIGURE_AUTO_BID, auction.getId(), 5000L, 1L);
            assertTrue(autoResponse.success());
            assertEquals(bobInfo.id(), autoResponse.dataAs(Auction.class).getHighestBidderId());

            Auction afterChallenge = carol.call(Command.PLACE_BID, auction.getId(), 1500L)
                    .dataAs(Auction.class);
            assertEquals(1501, afterChallenge.getCurrentPrice());
            assertEquals(bobInfo.id(), afterChallenge.getHighestBidderId());
            assertTrue(afterChallenge.getCurrentPrice() <= 5000);
            assertTrue(afterChallenge.getAutoBids().isEmpty());
        } finally {
            seller.close();
            bob.close();
            carol.close();
            server.stop();
        }
    }

    @Test
    void malformedJsonIsRejectedWithoutStoppingServer(@TempDir Path dir) throws Exception {
        int port = freePort();
        AuctionServer server = startServer(port, dir.resolve("auction.db"));
        TestClient invalidClient = new TestClient(port);
        TestClient admin = new TestClient(port);
        try {
            invalidClient.sendRaw("{not-json}");
            Response invalid = invalidClient.replies.poll(5, TimeUnit.SECONDS);
            assertNotNull(invalid);
            assertFalse(invalid.success());
            assertFalse(invalidClient.closed);
            assertTrue(admin.call(Command.LOGIN, "admin", "admin123").success());
            List<UserInfo> users = admin.call(Command.LIST_USERS).dataList(UserInfo.class);
            assertEquals(1, users.size());
        } finally {
            invalidClient.close();
            admin.close();
            server.stop();
        }
    }

    @Test
    void deletingUserInvalidatesAnExistingLogin(@TempDir Path dir) throws Exception {
        int port = freePort();
        AuctionServer server = startServer(port, dir.resolve("auction.db"));
        TestClient admin = new TestClient(port);
        TestClient bidder = new TestClient(port);
        try {
            assertTrue(bidder.call(Command.REGISTER,
                    new RegisterForm("bob", "pass1234", "0912345678", "bob@demo.vn", Role.BIDDER)).success());
            UserInfo bob = bidder.call(Command.LOGIN, "bob", "pass1234").dataAs(UserInfo.class);
            assertTrue(admin.call(Command.LOGIN, "admin", "admin123").success());
            assertTrue(admin.call(Command.DELETE_USER, bob.id()).success());
            Response afterRemoval = bidder.call(Command.LIST_AUCTIONS);
            assertFalse(afterRemoval.success());
            assertTrue(afterRemoval.message().contains("không còn tồn tại"));
        } finally {
            admin.close();
            bidder.close();
            server.stop();
        }
    }

    private int freePort() throws IOException {
        try (ServerSocket probe = new ServerSocket(0)) {
            return probe.getLocalPort();
        }
    }

    private AuctionServer startServer(int port, Path database) throws InterruptedException {
        AuctionServer server = new AuctionServer(port, database, new AuctionManager());
        Thread serverThread = new Thread(() -> {
            try {
                server.start();
            } catch (IOException e) {
                Thread.currentThread().interrupt();
            }
        });
        serverThread.setDaemon(true);
        serverThread.start();
        Thread.sleep(200);
        return server;
    }

    private AuctionEvent nextEventOfType(TestClient client, EventType type) throws InterruptedException {
        AuctionEvent event = client.nextEvent();
        while (event != null && event.type() != type) {
            event = client.nextEvent();
        }
        return event;
    }
}
