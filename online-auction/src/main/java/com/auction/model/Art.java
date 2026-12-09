package com.auction.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

/** Tác phẩm nghệ thuật. */
public class Art extends Item {
    private static final long serialVersionUID = 1L;

    private final String artist;

    public Art(int id, String name, String description, long startingPrice, String artist) {
        this(id, name, description, startingPrice, artist, "Đã qua sử dụng", "", "");
    }

    @JsonCreator
    public Art(@JsonProperty("id") int id,
                 @JsonProperty("name") String name,
                 @JsonProperty("description") String description,
                 @JsonProperty("startingPrice") long startingPrice,
                 @JsonProperty("extra") String artist,
                 @JsonProperty("condition") String condition,
                 @JsonProperty("location") String location,
                 @JsonProperty("imageData") String imageData) {
        super(id, name, description, startingPrice, condition, location, imageData);
        this.artist = artist;
    }

    @Override
    public ItemType getType() {
        return ItemType.ART;
    }

    @Override
    public String getExtra() {
        return artist;
    }

    @Override
    public String printInfo() {
        return super.printInfo() + " - Nghệ sĩ: " + artist;
    }
}
