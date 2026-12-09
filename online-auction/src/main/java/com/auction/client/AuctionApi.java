package com.auction.client;

import com.auction.protocol.AuctionForm;
import com.auction.protocol.Command;
import com.auction.protocol.Protocol;
import com.auction.protocol.RegisterForm;
import com.auction.protocol.Request;
import com.auction.protocol.Response;
import java.io.IOException;

/** Gửi yêu cầu lên server (giống DAO nhưng qua mạng). Controller chỉ gọi các hàm ở đây. */
public final class AuctionApi {

    private AuctionApi() {
    }

    private static Response call(Command command, Object... args) {
        return ServerConnection.getInstance().send(Request.of(command, args));
    }

    public static Response connect(String host) {
        try {
            ServerConnection.getInstance().connect(host, Protocol.DEFAULT_PORT);
            return Response.ok();
        } catch (IOException e) {
            return Response.fail("Không kết nối được tới server: " + e.getMessage());
        }
    }

    public static Response login(String username, String password) {
        return call(Command.LOGIN, username, password);
    }

    public static Response register(RegisterForm form) {
        return call(Command.REGISTER, form);
    }

    public static Response listAuctions() {
        return call(Command.LIST_AUCTIONS);
    }

    public static Response getAuction(int auctionId) {
        return call(Command.GET_AUCTION, auctionId);
    }

    public static Response createAuction(AuctionForm form) {
        return call(Command.CREATE_AUCTION, form);
    }

    public static Response updateAuction(int auctionId, AuctionForm form) {
        return call(Command.UPDATE_AUCTION, auctionId, form);
    }

    public static Response deleteAuction(int auctionId) {
        return call(Command.DELETE_AUCTION, auctionId);
    }

    public static Response cancelAuction(int auctionId) {
        return call(Command.CANCEL_AUCTION, auctionId);
    }

    public static Response placeBid(int auctionId, long amount) {
        return call(Command.PLACE_BID, auctionId, amount);
    }

    public static Response configureAutoBid(int auctionId, long maxBid, long increment) {
        return call(Command.CONFIGURE_AUTO_BID, auctionId, maxBid, increment);
    }

    public static Response pay(int auctionId) {
        return call(Command.PAY, auctionId);
    }

    public static Response listUsers() {
        return call(Command.LIST_USERS);
    }

    public static Response deleteUser(int userId) {
        return call(Command.DELETE_USER, userId);
    }
}
