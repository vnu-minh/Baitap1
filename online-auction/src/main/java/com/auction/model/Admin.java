package com.auction.model;

/** Người dùng có vai trò ADMIN. */
public class Admin extends User {
    private static final long serialVersionUID = 1L;

    public Admin(int id, String username, String passwordHash) {
        this(id, username, passwordHash, "", "");
    }

    public Admin(int id, String username, String passwordHash, String phone, String email) {
        super(id, username, passwordHash, phone, email);
    }

    @Override
    public Role getRole() {
        return Role.ADMIN;
    }

    @Override
    public boolean canAdmin() {
        return true;
    }
}
