package com.auction.client;

import com.auction.model.UserInfo;

/** Lưu người dùng đang đăng nhập ở phía client. */
public final class Session {
    private static UserInfo user;

    private Session() {
    }

    public static synchronized UserInfo getUser() {
        return user;
    }

    public static synchronized void setUser(UserInfo newUser) {
        user = newUser;
    }

    public static synchronized void clear() {
        user = null;
    }
}
