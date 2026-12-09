package com.auction.model;

/** Trạng thái phiên: OPEN -> RUNNING -> FINISHED -> PAID, hoặc CANCELED. */
public enum AuctionStatus {
    OPEN("Chưa bắt đầu"),
    RUNNING("Đang diễn ra"),
    FINISHED("Đã kết thúc"),
    PAID("Đã thanh toán"),
    CANCELED("Đã hủy");

    private final String label;

    AuctionStatus(String label) {
        this.label = label;
    }

    @Override
    public String toString() {
        return label;
    }
}
