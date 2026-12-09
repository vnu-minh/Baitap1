package com.auction.model;

import java.io.Serializable;
import java.time.LocalDateTime;

/** Một lượt đặt giá. */
public record BidTransaction(int bidderId, String bidderName, long amount, LocalDateTime time)
        implements Serializable {
}
