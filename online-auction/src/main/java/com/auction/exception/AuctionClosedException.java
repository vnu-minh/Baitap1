package com.auction.exception;

/** Phiên chưa bắt đầu hoặc đã đóng nên không đặt giá được. */
public class AuctionClosedException extends AuctionException {
    private static final long serialVersionUID = 1L;

    public AuctionClosedException(String message) {
        super(message);
    }
}
