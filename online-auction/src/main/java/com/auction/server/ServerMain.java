package com.auction.server;

import com.auction.protocol.Protocol;
import java.io.IOException;
import java.nio.file.Path;

/** Điểm khởi chạy server: mvn compile exec:java [-Dexec.args="9999"]. */
public final class ServerMain {

    private ServerMain() {
    }

    public static void main(String[] args) throws IOException {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : Protocol.DEFAULT_PORT;
        new AuctionServer(port, Path.of("data", "auction.db")).start();
    }
}
