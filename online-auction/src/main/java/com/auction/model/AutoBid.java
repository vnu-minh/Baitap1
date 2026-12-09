package com.auction.model;

import java.io.Serializable;

/**
 * Cấu hình đấu giá tự động của một người mua.
 * maxBid chỉ lưu ở server, không gửi cho client khác. sequence là thứ tự đăng ký.
 */
public record AutoBid(int bidderId, String bidderName, long maxBid, long increment, long sequence)
        implements Serializable {
}
