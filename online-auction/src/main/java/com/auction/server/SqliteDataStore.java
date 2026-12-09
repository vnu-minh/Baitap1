package com.auction.server;

import com.auction.model.Auction;
import com.auction.model.User;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/** Lưu dữ liệu đấu giá trong SQLite. Lớp này chỉ được gọi từ phía Server. */
public class SqliteDataStore implements AppDataDao {
    private final Path databaseFile;
    private final String url;

    public SqliteDataStore(Path databaseFile) {
        this.databaseFile = databaseFile.toAbsolutePath();
        this.url = "jdbc:sqlite:" + this.databaseFile;
    }

    @Override
    public synchronized void save(AppData data) throws IOException {
        try (Connection connection = open()) {
            connection.setAutoCommit(false);
            try {
                try (Statement statement = connection.createStatement()) {
                    statement.executeUpdate("DELETE FROM users");
                    statement.executeUpdate("DELETE FROM auctions");
                }
                saveUsers(connection, data.users());
                saveAuctions(connection, data.auctions());
                connection.commit();
            } catch (SQLException | IOException e) {
                connection.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new IOException("Không lưu được dữ liệu SQLite", e);
        }
    }

    @Override
    public synchronized AppData load() throws IOException, ClassNotFoundException {
        List<User> users = new ArrayList<>();
        List<Auction> auctions = new ArrayList<>();
        try (Connection connection = open()) {
            try (Statement statement = connection.createStatement();
                 ResultSet result = statement.executeQuery("SELECT object_data FROM users ORDER BY id")) {
                while (result.next()) {
                    users.add(readObject(result.getBytes(1), User.class));
                }
            }
            try (Statement statement = connection.createStatement();
                 ResultSet result = statement.executeQuery("SELECT object_data FROM auctions ORDER BY id")) {
                while (result.next()) {
                    auctions.add(readObject(result.getBytes(1), Auction.class));
                }
            }
            return new AppData(users, auctions);
        } catch (SQLException e) {
            throw new IOException("Không đọc được dữ liệu SQLite", e);
        }
    }

    private Connection open() throws SQLException, IOException {
        Path parent = databaseFile.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Connection connection = DriverManager.getConnection(url);
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA busy_timeout = 5000");
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS users ("
                    + "id INTEGER PRIMARY KEY, username TEXT NOT NULL, role TEXT NOT NULL, object_data BLOB NOT NULL)");
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS auctions ("
                    + "id INTEGER PRIMARY KEY, seller_id INTEGER NOT NULL, status TEXT NOT NULL, "
                    + "current_price INTEGER NOT NULL, start_time TEXT NOT NULL, end_time TEXT NOT NULL, "
                    + "object_data BLOB NOT NULL)");
            statement.executeUpdate("CREATE INDEX IF NOT EXISTS idx_auctions_status ON auctions(status)");
        } catch (SQLException e) {
            connection.close();
            throw e;
        }
        return connection;
    }

    private void saveUsers(Connection connection, List<User> users) throws SQLException, IOException {
        String sql = "INSERT INTO users(id, username, role, object_data) VALUES(?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (User user : users) {
                statement.setInt(1, user.getId());
                statement.setString(2, user.getUsername());
                statement.setString(3, user.getRole().name());
                statement.setBytes(4, writeObject(user));
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    private void saveAuctions(Connection connection, List<Auction> auctions)
            throws SQLException, IOException {
        String sql = "INSERT INTO auctions(id, seller_id, status, current_price, start_time, end_time, "
                + "object_data) VALUES(?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (Auction auction : auctions) {
                statement.setInt(1, auction.getId());
                statement.setInt(2, auction.getSellerId());
                statement.setString(3, auction.getStatus().name());
                statement.setLong(4, auction.getCurrentPrice());
                statement.setString(5, auction.getStartTime().toString());
                statement.setString(6, auction.getEndTime().toString());
                statement.setBytes(7, writeObject(auction));
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    private byte[] writeObject(Object object) throws IOException {
        try (ByteArrayOutputStream bytes = new ByteArrayOutputStream();
             ObjectOutputStream output = new ObjectOutputStream(bytes)) {
            output.writeObject(object);
            output.flush();
            return bytes.toByteArray();
        }
    }

    private <T> T readObject(byte[] bytes, Class<T> type) throws IOException, ClassNotFoundException {
        try (ObjectInputStream input = new ObjectInputStream(new ByteArrayInputStream(bytes))) {
            return type.cast(input.readObject());
        }
    }
}
