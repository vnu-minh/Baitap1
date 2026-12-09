package com.auction.model;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

/** Sản phẩm đấu giá. Item không có setter, muốn sửa thì tạo Item mới. */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "kind")
@JsonSubTypes({
        @JsonSubTypes.Type(value = Electronics.class, name = "ELECTRONICS"),
        @JsonSubTypes.Type(value = Art.class, name = "ART"),
        @JsonSubTypes.Type(value = Vehicle.class, name = "VEHICLE")
})
public abstract class Item extends Entity {
    private static final long serialVersionUID = 1L;

    private final String name;
    private final String description;
    private final long startingPrice;
    private final String condition;
    private final String location;
    // Ảnh được mã hóa Base64 để gửi qua socket
    private final String imageData;

    protected Item(int id, String name, String description, long startingPrice) {
        this(id, name, description, startingPrice, "Đã qua sử dụng", "", "");
    }

    protected Item(int id, String name, String description, long startingPrice,
                   String condition, String location, String imageData) {
        super(id);
        this.name = name;
        this.description = description;
        this.startingPrice = startingPrice;
        this.condition = condition;
        this.location = location;
        this.imageData = imageData;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public long getStartingPrice() {
        return startingPrice;
    }

    public String getCondition() {
        return condition;
    }

    public String getLocation() {
        return location;
    }

    public String getImageData() {
        return imageData;
    }

    public abstract ItemType getType();

    // Thuộc tính riêng của từng loại (thương hiệu, nghệ sĩ, biển số)
    public abstract String getExtra();

    public String getExtraLabel() {
        return getType().getExtraLabel();
    }

    // Các lớp con ghi đè để thêm thông tin riêng của loại sản phẩm
    public String printInfo() {
        return String.format("#%d %s (%s) - giá khởi điểm %,d VND - %s",
                getId(), name, getType(), startingPrice, condition);
    }

    @Override
    public String toString() {
        return name;
    }
}
