package com.auction.model;

/** Người dùng có vai trò BIDDER. */
public class Bidder extends User {
    private static final long serialVersionUID = 1L;

    public Bidder(int id, String username, String passwordHash) {
        this(id, username, passwordHash, "", "");
    }

    public Bidder(int id, String username, String passwordHash, String phone, String email) {
        super(id, username, passwordHash, phone, email);
    }

    @Override
    public Role getRole() {
        return Role.BIDDER;
    }

    @Override
    public boolean canBid() {
        return true;
    }
}
