package com.auction.protocol;

import com.auction.model.ItemType;
import java.io.Serializable;

/**
 * Dữ liệu tạo hoặc sửa phiên đấu giá. Thời gian tính bằng giây từ lúc server nhận lệnh.
 * Ảnh được gửi dưới dạng Base64.
 */
public record AuctionForm(ItemType type, String name, String description, long startingPrice,
                          String extra, int startDelaySeconds, int durationSeconds,
                          String condition, String location, String imageData,
                          long minimumBidIncrement) implements Serializable {

    // Bản rút gọn, dùng các giá trị mặc định cho tình trạng, địa điểm, ảnh và bước giá
    public AuctionForm(ItemType type, String name, String description, long startingPrice,
                       String extra, int startDelaySeconds, int durationSeconds) {
        this(type, name, description, startingPrice, extra, startDelaySeconds, durationSeconds,
                "Đã qua sử dụng", "", "", 1);
    }
}
