package com.auction.protocol;

import com.auction.model.Role;
import java.io.Serializable;

/** Dữ liệu trong biểu mẫu đăng ký tài khoản. */
public record RegisterForm(String username, String password, String phone, String email, Role role)
        implements Serializable {
}
