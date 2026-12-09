package com.auction.server;

import com.auction.exception.AuctionException;
import com.auction.exception.AuthenticationException;
import com.auction.model.Role;
import com.auction.model.User;
import com.auction.observer.AuctionEvent;
import com.auction.observer.BidListener;
import com.auction.protocol.AuctionForm;
import com.auction.protocol.Command;
import com.auction.protocol.JsonProtocol;
import com.auction.protocol.RegisterForm;
import com.auction.protocol.Request;
import com.auction.protocol.Response;
import com.auction.protocol.JsonProtocol.WireMessage;
import com.fasterxml.jackson.core.JsonProcessingException;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Xử lý một client trên một luồng riêng và nhận thông báo từ AuctionManager. */
public class ClientHandler implements Runnable, BidListener {
    private static final Logger LOG = Logger.getLogger(ClientHandler.class.getName());

    private final Socket socket;
    private final UserService userService;
    private final AuctionManager manager;
    private volatile BufferedWriter out;
    private volatile User currentUser;
    private boolean subscribed;

    public ClientHandler(Socket socket, UserService userService, AuctionManager manager) {
        this.socket = socket;
        this.userService = userService;
        this.manager = manager;
    }

    @Override
    public void run() {
        try (Socket client = socket;
             BufferedReader in = new BufferedReader(new InputStreamReader(
                     client.getInputStream(), StandardCharsets.UTF_8))) {
            out = new BufferedWriter(new OutputStreamWriter(
                    client.getOutputStream(), StandardCharsets.UTF_8));
            String line;
            while ((line = in.readLine()) != null) {
                try {
                    WireMessage message = JsonProtocol.readLine(line);
                    if (!"REQUEST".equals(message.type())) {
                        send(Response.fail("Loại thông điệp không hợp lệ"));
                        continue;
                    }
                    Request request = JsonProtocol.readPayload(message.payload(), Request.class);
                    send(handle(request));
                } catch (JsonProcessingException | IllegalArgumentException e) {
                    send(Response.fail("Dữ liệu gửi lên không đúng định dạng JSON"));
                }
            }
        } catch (IOException e) {
            LOG.log(Level.FINE, "Client ngắt kết nối", e);
        } finally {
            manager.removeListener(this);
            subscribed = false;
            currentUser = null;
            out = null;
        }
    }

    private Response handle(Request request) {
        try {
            Command command = request.getCommand();
            if (command == Command.REGISTER) {
                return register(request);
            }
            if (command == Command.LOGIN) {
                return login(request);
            }
            User user = currentUser;
            if (user == null) {
                throw new AuthenticationException("Bạn chưa đăng nhập");
            }
            User activeUser = userService.findById(user.getId());
            if (activeUser == null) {
                currentUser = null;
                manager.removeListener(this);
                subscribed = false;
                throw new AuthenticationException("Tài khoản đã bị xóa. Vui lòng đăng nhập lại.");
            }
            currentUser = activeUser;
            return handleLoggedIn(command, request, activeUser);
        } catch (AuctionException e) {
            return Response.fail(e.getMessage());
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Yêu cầu không hợp lệ", e);
            return Response.fail("Yêu cầu không hợp lệ");
        }
    }

    private Response register(Request request) throws AuctionException {
        RegisterForm form = request.get(0, RegisterForm.class);
        if (form.role() == Role.ADMIN) {
            throw new AuctionException("Không thể tự đăng ký tài khoản quản trị viên");
        }
        User user = userService.register(form.username(), form.password(), form.phone(), form.email(),
                form.role());
        return Response.ok(user.toInfo());
    }

    private Response login(Request request) throws AuctionException {
        User user = userService.login(request.get(0, String.class), request.get(1, String.class));
        currentUser = user;
        if (!subscribed) {
            manager.addListener(this);
            subscribed = true;
        }
        return Response.ok(user.toInfo());
    }

    private Response handleLoggedIn(Command command, Request request, User user) throws AuctionException {
        return switch (command) {
            case LIST_AUCTIONS -> Response.ok(new ArrayList<>(manager.listAuctions()));
            case GET_AUCTION -> Response.ok(manager.getAuction(request.get(0, Integer.class)));
            case CREATE_AUCTION -> Response.ok(manager.createAuction(user, request.get(0, AuctionForm.class)));
            case UPDATE_AUCTION -> Response.ok(manager.updateAuction(
                    user, request.get(0, Integer.class), request.get(1, AuctionForm.class)));
            case DELETE_AUCTION -> {
                manager.deleteAuction(user, request.get(0, Integer.class));
                yield Response.ok();
            }
            case CANCEL_AUCTION -> Response.ok(manager.cancelAuction(user, request.get(0, Integer.class)));
            case PLACE_BID -> Response.ok(manager.placeBid(
                    user, request.get(0, Integer.class), request.get(1, Long.class)));
            case CONFIGURE_AUTO_BID -> Response.ok(manager.configureAutoBid(
                    user, request.get(0, Integer.class), request.get(1, Long.class),
                    request.get(2, Long.class)));
            case PAY -> Response.ok(manager.pay(user, request.get(0, Integer.class), LocalDateTime.now()));
            case LIST_USERS -> Response.ok(new ArrayList<>(userService.listUsers(user)));
            case DELETE_USER -> {
                userService.deleteUser(user, request.get(0, Integer.class));
                yield Response.ok();
            }
            default -> Response.fail("Lệnh không hợp lệ");
        };
    }

    @Override
    public void onAuctionEvent(AuctionEvent event) {
        send(event);
    }

    private void send(Object message) {
        BufferedWriter writer = out;
        if (writer == null) {
            return;
        }
        synchronized (writer) {
            try {
                writer.write(JsonProtocol.serverLine(message));
                writer.newLine();
                writer.flush();
            } catch (IOException e) {
                LOG.log(Level.FINE, "Không gửi được thông điệp tới client", e);
                closeQuietly();
            }
        }
    }

    private void closeQuietly() {
        try {
            socket.close();
        } catch (IOException e) {
            LOG.log(Level.FINE, "Lỗi khi đóng socket", e);
        }
    }
}
