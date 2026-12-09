package com.auction.protocol;

/** Các lệnh client có thể gửi lên server. */
public enum Command {
    REGISTER, LOGIN,
    LIST_AUCTIONS, GET_AUCTION, CREATE_AUCTION, UPDATE_AUCTION, DELETE_AUCTION, CANCEL_AUCTION,
    PLACE_BID, CONFIGURE_AUTO_BID, PAY,
    LIST_USERS, DELETE_USER
}
