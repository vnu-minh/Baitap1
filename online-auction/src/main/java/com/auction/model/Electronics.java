package com.auction.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

/** Sản phẩm điện tử. */
public class Electronics extends Item {
    private static final long serialVersionUID = 1L;

    private final String brand;

    public Electronics(int id, String name, String description, long startingPrice, String brand) {
        this(id, name, description, startingPrice, brand, "Đã qua sử dụng", "", "");
    }

    @JsonCreator
    public Electronics(@JsonProperty("id") int id,
                 @JsonProperty("name") String name,
                 @JsonProperty("description") String description,
                 @JsonProperty("startingPrice") long startingPrice,
                 @JsonProperty("extra") String brand,
                 @JsonProperty("condition") String condition,
                 @JsonProperty("location") String location,
                 @JsonProperty("imageData") String imageData) {
        super(id, name, description, startingPrice, condition, location, imageData);
        this.brand = brand;
    }

    @Override
    public ItemType getType() {
        return ItemType.ELECTRONICS;
    }

    @Override
    public String getExtra() {
        return brand;
    }

    @Override
    public String printInfo() {
        return super.printInfo() + " - Thương hiệu: " + brand;
    }
}
