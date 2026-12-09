package com.auction.server;

import java.io.IOException;

/** Giao diện truy cập dữ liệu, được sử dụng ở phía Server. */
public interface AppDataDao {
    void save(AppData data) throws IOException;

    AppData load() throws IOException, ClassNotFoundException;
}
