package com.auction.server;

import com.auction.exception.AuctionException;
import com.auction.factory.ItemFactory;
import com.auction.model.Auction;
import com.auction.model.AuctionStatus;
import com.auction.model.Item;
import com.auction.model.User;
import com.auction.observer.AuctionEvent;
import com.auction.observer.BidListener;
import com.auction.observer.EventType;
import com.auction.protocol.AuctionForm;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Quản lý tất cả phiên đấu giá trên server (Singleton).
 * Cũng là Subject của Observer: các BidListener đăng ký để nhận thông báo khi phiên thay đổi.
 */
public class AuctionManager {
    private static final Logger LOG = Logger.getLogger(AuctionManager.class.getName());
    private static final int MAX_START_DELAY_SECONDS = 365 * 24 * 60 * 60;
    private static final int MAX_DURATION_SECONDS = 30 * 24 * 60 * 60;
    private static final AuctionManager INSTANCE = new AuctionManager();

    private final Map<Integer, Auction> auctions = new ConcurrentHashMap<>();
    private final AtomicInteger nextId = new AtomicInteger(1);
    private final List<BidListener> listeners = new CopyOnWriteArrayList<>();

    // Để package-private cho unit test tạo bản riêng, code thật dùng getInstance()
    AuctionManager() {
    }

    public static AuctionManager getInstance() {
        return INSTANCE;
    }

    public void addListener(BidListener listener) {
        listeners.add(listener);
    }

    public void removeListener(BidListener listener) {
        listeners.remove(listener);
    }

    private void notifyListeners(EventType type, Auction snapshot) {
        AuctionEvent event = new AuctionEvent(type, snapshot.clientSnapshot());
        for (BidListener listener : listeners) {
            try {
                listener.onAuctionEvent(event);
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "Listener gặp lỗi", e);
            }
        }
    }

    public Auction createAuction(User seller, AuctionForm form) throws AuctionException {
        return createAuction(seller, form, LocalDateTime.now());
    }

    public Auction createAuction(User seller, AuctionForm form, LocalDateTime now) throws AuctionException {
        if (!seller.canSell()) {
            throw new AuctionException("Chỉ người bán mới được tạo phiên đấu giá");
        }
        if (form.startDelaySeconds() < 0 || form.startDelaySeconds() > MAX_START_DELAY_SECONDS
                || form.durationSeconds() <= 0 || form.durationSeconds() > MAX_DURATION_SECONDS) {
            throw new AuctionException("Thời gian bắt đầu tối đa 365 ngày; "
                    + "thời lượng phiên tối đa 30 ngày");
        }
        if (form.minimumBidIncrement() <= 0) {
            throw new AuctionException("Bước giá tối thiểu phải lớn hơn 0");
        }
        int id = nextId.getAndIncrement();
        Item item = ItemFactory.create(form.type(), id, form.name(), form.description(),
                form.startingPrice(), form.extra(), form.condition(), form.location(), form.imageData());
        LocalDateTime start = now.plusSeconds(form.startDelaySeconds());
        Auction auction = new Auction(id, item, seller.getId(), seller.getUsername(),
                start, start.plusSeconds(form.durationSeconds()), form.minimumBidIncrement());
        auction.refreshStatus(now);
        auctions.put(id, auction);
        LOG.info("Phiên mới: " + item.printInfo());
        notifyListeners(EventType.CREATED, auction);
        return auction.clientSnapshot();
    }

    public Auction updateAuction(User actor, int auctionId, AuctionForm form) throws AuctionException {
        Auction auction = find(auctionId);
        requireOwnerOrAdmin(actor, auction);
        LocalDateTime now = LocalDateTime.now();
        if (form.startDelaySeconds() < 0 || form.startDelaySeconds() > MAX_START_DELAY_SECONDS
                || form.durationSeconds() <= 0 || form.durationSeconds() > MAX_DURATION_SECONDS) {
            throw new AuctionException("Thời gian bắt đầu tối đa 365 ngày; "
                    + "thời lượng phiên tối đa 30 ngày");
        }
        if (form.minimumBidIncrement() <= 0) {
            throw new AuctionException("Bước giá tối thiểu phải lớn hơn 0");
        }
        Item newItem = ItemFactory.create(form.type(), auctionId, form.name(), form.description(),
                form.startingPrice(), form.extra(), form.condition(), form.location(), form.imageData());
        LocalDateTime newStart = now.plusSeconds(form.startDelaySeconds());
        LocalDateTime newEnd = newStart.plusSeconds(form.durationSeconds());
        auction.replaceItem(newItem, form.minimumBidIncrement(), newStart, newEnd, now);
        notifyListeners(EventType.UPDATED, auction);
        return auction.clientSnapshot();
    }

    public void deleteAuction(User actor, int auctionId) throws AuctionException {
        Auction auction = find(auctionId);
        requireOwnerOrAdmin(actor, auction);
        auction.refreshStatus(LocalDateTime.now());
        if (auction.getStatus() == AuctionStatus.RUNNING) {
            throw new AuctionException("Không thể xóa phiên đang diễn ra, hãy hủy phiên trước");
        }
        auctions.remove(auctionId);
        notifyListeners(EventType.DELETED, auction);
    }

    public Auction cancelAuction(User actor, int auctionId) throws AuctionException {
        Auction auction = find(auctionId);
        requireOwnerOrAdmin(actor, auction);
        auction.refreshStatus(LocalDateTime.now());
        auction.cancel();
        notifyListeners(EventType.CANCELED, auction);
        return auction.clientSnapshot();
    }

    public Auction placeBid(User bidder, int auctionId, long amount) throws AuctionException {
        return placeBid(bidder, auctionId, amount, LocalDateTime.now());
    }

    public Auction placeBid(User bidder, int auctionId, long amount, LocalDateTime now)
            throws AuctionException {
        if (!bidder.canBid()) {
            throw new AuctionException("Chỉ người mua (Bidder) mới được đặt giá");
        }
        Auction auction = find(auctionId);
        auction.placeBid(bidder.getId(), bidder.getUsername(), amount, now);
        notifyListeners(EventType.NEW_BID, auction);
        return auction.clientSnapshot();
    }

    public Auction pay(User user, int auctionId, LocalDateTime now) throws AuctionException {
        Auction auction = find(auctionId);
        auction.refreshStatus(now);
        auction.markPaid(user.getId());
        notifyListeners(EventType.PAID, auction);
        return auction.clientSnapshot();
    }

    /** Bật đấu giá tự động, giá tối đa chỉ lưu ở server. */
    public Auction configureAutoBid(User bidder, int auctionId, long maxBid, long increment)
            throws AuctionException {
        return configureAutoBid(bidder, auctionId, maxBid, increment, LocalDateTime.now());
    }

    public Auction configureAutoBid(User bidder, int auctionId, long maxBid, long increment,
                                    LocalDateTime now) throws AuctionException {
        if (!bidder.canBid()) {
            throw new AuctionException("Chỉ người mua (Bidder) mới được bật đấu giá tự động");
        }
        Auction auction = find(auctionId);
        boolean priceChanged = auction.configureAutoBid(
                bidder.getId(), bidder.getUsername(), maxBid, increment, now);
        notifyListeners(priceChanged ? EventType.NEW_BID : EventType.UPDATED, auction);
        return auction.clientSnapshot();
    }

    /** Scheduler gọi mỗi giây: đến giờ thì mở phiên, hết giờ thì đóng phiên. */
    public void tick(LocalDateTime now) {
        for (Auction auction : auctions.values()) {
            if (auction.refreshStatus(now)) {
                EventType type = auction.getStatus() == AuctionStatus.RUNNING
                        ? EventType.STARTED : EventType.FINISHED;
                notifyListeners(type, auction);
            }
        }
    }

    public Auction getAuction(int auctionId) throws AuctionException {
        return find(auctionId).clientSnapshot();
    }

    public List<Auction> listAuctions() {
        List<Auction> result = new ArrayList<>();
        for (Auction auction : auctions.values()) {
            result.add(auction.clientSnapshot());
        }
        result.sort(Comparator.comparingInt(Auction::getId));
        return result;
    }

    public void load(Collection<Auction> loaded) {
        int max = 0;
        for (Auction auction : loaded) {
            auctions.put(auction.getId(), auction);
            max = Math.max(max, auction.getId());
        }
        nextId.set(max + 1);
    }

    // Bản đầy đủ chỉ để server lưu dữ liệu, không gửi cho client
    public List<Auction> snapshotForPersistence() {
        List<Auction> result = new ArrayList<>();
        for (Auction auction : auctions.values()) {
            result.add(auction.snapshot());
        }
        result.sort(Comparator.comparingInt(Auction::getId));
        return result;
    }

    private Auction find(int auctionId) throws AuctionException {
        Auction auction = auctions.get(auctionId);
        if (auction == null) {
            throw new AuctionException("Không tìm thấy phiên đấu giá #" + auctionId);
        }
        return auction;
    }

    private void requireOwnerOrAdmin(User actor, Auction auction) throws AuctionException {
        boolean owner = auction.getSellerId() == actor.getId();
        if (!owner && !actor.canAdmin()) {
            throw new AuctionException("Bạn không có quyền thao tác trên phiên đấu giá này");
        }
    }
}
