package com.auction.observer;

/** Observer: AuctionManager gọi hàm này mỗi khi có phiên đấu giá thay đổi. */
public interface BidListener {

    void onAuctionEvent(AuctionEvent event);
}
