package com.auction.server;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Server: mỗi client một luồng, tự đóng phiên hết giờ và tự lưu dữ liệu. */
public class AuctionServer {
    private static final Logger LOG = Logger.getLogger(AuctionServer.class.getName());

    private final int port;
    private final AppDataDao store;
    private final UserService userService = new UserService();
    private final AuctionManager manager;
    private final ExecutorService clientPool = Executors.newCachedThreadPool();
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(1);
    private final Thread shutdownHook = new Thread(this::saveQuietly);
    private volatile ServerSocket serverSocket;

    public AuctionServer(int port, Path dataFile) {
        this(port, dataFile, AuctionManager.getInstance());
    }

    AuctionServer(int port, Path dataFile, AuctionManager manager) {
        this.port = port;
        this.store = new SqliteDataStore(dataFile);
        this.manager = manager;
    }

    public void start() throws IOException {
        loadData();
        userService.ensureDefaultAdmin();
        scheduler.scheduleAtFixedRate(this::safeTick, 1, 1, TimeUnit.SECONDS);
        scheduler.scheduleAtFixedRate(this::saveQuietly, 5, 5, TimeUnit.SECONDS);
        Runtime.getRuntime().addShutdownHook(shutdownHook);

        serverSocket = new ServerSocket(port);
        LOG.info("Server đang chạy tại cổng " + port + " (admin mặc định: admin / admin123)");
        while (!serverSocket.isClosed()) {
            Socket socket = serverSocket.accept();
            clientPool.submit(new ClientHandler(socket, userService, manager));
        }
    }

    public void stop() throws IOException {
        saveQuietly();
        scheduler.shutdownNow();
        clientPool.shutdownNow();
        try {
            Runtime.getRuntime().removeShutdownHook(shutdownHook);
        } catch (IllegalStateException e) {
            LOG.log(Level.FINE, "JVM đang tắt, giữ nguyên shutdown hook", e);
        }
        if (serverSocket != null) {
            serverSocket.close();
        }
    }

    private void loadData() {
        try {
            AppData data = store.load();
            userService.load(data.users());
            manager.load(data.auctions());
            LOG.info("Đã nạp " + data.users().size() + " người dùng, " + data.auctions().size() + " phiên.");
        } catch (IOException | ClassNotFoundException e) {
            LOG.log(Level.WARNING, "Không đọc được dữ liệu cũ, dùng dữ liệu rỗng", e);
        }
    }

    // Phải bắt lỗi, nếu không scheduler sẽ dừng hẳn khi gặp exception
    private void safeTick() {
        try {
            manager.tick(LocalDateTime.now());
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Lỗi khi cập nhật trạng thái phiên", e);
        }
    }

    private void saveQuietly() {
        try {
            store.save(new AppData(userService.allUsers(), manager.snapshotForPersistence()));
        } catch (IOException | RuntimeException e) {
            LOG.log(Level.WARNING, "Không lưu được dữ liệu", e);
        }
    }
}
