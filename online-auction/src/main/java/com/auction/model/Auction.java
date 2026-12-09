package com.auction.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

import com.auction.exception.AuctionClosedException;
import com.auction.exception.AuctionException;
import com.auction.exception.InvalidBidException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

/**
 * Một phiên đấu giá. Các hàm đọc/ghi trạng thái đều synchronized
 * để nhiều người đặt giá cùng lúc không bị mất dữ liệu (lost update).
 */
public class Auction extends Entity {
    private static final long serialVersionUID = 1L;

    public static final int NO_BIDDER = 0;
    // Giá lớn nhất cho phép, để phép cộng không bị tràn số
    public static final long MAX_PRICE = 1_000_000_000_000L;
    // Bid trong 30 giây cuối thì gia hạn thêm 30 giây
    public static final Duration SNIPING_WINDOW = Duration.ofSeconds(30);
    public static final Duration EXTENSION = Duration.ofSeconds(30);

    private Item item;
    private final int sellerId;
    private final String sellerName;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private AuctionStatus status = AuctionStatus.OPEN;
    private long currentPrice;
    private long minimumBidIncrement;
    private int highestBidderId = NO_BIDDER;
    private String highestBidderName = "";
    private final ArrayList<BidTransaction> bids = new ArrayList<>();
    // maxBid của auto-bid là bí mật nên chỉ có ở bản server
    private ArrayList<AutoBid> autoBids = new ArrayList<>();
    private long nextAutoBidSequence;
    // Tăng mỗi khi phiên thay đổi, client dùng để bỏ qua dữ liệu cũ
    private long version;

    public Auction(int id, Item item, int sellerId, String sellerName,
                   LocalDateTime startTime, LocalDateTime endTime) {
        this(id, item, sellerId, sellerName, startTime, endTime, 1);
    }

    public Auction(int id, Item item, int sellerId, String sellerName,
                   LocalDateTime startTime, LocalDateTime endTime, long minimumBidIncrement) {
        super(id);
        if (!endTime.isAfter(startTime)) {
            throw new IllegalArgumentException("Thời gian kết thúc phải sau thời gian bắt đầu");
        }
        if (minimumBidIncrement <= 0 || minimumBidIncrement > MAX_PRICE) {
            throw new IllegalArgumentException("Bước giá không hợp lệ");
        }
        this.item = item;
        this.sellerId = sellerId;
        this.sellerName = sellerName;
        this.startTime = startTime;
        this.endTime = endTime;
        this.currentPrice = item.getStartingPrice();
        this.minimumBidIncrement = minimumBidIncrement;
    }

    @JsonCreator
    public Auction(@JsonProperty("id") int id,
                   @JsonProperty("item") Item item,
                   @JsonProperty("sellerId") int sellerId,
                   @JsonProperty("sellerName") String sellerName,
                   @JsonProperty("startTime") LocalDateTime startTime,
                   @JsonProperty("endTime") LocalDateTime endTime,
                   @JsonProperty("status") AuctionStatus status,
                   @JsonProperty("currentPrice") long currentPrice,
                   @JsonProperty("minimumBidIncrement") long minimumBidIncrement,
                   @JsonProperty("highestBidderId") int highestBidderId,
                   @JsonProperty("highestBidderName") String highestBidderName,
                   @JsonProperty("bids") List<BidTransaction> bids,
                   @JsonProperty("autoBids") List<AutoBid> autoBids,
                   @JsonProperty("nextAutoBidSequence") long nextAutoBidSequence,
                   @JsonProperty("version") long version) {
        super(id);
        this.item = item;
        this.sellerId = sellerId;
        this.sellerName = sellerName;
        this.startTime = startTime;
        this.endTime = endTime;
        this.status = status == null ? AuctionStatus.OPEN : status;
        this.currentPrice = currentPrice;
        this.minimumBidIncrement = minimumBidIncrement;
        this.highestBidderId = highestBidderId;
        this.highestBidderName = highestBidderName == null ? "" : highestBidderName;
        if (bids != null) {
            this.bids.addAll(bids);
        }
        if (autoBids != null) {
            this.autoBids.addAll(autoBids);
        }
        this.nextAutoBidSequence = nextAutoBidSequence;
        this.version = version;
    }

    // Tạo bản sao của phiên; chỉ bản server mới giữ danh sách auto-bid
    private Auction(Auction other, boolean keepAutoBids) {
        super(other.getId());
        this.item = other.item;
        this.sellerId = other.sellerId;
        this.sellerName = other.sellerName;
        this.startTime = other.startTime;
        this.endTime = other.endTime;
        this.status = other.status;
        this.currentPrice = other.currentPrice;
        this.minimumBidIncrement = other.minimumBidIncrement;
        this.highestBidderId = other.highestBidderId;
        this.highestBidderName = other.highestBidderName;
        this.bids.addAll(other.bids);
        if (keepAutoBids) {
            this.autoBids.addAll(other.autoBids);
        }
        this.nextAutoBidSequence = other.nextAutoBidSequence;
        this.version = other.version;
    }

    /** Đặt giá thủ công. Sau đó kiểm tra xem có auto-bid nào cần trả giá lại không. */
    public synchronized BidTransaction placeBid(int bidderId, String bidderName, long amount,
                                                LocalDateTime now) throws AuctionException {
        if (!isBiddingOpen(now)) {
            throw new AuctionClosedException("Phiên đấu giá không nhận đặt giá (" + status + ")");
        }
        if (bidderId == sellerId) {
            throw new InvalidBidException("Người bán không được tự đặt giá");
        }
        if (bidderId == highestBidderId) {
            throw new InvalidBidException("Bạn đang là người giữ giá cao nhất");
        }
        long minimum = getMinimumNextBid();
        if (amount < minimum) {
            throw new InvalidBidException(String.format("Giá đặt phải từ %,d trở lên", minimum));
        }
        if (amount > MAX_PRICE) {
            throw new InvalidBidException(String.format("Giá đặt tối đa là %,d", MAX_PRICE));
        }
        acceptBid(bidderId, bidderName, amount, now);
        resolveAutoBids(now);
        return bids.get(bids.size() - 1);
    }

    /**
     * Đăng ký hoặc cập nhật đấu giá tự động.
     * Trả về true nếu việc này làm giá thay đổi.
     */
    public synchronized boolean configureAutoBid(int bidderId, String bidderName, long maxBid,
                                                 long increment, LocalDateTime now)
            throws AuctionException {
        if (!isBiddingOpen(now)) {
            throw new AuctionClosedException("Chỉ bật đấu giá tự động khi phiên đang diễn ra");
        }
        if (bidderId == sellerId) {
            throw new InvalidBidException("Người bán không được tham gia đấu giá");
        }
        if (maxBid < getMinimumNextBid()) {
            throw new InvalidBidException("Giá tối đa phải từ " + getMinimumNextBid() + " trở lên");
        }
        if (maxBid > MAX_PRICE) {
            throw new InvalidBidException(String.format("Giá tối đa là %,d", MAX_PRICE));
        }
        if (increment < minimumBidIncrement || increment > MAX_PRICE) {
            throw new InvalidBidException("Bước giá phải từ " + minimumBidIncrement + " trở lên");
        }

        // Nếu người này đã đăng ký rồi thì giữ nguyên thứ tự đăng ký cũ
        long sequence = nextAutoBidSequence;
        int oldIndex = -1;
        for (int i = 0; i < autoBids.size(); i++) {
            if (autoBids.get(i).bidderId() == bidderId) {
                oldIndex = i;
                sequence = autoBids.get(i).sequence();
            }
        }
        AutoBid autoBid = new AutoBid(bidderId, bidderName, maxBid, increment, sequence);
        if (oldIndex >= 0) {
            autoBids.set(oldIndex, autoBid);
        } else {
            autoBids.add(autoBid);
            nextAutoBidSequence++;
        }

        int bidsBefore = bids.size();
        version++;
        resolveAutoBids(now);
        return bids.size() > bidsBefore;
    }

    // Ghi nhận một bid hợp lệ (dùng cho cả bid thủ công và bid tự động)
    private void acceptBid(int bidderId, String bidderName, long amount, LocalDateTime now) {
        bids.add(new BidTransaction(bidderId, bidderName, amount, now));
        currentPrice = amount;
        highestBidderId = bidderId;
        highestBidderName = bidderName;
        status = AuctionStatus.RUNNING;
        if (Duration.between(now, endTime).compareTo(SNIPING_WINDOW) <= 0) {
            endTime = endTime.plus(EXTENSION);
        }
        version++;
    }

    /**
     * Xử lý đấu giá tự động. Dùng PriorityQueue để lấy người có maxBid cao nhất
     * (bằng nhau thì ai đăng ký trước được ưu tiên). Người đó chỉ trả vừa đủ để
     * vượt đối thủ, và không bao giờ vượt quá maxBid của mình.
     */
    private void resolveAutoBids(LocalDateTime now) {
        if (autoBids.isEmpty()) {
            return;
        }
        PriorityQueue<AutoBid> queue = new PriorityQueue<>(
                Comparator.comparingLong(AutoBid::maxBid).reversed()
                        .thenComparingLong(AutoBid::sequence));
        queue.addAll(autoBids);

        AutoBid best = queue.poll();
        long minimum = getMinimumNextBid();
        if (best.bidderId() == highestBidderId || best.maxBid() < minimum) {
            return;
        }

        // Giá mới dựa trên giá hiện tại và bước giá của người dùng.
        long target = bids.isEmpty() ? minimum : Math.max(minimum, currentPrice + best.increment());
        AutoBid second = queue.peek();
        if (second != null) {
            target = Math.max(target, second.maxBid() + best.increment());
        }
        target = Math.min(target, best.maxBid());
        acceptBid(best.bidderId(), best.bidderName(), target, now);
    }

    private boolean isBiddingOpen(LocalDateTime now) {
        boolean statusOk = status == AuctionStatus.OPEN || status == AuctionStatus.RUNNING;
        return statusOk && !now.isBefore(startTime) && now.isBefore(endTime);
    }

    /** Cập nhật trạng thái theo thời gian. Trả về true nếu có thay đổi. */
    public synchronized boolean refreshStatus(LocalDateTime now) {
        AuctionStatus before = status;
        if (status == AuctionStatus.OPEN && !now.isBefore(startTime)) {
            status = AuctionStatus.RUNNING;
        }
        if (status == AuctionStatus.RUNNING && !now.isBefore(endTime)) {
            status = AuctionStatus.FINISHED;
        }
        if (before != status) {
            version++;
            return true;
        }
        return false;
    }

    /** Người thắng thanh toán: FINISHED -> PAID. */
    public synchronized void markPaid(int userId) throws AuctionException {
        if (status != AuctionStatus.FINISHED) {
            throw new AuctionException("Chỉ thanh toán được phiên đã kết thúc");
        }
        if (highestBidderId == NO_BIDDER) {
            throw new AuctionException("Phiên này không có người thắng");
        }
        if (userId != highestBidderId) {
            throw new AuctionException("Chỉ người thắng mới được thanh toán");
        }
        status = AuctionStatus.PAID;
        version++;
    }

    /** Hủy phiên, chỉ được khi phiên chưa kết thúc. */
    public synchronized void cancel() throws AuctionException {
        if (status != AuctionStatus.OPEN && status != AuctionStatus.RUNNING) {
            throw new AuctionException("Chỉ hủy được phiên chưa kết thúc");
        }
        status = AuctionStatus.CANCELED;
        version++;
    }

    /** Sửa thông tin sản phẩm và thời gian khi phiên chưa bắt đầu. */
    public synchronized void replaceItem(Item newItem, long newMinimumBidIncrement,
                                         LocalDateTime newStartTime, LocalDateTime newEndTime,
                                         LocalDateTime now) throws AuctionException {
        refreshStatus(now);
        if (newStartTime == null || newStartTime.isBefore(now)) {
            throw new AuctionException("Thời gian bắt đầu không hợp lệ");
        }
        replaceItemData(newItem, newMinimumBidIncrement, newStartTime, newEndTime);
    }

    public synchronized void replaceItem(Item newItem) throws AuctionException {
        replaceItemData(newItem, minimumBidIncrement, startTime, endTime);
    }

    public synchronized void replaceItem(Item newItem, long newMinimumBidIncrement) throws AuctionException {
        replaceItemData(newItem, newMinimumBidIncrement, startTime, endTime);
    }

    private void replaceItemData(Item newItem, long newMinimumBidIncrement,
                                 LocalDateTime newStartTime, LocalDateTime newEndTime)
            throws AuctionException {
        if (status != AuctionStatus.OPEN || !bids.isEmpty()) {
            throw new AuctionException("Chỉ sửa phiên chưa bắt đầu và chưa có người đặt giá");
        }
        if (newMinimumBidIncrement <= 0 || newMinimumBidIncrement > MAX_PRICE) {
            throw new AuctionException("Bước giá không hợp lệ");
        }
        if (newEndTime == null || !newEndTime.isAfter(newStartTime)) {
            throw new AuctionException("Thời gian phiên đấu giá không hợp lệ");
        }
        this.item = newItem;
        this.currentPrice = newItem.getStartingPrice();
        this.minimumBidIncrement = newMinimumBidIncrement;
        this.startTime = newStartTime;
        this.endTime = newEndTime;
        version++;
    }

    /** Bản sao đầy đủ (có auto-bid) để server lưu dữ liệu. */
    public synchronized Auction snapshot() {
        return new Auction(this, true);
    }

    /** Bản sao gửi cho client, không có maxBid của ai. */
    public synchronized Auction clientSnapshot() {
        return new Auction(this, false);
    }

    public synchronized long getMinimumNextBid() {
        return bids.isEmpty() ? currentPrice : currentPrice + minimumBidIncrement;
    }

    public synchronized long getMinimumBidIncrement() {
        return minimumBidIncrement;
    }

    public synchronized boolean hasWinner() {
        return (status == AuctionStatus.FINISHED || status == AuctionStatus.PAID)
                && highestBidderId != NO_BIDDER;
    }

    public int getSellerId() {
        return sellerId;
    }

    public String getSellerName() {
        return sellerName;
    }

    public synchronized LocalDateTime getStartTime() {
        return startTime;
    }

    public synchronized Item getItem() {
        return item;
    }

    public synchronized LocalDateTime getEndTime() {
        return endTime;
    }

    public synchronized AuctionStatus getStatus() {
        return status;
    }

    public synchronized long getCurrentPrice() {
        return currentPrice;
    }

    public synchronized int getHighestBidderId() {
        return highestBidderId;
    }

    public synchronized String getHighestBidderName() {
        return highestBidderName;
    }

    public synchronized List<BidTransaction> getBids() {
        return List.copyOf(bids);
    }

    public synchronized long getVersion() {
        return version;
    }

    public synchronized long getNextAutoBidSequence() {
        return nextAutoBidSequence;
    }

    public synchronized List<AutoBid> getAutoBids() {
        return List.copyOf(autoBids);
    }
}
