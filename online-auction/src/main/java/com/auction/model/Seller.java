package com.auction.model;

/** Người dùng có vai trò SELLER. */
public class Seller extends User {
    private static final long serialVersionUID = 1L;

    public Seller(int id, String username, String passwordHash) {
        this(id, username, passwordHash, "", "");
    }

    public Seller(int id, String username, String passwordHash, String phone, String email) {
        super(id, username, passwordHash, phone, email);
    }

    @Override
    public Role getRole() {
        return Role.SELLER;
    }

    @Override
    public boolean canSell() {
        return true;
    }
}
