package com.auction.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

/** Phương tiện. */
public class Vehicle extends Item {
    private static final long serialVersionUID = 1L;

    private final String licensePlate;

    public Vehicle(int id, String name, String description, long startingPrice, String licensePlate) {
        this(id, name, description, startingPrice, licensePlate, "Đã qua sử dụng", "", "");
    }

    @JsonCreator
    public Vehicle(@JsonProperty("id") int id,
                   @JsonProperty("name") String name,
                   @JsonProperty("description") String description,
                   @JsonProperty("startingPrice") long startingPrice,
                   @JsonProperty("extra") String licensePlate,
                   @JsonProperty("condition") String condition,
                   @JsonProperty("location") String location,
                   @JsonProperty("imageData") String imageData) {
        super(id, name, description, startingPrice, condition, location, imageData);
        this.licensePlate = licensePlate;
    }

    @Override
    public ItemType getType() {
        return ItemType.VEHICLE;
    }

    @Override
    public String getExtra() {
        return licensePlate;
    }

    @Override
    public String printInfo() {
        return super.printInfo() + " - Biển số: " + licensePlate;
    }
}
