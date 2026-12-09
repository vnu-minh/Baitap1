package com.auction.client.controller;

import com.auction.client.AuctionApi;
import com.auction.client.ServerConnection;
import com.auction.client.Session;
import com.auction.client.ViewNavigator;
import com.auction.client.util.Async;
import com.auction.client.util.Dialogs;
import com.auction.client.util.Formats;
import com.auction.model.Auction;
import com.auction.model.AuctionStatus;
import com.auction.model.BidTransaction;
import com.auction.model.Item;
import com.auction.model.Role;
import com.auction.model.UserInfo;
import java.io.ByteArrayInputStream;
import java.util.Base64;
import com.auction.observer.AuctionEvent;
import com.auction.observer.EventType;
import com.auction.protocol.Response;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.function.Consumer;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.util.Duration;

/** Chi tiết sản phẩm và phiên đấu giá trực tiếp. */
public class AuctionRoomController {
    @FXML private Label nameLabel;
    @FXML private Label statusLabel;
    @FXML private Label typeLabel;
    @FXML private Label descriptionLabel;
    @FXML private Label conditionLabel;
    @FXML private Label locationLabel;
    @FXML private Label incrementLabel;
    @FXML private Label productImagePlaceholder;
    @FXML private ImageView productImageView;
    @FXML private Label sellerLabel;
    @FXML private Label priceLabel;
    @FXML private Label bidderLabel;
    @FXML private Label timeLabel;
    @FXML private Label messageLabel;
    @FXML private TextField bidField;
    @FXML private Button bidButton;
    @FXML private TextField autoBidField;
    @FXML private TextField autoBidIncrementField;
    @FXML private Button autoBidButton;
    @FXML private Label autoBidHint;
    @FXML private Button payButton;
    @FXML private Button cancelButton;
    @FXML private ListView<String> historyList;
    @FXML private LineChart<String, Number> priceChart;

    private final Consumer<AuctionEvent> listener = event -> Platform.runLater(() -> onEvent(event));
    private Auction auction;
    private Timeline clock;
    private UserInfo user;

    // AuctionListController gọi hàm này sau khi nạp màn hình
    public void init(Auction initial) {
        this.auction = initial;
        this.user = Session.getUser();
        boolean isBidder = user.role() == Role.BIDDER;
        Dialogs.setShown(bidField, isBidder);
        Dialogs.setShown(bidButton, isBidder);
        Dialogs.setShown(autoBidField, isBidder);
        Dialogs.setShown(autoBidIncrementField, isBidder);
        Dialogs.setShown(autoBidButton, isBidder);
        Dialogs.setShown(autoBidHint, isBidder);

        clock = new Timeline(new KeyFrame(Duration.seconds(1), e -> updateCountdown()));
        clock.setCycleCount(Animation.INDEFINITE);
        clock.play();

        ServerConnection.getInstance().addEventListener(listener);
        ViewNavigator.setOnLeave(() -> {
            ServerConnection.getInstance().removeEventListener(listener);
            clock.stop();
        });
        render();
    }

    @FXML
    private void handleBid() {
        long amount;
        try {
            amount = parseMoney(bidField.getText());
        } catch (NumberFormatException e) {
            messageLabel.setText("Giá đặt phải là một số nguyên");
            return;
        }
        int auctionId = auction.getId();
        Async.call(() -> AuctionApi.placeBid(auctionId, amount), response -> {
            if (response.success()) {
                Auction updated = response.dataAs(Auction.class);
                apply(updated);
                bidField.clear();
                messageLabel.setText("Đặt giá thành công!");
            } else {
                messageLabel.setText(response.message());
            }
        });
    }

    @FXML
    private void handleAutoBid() {
        long maxBid;
        long increment;
        try {
            maxBid = parseMoney(autoBidField.getText());
            increment = parseMoney(autoBidIncrementField.getText());
        } catch (NumberFormatException e) {
            messageLabel.setText("Giá tối đa và bước giá phải là số nguyên");
            return;
        }
        int auctionId = auction.getId();
        Async.call(() -> AuctionApi.configureAutoBid(auctionId, maxBid, increment), response -> {
            if (response.success()) {
                apply(response.dataAs(Auction.class));
                autoBidField.clear();
                autoBidIncrementField.clear();
                messageLabel.setText("Đã bật đấu giá tự động. Giá không vượt quá mức tối đa.");
            } else {
                messageLabel.setText(response.message());
            }
        });
    }

    // Đọc số tiền người dùng nhập, bỏ dấu chấm và dấu phẩy phân cách hàng nghìn
    private long parseMoney(String text) {
        return Long.parseLong(text.trim().replace(".", "").replace(",", ""));
    }

    @FXML
    private void handlePay() {
        Async.call(() -> AuctionApi.pay(auction.getId()), this::applyResult);
    }

    @FXML
    private void handleCancel() {
        if (Dialogs.confirm("Bạn chắc chắn muốn hủy phiên đấu giá này?")) {
            Async.call(() -> AuctionApi.cancelAuction(auction.getId()), this::applyResult);
        }
    }

    @FXML
    private void handleBack() {
        ViewNavigator.show("auction-list.fxml", "Danh sách phiên đấu giá");
    }

    private void applyResult(Response response) {
        if (response.success()) {
            Auction updated = response.dataAs(Auction.class);
            apply(updated);
            messageLabel.setText("");
        } else {
            messageLabel.setText(response.message());
        }
    }

    private void onEvent(AuctionEvent event) {
        if (event.auction().getId() != auction.getId()) {
            return;
        }
        if (event.type() == EventType.DELETED) {
            Dialogs.info("Phiên đấu giá này đã bị xóa.");
            handleBack();
            return;
        }
        boolean newer = event.auction().getVersion() > auction.getVersion();
        apply(event.auction());
        if (newer && event.type() == EventType.NEW_BID) {
            messageLabel.setText("Giá mới: " + Formats.money(event.auction().getCurrentPrice())
                    + " từ " + event.auction().getHighestBidderName());
        }
    }

    // Chỉ nhận dữ liệu mới hơn hoặc bằng dữ liệu đang hiển thị
    private void apply(Auction incoming) {
        if (incoming.getVersion() >= auction.getVersion()) {
            auction = incoming;
            render();
        }
    }

    private void render() {
        Item item = auction.getItem();
        nameLabel.setText(item.getName());
        statusLabel.setText(auction.getStatus().toString());
        typeLabel.setText(item.getType() + " - " + item.getExtraLabel() + ": " + item.getExtra());
        conditionLabel.setText("Tình trạng: " + item.getCondition());
        locationLabel.setText(item.getLocation().isBlank()
                ? "Địa điểm giao nhận: Chưa cập nhật" : "Giao nhận: " + item.getLocation());
        incrementLabel.setText("Bước giá tối thiểu: " + Formats.money(auction.getMinimumBidIncrement()));
        descriptionLabel.setText(item.getDescription().isEmpty() ? "(Không có mô tả)" : item.getDescription());
        renderProductImage(item.getImageData());
        sellerLabel.setText("Người bán: " + auction.getSellerName());
        priceLabel.setText(Formats.money(auction.getCurrentPrice()));

        boolean hasBidder = auction.getHighestBidderId() != Auction.NO_BIDDER;
        if (!hasBidder) {
            bidderLabel.setText("Chưa có ai đặt giá");
        } else {
            boolean me = auction.getHighestBidderId() == user.id();
            bidderLabel.setText("Dẫn đầu: " + auction.getHighestBidderName() + (me ? " (bạn)" : ""));
        }

        AuctionStatus status = auction.getStatus();
        boolean running = status == AuctionStatus.RUNNING || status == AuctionStatus.OPEN;
        bidButton.setDisable(status != AuctionStatus.RUNNING);
        autoBidButton.setDisable(status != AuctionStatus.RUNNING);
        bidField.setPromptText("Tối thiểu " + Formats.money(auction.getMinimumNextBid()));
        autoBidField.setPromptText("Giá tối đa (VND)");
        autoBidIncrementField.setPromptText(
                "Bước giá, tối thiểu " + Formats.money(auction.getMinimumBidIncrement()));
        boolean isWinner = hasBidder && auction.getHighestBidderId() == user.id();
        Dialogs.setShown(payButton, status == AuctionStatus.FINISHED && isWinner);
        boolean canCancel = auction.getSellerId() == user.id() || user.role() == Role.ADMIN;
        Dialogs.setShown(cancelButton, running && canCancel);

        renderHistory();
        updateCountdown();
    }

    private void renderProductImage(String imageData) {
        if (imageData == null || imageData.isBlank()) {
            productImageView.setImage(null);
            productImageView.setVisible(false);
            productImagePlaceholder.setVisible(true);
            return;
        }
        try {
            byte[] bytes = Base64.getDecoder().decode(imageData);
            Image image = new Image(new ByteArrayInputStream(bytes), 300, 170, true, true);
            if (image.isError()) {
                throw new IllegalArgumentException("Ảnh không hợp lệ");
            }
            productImageView.setImage(image);
            productImageView.setVisible(true);
            productImagePlaceholder.setVisible(false);
        } catch (IllegalArgumentException e) {
            productImageView.setImage(null);
            productImageView.setVisible(false);
            productImagePlaceholder.setVisible(true);
        }
    }

    private void renderHistory() {
        List<BidTransaction> bids = auction.getBids();
        historyList.getItems().clear();
        for (int i = bids.size() - 1; i >= 0; i--) {
            BidTransaction bid = bids.get(i);
            historyList.getItems().add(Formats.clock(bid.time()) + "  -  " + bid.bidderName()
                    + "  đặt  " + Formats.money(bid.amount()));
        }
        XYChart.Series<String, Number> series = new XYChart.Series<>();
        // Trục X là thời gian đặt giá, trục Y là giá
        series.getData().add(new XYChart.Data<String, Number>(
                Formats.clock(auction.getStartTime()), auction.getItem().getStartingPrice()));
        for (BidTransaction bid : bids) {
            series.getData().add(new XYChart.Data<String, Number>(Formats.clock(bid.time()), bid.amount()));
        }
        priceChart.getData().clear();
        priceChart.getData().add(series);
    }

    private void updateCountdown() {
        LocalDateTime now = LocalDateTime.now();
        switch (auction.getStatus()) {
            case OPEN -> timeLabel.setText("Bắt đầu sau " + Formats.countdown(
                    ChronoUnit.SECONDS.between(now, auction.getStartTime())));
            case RUNNING -> timeLabel.setText("Còn lại " + Formats.countdown(
                    ChronoUnit.SECONDS.between(now, auction.getEndTime())));
            case FINISHED -> timeLabel.setText(auction.hasWinner()
                    ? "Đã kết thúc - người thắng: " + auction.getHighestBidderName()
                    : "Đã kết thúc - không có người thắng");
            case PAID -> timeLabel.setText("Đã thanh toán - người thắng: " + auction.getHighestBidderName());
            case CANCELED -> timeLabel.setText("Phiên đã bị hủy");
        }
    }
}
