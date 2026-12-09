package com.auction.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.auction.model.Auction;
import com.auction.model.AuctionStatus;
import com.auction.model.ItemType;
import com.auction.observer.AuctionEvent;
import com.auction.observer.EventType;
import com.auction.factory.ItemFactory;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class JsonAuctionTest {

    @Test
    void auctionEventKeepsItemSubtypeAndBidHistory() throws Exception {
        LocalDateTime start = LocalDateTime.of(2030, 1, 1, 10, 0);
        Auction auction = new Auction(4,
                ItemFactory.create(ItemType.ART, 4, "Tranh", "Mô tả", 500, "An"),
                2, "seller", start, start.plusHours(1), 50);
        auction.placeBid(3, "bob", 700, start.plusMinutes(1));
        AuctionEvent event = new AuctionEvent(EventType.NEW_BID, auction.clientSnapshot());

        String line = JsonProtocol.serverLine(event);
        JsonProtocol.WireMessage message = JsonProtocol.readLine(line);
        AuctionEvent restored = JsonProtocol.readPayload(message.payload(), AuctionEvent.class);

        assertEquals("EVENT", message.type());
        assertEquals(EventType.NEW_BID, restored.type());
        assertNotNull(restored.auction().getItem());
        assertEquals(ItemType.ART, restored.auction().getItem().getType());
        assertEquals("An", restored.auction().getItem().getExtra());
        assertEquals(700, restored.auction().getCurrentPrice());
        assertEquals(1, restored.auction().getBids().size());
        assertEquals(AuctionStatus.RUNNING, restored.auction().getStatus());
    }
}
