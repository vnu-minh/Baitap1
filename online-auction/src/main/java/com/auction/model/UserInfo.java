package com.auction.model;

import java.io.Serializable;

/** Thông tin người dùng gửi cho client (không có mật khẩu). */
public record UserInfo(int id, String username, Role role, String phone, String email) implements Serializable {
}
