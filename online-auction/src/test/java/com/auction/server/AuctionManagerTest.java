package com.auction.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.auction.exception.AuctionException;
import com.auction.model.Admin;
import com.auction.model.Auction;
import com.auction.model.AuctionStatus;
import com.auction.model.Bidder;
import com.auction.model.ItemType;
import com.auction.model.Seller;
import com.auction.observer.AuctionEvent;
import com.auction.observer.EventType;
import com.auction.protocol.AuctionForm;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AuctionManagerTest {
    private static final LocalDateTime T0 = LocalDateTime.of(2030, 1, 1, 10, 0, 0);

    private AuctionManager manager;
    private final Seller seller = new Seller(1, "seller", "h");
    private final Seller otherSeller = new Seller(2, "other", "h");
    private final Bidder bob = new Bidder(3, "bob", "h");
    private final Bidder carol = new Bidder(4, "carol", "h");
    private final Admin admin = new Admin(5, "admin", "h");

    @BeforeEach
    void setUp() {
        manager = new AuctionManager();
    }

    private AuctionForm form(int delay, int duration) {
        return new AuctionForm(ItemType.ELECTRONICS, "Phone", "desc", 1000, "Apple", delay, duration);
    }

    @Test
    void singletonAlwaysReturnsSameInstance() {
        assertSame(AuctionManager.getInstance(), AuctionManager.getInstance());
    }

    @Test
    void createAuctionStartsImmediatelyWhenNoDelay() throws AuctionException {
        Auction created = manager.createAuction(seller, form(0, 600), T0);
        assertEquals(AuctionStatus.RUNNING, created.getStatus());
        assertEquals("seller", created.getSellerName());
        Auction later = manager.createAuction(seller, form(60, 600), T0);
        assertEquals(AuctionStatus.OPEN, later.getStatus());
        assertEquals(2, manager.listAuctions().size());
    }

    @Test
    void onlySellerCanCreateAndOnlyBidderCanBid() throws AuctionException {
        assertThrows(AuctionException.class, () -> manager.createAuction(bob, form(0, 600), T0));
        Auction created = manager.createAuction(seller, form(0, 600), T0);
        assertThrows(AuctionException.class,
                () -> manager.placeBid(seller, created.getId(), 2000, T0.plusSeconds(1)));
    }

    @Test
    void invalidFormIsRejected() {
        assertThrows(AuctionException.class, () -> manager.createAuction(seller, form(-1, 600), T0));
        assertThrows(AuctionException.class, () -> manager.createAuction(seller, form(0, 0), T0));
        AuctionForm noName = new AuctionForm(ItemType.ART, "", "", 10, "", 0, 60);
        assertThrows(AuctionException.class, () -> manager.createAuction(seller, noName, T0));
    }

    @Test
    void bidFlowAndObserverNotifications() throws AuctionException {
        List<AuctionEvent> events = new ArrayList<>();
        manager.addListener(events::add);
        Auction created = manager.createAuction(seller, form(0, 600), T0);
        Auction afterBid = manager.placeBid(bob, created.getId(), 2000, T0.plusSeconds(5));
        assertEquals(2000, afterBid.getCurrentPrice());
        assertThrows(AuctionException.class,
                () -> manager.placeBid(carol, created.getId(), 1500, T0.plusSeconds(6)));
        assertEquals(2, events.size());
        assertEquals(EventType.CREATED, events.get(0).type());
        assertEquals(EventType.NEW_BID, events.get(1).type());
        assertEquals(2000, events.get(1).auction().getCurrentPrice());
    }

    @Test
    void autoBidIsBidderOnlyAndBroadcastsNewPrice() throws AuctionException {
        List<AuctionEvent> events = new ArrayList<>();
        manager.addListener(events::add);
        Auction created = manager.createAuction(seller, form(0, 600), T0);
        Auction configured = manager.configureAutoBid(bob, created.getId(), 3000, 1, T0.plusSeconds(5));

        assertEquals(bob.getId(), configured.getHighestBidderId());
        assertEquals(1000, configured.getCurrentPrice());
        assertEquals(EventType.NEW_BID, events.get(events.size() - 1).type());
        assertThrows(AuctionException.class,
                () -> manager.configureAutoBid(seller, created.getId(), 5000, 1, T0.plusSeconds(5)));
    }

    @Test
    void autoBidLimitsArePersistedButExcludedFromClientSnapshots() throws AuctionException {
        Auction created = manager.createAuction(seller, form(0, 600), T0);
        manager.configureAutoBid(bob, created.getId(), 5000, 1, T0.plusSeconds(5));
        Auction clientCopy = manager.getAuction(created.getId());
        Auction storageCopy = manager.snapshotForPersistence().get(0);
        try {
            java.lang.reflect.Field field = Auction.class.getDeclaredField("autoBids");
            field.setAccessible(true);
            assertTrue(((List<?>) field.get(clientCopy)).isEmpty());
            assertEquals(1, ((List<?>) field.get(storageCopy)).size());
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Không kiểm tra được dữ liệu lưu auto-bid", e);
        }
    }

    @Test
    void removedListenerNoLongerReceivesEvents() throws AuctionException {
        List<AuctionEvent> events = new ArrayList<>();
        com.auction.observer.BidListener listener = events::add;
        manager.addListener(listener);
        manager.removeListener(listener);
        manager.createAuction(seller, form(0, 600), T0);
        assertTrue(events.isEmpty());
    }

    @Test
    void faultyListenerDoesNotBreakOthers() throws AuctionException {
        List<AuctionEvent> events = new ArrayList<>();
        manager.addListener(e -> {
            throw new IllegalStateException("boom");
        });
        manager.addListener(events::add);
        manager.createAuction(seller, form(0, 600), T0);
        assertEquals(1, events.size());
    }

    @Test
    void tickStartsAndFinishesAuctionsAndPublishesEvents() throws AuctionException {
        List<AuctionEvent> events = new ArrayList<>();
        Auction created = manager.createAuction(seller, form(30, 60), T0);
        manager.addListener(events::add);
        manager.tick(T0.plusSeconds(30));
        manager.tick(T0.plusSeconds(90));
        manager.tick(T0.plusSeconds(100));
        assertEquals(2, events.size());
        assertEquals(EventType.STARTED, events.get(0).type());
        assertEquals(EventType.FINISHED, events.get(1).type());
        assertEquals(AuctionStatus.FINISHED, manager.getAuction(created.getId()).getStatus());
    }

    @Test
    void winnerPaysAfterFinish() throws AuctionException {
        Auction created = manager.createAuction(seller, form(0, 60), T0);
        manager.placeBid(bob, created.getId(), 1500, T0.plusSeconds(5));
        assertThrows(AuctionException.class, () -> manager.pay(bob, created.getId(), T0.plusSeconds(10)));
        assertThrows(AuctionException.class, () -> manager.pay(carol, created.getId(), T0.plusSeconds(61)));
        Auction paid = manager.pay(bob, created.getId(), T0.plusSeconds(61));
        assertEquals(AuctionStatus.PAID, paid.getStatus());
    }

    @Test
    void permissionsForUpdateCancelDelete() throws AuctionException {
        Auction created = manager.createAuction(seller, form(60, 600), T0);
        int id = created.getId();
        assertThrows(AuctionException.class, () -> manager.updateAuction(otherSeller, id, form(0, 60)));
        assertThrows(AuctionException.class, () -> manager.cancelAuction(bob, id));
        assertThrows(AuctionException.class, () -> manager.deleteAuction(otherSeller, id));

        AuctionForm edit = new AuctionForm(ItemType.ELECTRONICS, "Phone mới", "x", 5000, "Apple", 0, 60);
        Auction updated = manager.updateAuction(seller, id, edit);
        assertEquals("Phone mới", updated.getItem().getName());
        assertEquals(5000, updated.getCurrentPrice());

        Auction canceled = manager.cancelAuction(admin, id);
        assertEquals(AuctionStatus.CANCELED, canceled.getStatus());
        manager.deleteAuction(seller, id);
        assertThrows(AuctionException.class, () -> manager.getAuction(id));
    }

    @Test
    void updateChangesItemTypeAndAuctionSchedule() throws AuctionException {
        Auction created = manager.createAuction(seller, form(600, 600), T0);
        AuctionForm edit = new AuctionForm(ItemType.VEHICLE, "Xe máy", "Màu đen", 9000,
                "29A-12345", 120, 1800);

        Auction updated = manager.updateAuction(seller, created.getId(), edit);

        assertEquals(ItemType.VEHICLE, updated.getItem().getType());
        assertEquals("29A-12345", updated.getItem().getExtra());
        assertEquals(9000, updated.getCurrentPrice());
        assertTrue(updated.getStartTime().isAfter(LocalDateTime.now()));
        assertEquals(1800, java.time.Duration.between(
                updated.getStartTime(), updated.getEndTime()).getSeconds());
    }

    @Test
    void cannotUpdateAfterBidOrDeleteRunningAuction() throws AuctionException {
        Auction created = manager.createAuction(seller, form(0, 600), T0);
        int id = created.getId();
        manager.placeBid(bob, id, 2000, T0.plusSeconds(5));
        assertThrows(AuctionException.class, () -> manager.updateAuction(seller, id, form(0, 60)));
        assertThrows(AuctionException.class, () -> manager.deleteAuction(seller, id));
    }

    @Test
    void unknownAuctionIsReported() {
        assertThrows(AuctionException.class, () -> manager.getAuction(999));
        assertThrows(AuctionException.class, () -> manager.placeBid(bob, 999, 100, T0));
    }

    @Test
    void loadRestoresAuctionsAndNextId() throws AuctionException {
        Auction first = manager.createAuction(seller, form(0, 600), T0);
        AuctionManager restored = new AuctionManager();
        restored.load(manager.listAuctions());
        assertEquals(1, restored.listAuctions().size());
        Auction next = restored.createAuction(seller, form(0, 600), T0);
        assertTrue(next.getId() > first.getId());
    }
}
