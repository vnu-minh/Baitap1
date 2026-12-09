package com.auction.model;

import com.auction.security.PasswordHasher;

/** Lớp cha của Bidder, Seller, Admin. Mỗi lớp con ghi đè getRole() và các hàm kiểm tra quyền. */
public abstract class User extends Entity {
    private static final long serialVersionUID = 1L;

    private final String username;
    private final String passwordHash;
    private final String phone;
    private final String email;

    protected User(int id, String username, String passwordHash, String phone, String email) {
        super(id);
        this.username = username;
        this.passwordHash = passwordHash;
        this.phone = phone;
        this.email = email;
    }

    public String getUsername() {
        return username;
    }

    public String getPhone() {
        return phone;
    }

    public String getEmail() {
        return email;
    }

    public boolean checkPassword(String password) {
        return PasswordHasher.verify(passwordHash, password);
    }

    public abstract Role getRole();

    public boolean canBid() {
        return false;
    }

    public boolean canSell() {
        return false;
    }

    public boolean canAdmin() {
        return false;
    }

    public UserInfo toInfo() {
        return new UserInfo(getId(), username, getRole(), phone, email);
    }

    @Override
    public String toString() {
        return username + " (" + getRole() + ")";
    }
}
