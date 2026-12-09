package com.auction.client.model;

import com.auction.model.Auction;
import com.auction.observer.AuctionEvent;
import com.auction.observer.EventType;
import java.util.List;
import java.util.function.Predicate;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

/** Model của bảng phiên đấu giá, cập nhật khi nhận sự kiện từ server. */
public class AuctionTableModel {
    private final ObservableList<Auction> rows = FXCollections.observableArrayList();
    private final Predicate<Auction> filter;

    public AuctionTableModel(Predicate<Auction> filter) {
        this.filter = filter;
    }

    public ObservableList<Auction> getRows() {
        return rows;
    }

    public void setAll(List<Auction> auctions) {
        rows.setAll(auctions.stream().filter(filter).toList());
    }

    // Bỏ qua sự kiện cũ hơn dữ liệu đang có (so sánh version)
    public void apply(AuctionEvent event) {
        Auction updated = event.auction();
        int index = indexOf(updated.getId());
        if (event.type() == EventType.DELETED) {
            if (index >= 0) {
                rows.remove(index);
            }
            return;
        }
        if (!filter.test(updated)) {
            return;
        }
        if (index < 0) {
            rows.add(updated);
        } else if (updated.getVersion() >= rows.get(index).getVersion()) {
            rows.set(index, updated);
        }
    }

    private int indexOf(int auctionId) {
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).getId() == auctionId) {
                return i;
            }
        }
        return -1;
    }
}
