package com.auction.exception;

/** Lỗi chung của hệ thống đấu giá, là lớp cha của các exception còn lại. */
public class AuctionException extends Exception {
    private static final long serialVersionUID = 1L;

    public AuctionException(String message) {
        super(message);
    }
}
