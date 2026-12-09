package com.auction.model;

/** Vai trò người dùng. */
public enum Role {
    BIDDER("Người mua"),
    SELLER("Người bán"),
    ADMIN("Quản trị viên");

    private final String label;

    Role(String label) {
        this.label = label;
    }

    @Override
    public String toString() {
        return label;
    }
}
