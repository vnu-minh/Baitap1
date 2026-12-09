package com.auction.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.auction.exception.AuctionClosedException;
import com.auction.exception.AuctionException;
import com.auction.exception.InvalidBidException;
import com.auction.factory.ItemFactory;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AuctionTest {
    private static final LocalDateTime T0 = LocalDateTime.of(2030, 1, 1, 10, 0, 0);
    private static final int SELLER = 1;
    private static final int BOB = 2;
    private static final int CAROL = 3;

    private Auction auction;

    @BeforeEach
    void setUp() throws AuctionException {
        Item item = ItemFactory.create(ItemType.ELECTRONICS, 1, "Laptop", "Mô tả", 1000, "Dell");
        auction = new Auction(1, item, SELLER, "seller", T0, T0.plusMinutes(10));
    }

    @Test
    void validBidUpdatesPriceAndHighestBidder() throws AuctionException {
        auction.placeBid(BOB, "bob", 1500, T0.plusMinutes(1));
        assertEquals(1500, auction.getCurrentPrice());
        assertEquals(BOB, auction.getHighestBidderId());
        assertEquals(AuctionStatus.RUNNING, auction.getStatus());
        assertEquals(1, auction.getBids().size());
    }

    @Test
    void sellerDefinedBidIncrementIsAppliedAfterFirstBid() throws AuctionException {
        Item item = ItemFactory.create(ItemType.ELECTRONICS, 9, "Phone", "", 1000, "Apple");
        Auction customStepAuction = new Auction(9, item, SELLER, "seller", T0,
                T0.plusMinutes(10), 500);
        assertEquals(1000, customStepAuction.getMinimumNextBid());
        customStepAuction.placeBid(BOB, "bob", 1000, T0.plusMinutes(1));
        assertEquals(1500, customStepAuction.getMinimumNextBid());
        assertThrows(InvalidBidException.class,
                () -> customStepAuction.placeBid(CAROL, "carol", 1499, T0.plusMinutes(2)));
        customStepAuction.placeBid(CAROL, "carol", 1500, T0.plusMinutes(2));
        assertEquals(2000, customStepAuction.getMinimumNextBid());
    }

    @Test
    void firstBidBelowStartingPriceIsRejected() {
        assertThrows(InvalidBidException.class, () -> auction.placeBid(BOB, "bob", 500, T0.plusMinutes(1)));
    }

    @Test
    void bidMustBeHigherThanCurrentPrice() throws AuctionException {
        auction.placeBid(BOB, "bob", 1500, T0.plusMinutes(1));
        assertThrows(InvalidBidException.class, () -> auction.placeBid(CAROL, "carol", 1500, T0.plusMinutes(2)));
        assertThrows(InvalidBidException.class, () -> auction.placeBid(CAROL, "carol", 1400, T0.plusMinutes(2)));
        assertEquals(1500, auction.getCurrentPrice());
    }

    @Test
    void sellerAndCurrentLeaderCannotBid() throws AuctionException {
        assertThrows(InvalidBidException.class, () -> auction.placeBid(SELLER, "seller", 2000, T0.plusMinutes(1)));
        auction.placeBid(BOB, "bob", 1500, T0.plusMinutes(1));
        assertThrows(InvalidBidException.class, () -> auction.placeBid(BOB, "bob", 1600, T0.plusMinutes(2)));
    }

    @Test
    void cannotBidBeforeStartOrAfterEnd() {
        assertThrows(AuctionClosedException.class,
                () -> auction.placeBid(BOB, "bob", 1500, T0.minusMinutes(1)));
        assertThrows(AuctionClosedException.class,
                () -> auction.placeBid(BOB, "bob", 1500, T0.plusMinutes(11)));
    }

    @Test
    void antiSnipingExtendsEndTimeOnLateBid() throws AuctionException {
        LocalDateTime end = T0.plusMinutes(10);
        auction.placeBid(BOB, "bob", 1500, end.minusSeconds(10));
        assertEquals(end.plus(Auction.EXTENSION), auction.getEndTime());
    }

    @Test
    void earlyBidDoesNotExtendEndTime() throws AuctionException {
        LocalDateTime end = T0.plusMinutes(10);
        auction.placeBid(BOB, "bob", 1500, T0.plusMinutes(1));
        assertEquals(end, auction.getEndTime());
    }

    @Test
    void statusFollowsTime() {
        assertFalse(auction.refreshStatus(T0.minusSeconds(1)));
        assertEquals(AuctionStatus.OPEN, auction.getStatus());
        assertTrue(auction.refreshStatus(T0));
        assertEquals(AuctionStatus.RUNNING, auction.getStatus());
        assertTrue(auction.refreshStatus(T0.plusMinutes(10)));
        assertEquals(AuctionStatus.FINISHED, auction.getStatus());
        assertFalse(auction.refreshStatus(T0.plusMinutes(20)));
    }

    @Test
    void winnerCanPayAfterFinish() throws AuctionException {
        auction.placeBid(BOB, "bob", 1500, T0.plusMinutes(1));
        assertThrows(AuctionException.class, () -> auction.markPaid(BOB));
        auction.refreshStatus(T0.plusMinutes(10));
        assertTrue(auction.hasWinner());
        assertThrows(AuctionException.class, () -> auction.markPaid(CAROL));
        auction.markPaid(BOB);
        assertEquals(AuctionStatus.PAID, auction.getStatus());
    }

    @Test
    void finishedWithoutBidsHasNoWinner() {
        auction.refreshStatus(T0.plusMinutes(10));
        assertFalse(auction.hasWinner());
        assertThrows(AuctionException.class, () -> auction.markPaid(BOB));
    }

    @Test
    void cancelOnlyBeforeFinish() throws AuctionException {
        auction.cancel();
        assertEquals(AuctionStatus.CANCELED, auction.getStatus());
        assertThrows(AuctionException.class, () -> auction.cancel());
        assertThrows(AuctionClosedException.class,
                () -> auction.placeBid(BOB, "bob", 1500, T0.plusMinutes(1)));
    }

    @Test
    void replaceItemOnlyWhenNoBids() throws AuctionException {
        Item newItem = ItemFactory.create(ItemType.ELECTRONICS, 1, "Laptop mới", "", 2000, "HP");
        auction.replaceItem(newItem);
        assertEquals(2000, auction.getCurrentPrice());
        auction.refreshStatus(T0);
        assertThrows(AuctionException.class, () -> auction.replaceItem(newItem));
    }

    @Test
    void snapshotIsIndependentAndVersionIncreases() throws AuctionException {
        Auction before = auction.snapshot();
        auction.placeBid(BOB, "bob", 1500, T0.plusMinutes(1));
        assertEquals(1000, before.getCurrentPrice());
        assertEquals(0, before.getBids().size());
        assertTrue(auction.getVersion() > before.getVersion());
    }

    @Test
    void invalidTimeRangeIsRejected() throws AuctionException {
        Item item = ItemFactory.create(ItemType.ART, 2, "Tranh", "", 100, "A");
        assertThrows(IllegalArgumentException.class, () -> new Auction(2, item, SELLER, "s", T0, T0));
    }

    @Test
    void autoBidRaisesPriceJustEnoughAndNeverExceedsMaximum() throws AuctionException {
        Item item = ItemFactory.create(ItemType.ELECTRONICS, 10, "Laptop", "Mô tả", 1000, "Dell");
        Auction steppedAuction = new Auction(10, item, SELLER, "seller", T0,
                T0.plusMinutes(10), 100);
        steppedAuction.configureAutoBid(BOB, "bob", 5000, 100, T0.plusMinutes(1));
        assertEquals(1000, steppedAuction.getCurrentPrice());
        assertEquals(BOB, steppedAuction.getHighestBidderId());

        steppedAuction.configureAutoBid(CAROL, "carol", 4000, 100, T0.plusMinutes(1));
        steppedAuction.placeBid(4, "dave", 2000, T0.plusMinutes(2));

        assertEquals(4100, steppedAuction.getCurrentPrice());
        assertEquals(BOB, steppedAuction.getHighestBidderId());
        assertEquals(4100, steppedAuction.getBids().get(steppedAuction.getBids().size() - 1).amount());
        assertTrue(steppedAuction.getCurrentPrice() <= 5000);
    }

    @Test
    void equalAutoBidMaximumHonorsEarlierRegistration() throws AuctionException {
        auction.configureAutoBid(BOB, "bob", 3000, 1, T0.plusMinutes(1));
        auction.configureAutoBid(CAROL, "carol", 3000, 1, T0.plusMinutes(1));
        auction.placeBid(4, "dave", 1500, T0.plusMinutes(2));

        assertEquals(BOB, auction.getHighestBidderId());
        assertEquals(3000, auction.getCurrentPrice());
    }

    @Test
    void autoBidUsesIncrementOfTheUser() throws AuctionException {
        auction.placeBid(BOB, "bob", 1500, T0.plusMinutes(1));
        // Carol có bước giá 200 nên khi bị vượt sẽ trả cao hơn 200
        auction.configureAutoBid(CAROL, "carol", 5000, 200, T0.plusMinutes(2));
        assertEquals(CAROL, auction.getHighestBidderId());
        assertEquals(1700, auction.getCurrentPrice());
    }

    @Test
    void autoBidIncrementMustNotBeBelowAuctionIncrement() throws AuctionException {
        Item item = ItemFactory.create(ItemType.ART, 11, "Tranh", "", 1000, "A");
        Auction stepped = new Auction(11, item, SELLER, "seller", T0, T0.plusMinutes(10), 100);
        assertThrows(InvalidBidException.class,
                () -> stepped.configureAutoBid(BOB, "bob", 5000, 50, T0.plusMinutes(1)));
    }

    @Test
    void priceAboveLimitIsRejected() {
        assertThrows(InvalidBidException.class,
                () -> auction.placeBid(BOB, "bob", Auction.MAX_PRICE + 1, T0.plusMinutes(1)));
    }

    @Test
    void autoBidRejectsSellerAndMaximumBelowNextBid() {
        assertThrows(InvalidBidException.class,
                () -> auction.configureAutoBid(SELLER, "seller", 2000, 1, T0.plusMinutes(1)));
        assertThrows(InvalidBidException.class,
                () -> auction.configureAutoBid(BOB, "bob", 999, 1, T0.plusMinutes(1)));
    }

    @Test
    void clientSnapshotDoesNotCarryServerAutoBidState() throws AuctionException {
        auction.configureAutoBid(BOB, "bob", 5000, 1, T0.plusMinutes(1));
        Auction publicCopy = auction.clientSnapshot();
        Auction storedCopy = auction.snapshot();
        assertEquals(auction.getCurrentPrice(), publicCopy.getCurrentPrice());
        assertEquals(auction.getBids().size(), storedCopy.getBids().size());
        // Bản gửi cho client không được chứa maxBid
        try {
            java.lang.reflect.Field field = Auction.class.getDeclaredField("autoBids");
            field.setAccessible(true);
            assertTrue(((List<?>) field.get(publicCopy)).isEmpty());
            assertEquals(1, ((List<?>) field.get(storedCopy)).size());
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("Không kiểm tra được snapshot auto-bid", e);
        }
    }

    // 50 luồng đặt giá cùng lúc: kết quả phải nhất quán, không mất cập nhật
    @Test
    void concurrentBiddingKeepsStateConsistent() throws InterruptedException {
        int threads = 50;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch go = new CountDownLatch(1);
        AtomicInteger accepted = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();

        for (int i = 1; i <= threads; i++) {
            int bidder = 100 + i;
            long amount = 1000L + i * 100L;
            pool.submit(() -> {
                try {
                    go.await();
                    auction.placeBid(bidder, "user" + bidder, amount, T0.plusMinutes(1));
                    accepted.incrementAndGet();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (AuctionException e) {
                    rejected.incrementAndGet();
                }
            });
        }
        go.countDown();
        pool.shutdown();
        assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));

        List<BidTransaction> bids = auction.getBids();
        assertEquals(threads, accepted.get() + rejected.get());
        assertEquals(accepted.get(), bids.size());
        assertEquals(1000L + threads * 100L, auction.getCurrentPrice());
        assertEquals(100 + threads, auction.getHighestBidderId());
        for (int i = 1; i < bids.size(); i++) {
            assertTrue(bids.get(i).amount() > bids.get(i - 1).amount(), "Giá phải tăng dần");
        }
    }
}
