package com.auction.exception;

/** Giá đặt không hợp lệ. */
public class InvalidBidException extends AuctionException {
    private static final long serialVersionUID = 1L;

    public InvalidBidException(String message) {
        super(message);
    }
}
