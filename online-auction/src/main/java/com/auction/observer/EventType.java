package com.auction.observer;

/** Các loại sự kiện của một phiên đấu giá. */
public enum EventType {
    CREATED, UPDATED, STARTED, NEW_BID, FINISHED, CANCELED, PAID, DELETED
}
