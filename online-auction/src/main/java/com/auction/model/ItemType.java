package com.auction.model;

/** Loại sản phẩm, kèm tên thuộc tính riêng của loại đó. */
public enum ItemType {
    ELECTRONICS("Đồ điện tử", "Thương hiệu"),
    ART("Tác phẩm nghệ thuật", "Nghệ sĩ"),
    VEHICLE("Phương tiện", "Biển số");

    private final String label;
    private final String extraLabel;

    ItemType(String label, String extraLabel) {
        this.label = label;
        this.extraLabel = extraLabel;
    }

    public String getExtraLabel() {
        return extraLabel;
    }

    @Override
    public String toString() {
        return label;
    }
}
