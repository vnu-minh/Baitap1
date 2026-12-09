package com.auction.observer;

import com.auction.model.Auction;
import java.io.Serializable;

/** Sự kiện gửi cho Observer: loại sự kiện và bản sao của phiên đấu giá. */
public record AuctionEvent(EventType type, Auction auction) implements Serializable {
}
