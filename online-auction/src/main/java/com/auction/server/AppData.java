package com.auction.server;

import com.auction.model.Auction;
import com.auction.model.User;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/** Dữ liệu người dùng và phiên đấu giá cần được lưu lại. */
public record AppData(List<User> users, List<Auction> auctions) implements Serializable {

    public static AppData empty() {
        return new AppData(new ArrayList<>(), new ArrayList<>());
    }
}
