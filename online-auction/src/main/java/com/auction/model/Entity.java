package com.auction.model;

import java.io.Serializable;

/** Lớp cơ sở cho các đối tượng có id: User, Item, Auction. */
public abstract class Entity implements Serializable {
    private static final long serialVersionUID = 1L;

    private final int id;

    protected Entity(int id) {
        this.id = id;
    }

    public int getId() {
        return id;
    }
}
