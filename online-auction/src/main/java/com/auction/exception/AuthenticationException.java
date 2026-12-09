package com.auction.exception;

/** Sai thông tin đăng nhập hoặc chưa đăng nhập. */
public class AuthenticationException extends AuctionException {
    private static final long serialVersionUID = 1L;

    public AuthenticationException(String message) {
        super(message);
    }
}
