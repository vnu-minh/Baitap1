package com.auction.client.controller;

import com.auction.client.AuctionApi;
import com.auction.client.ServerConnection;
import com.auction.client.Session;
import com.auction.client.ViewNavigator;
import com.auction.client.model.AuctionTableModel;
import com.auction.client.util.Async;
import com.auction.client.util.Dialogs;
import com.auction.client.util.Formats;
import com.auction.model.Auction;
import com.auction.model.AuctionStatus;
import com.auction.model.Role;
import com.auction.model.UserInfo;
import com.auction.observer.AuctionEvent;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.fxml.FXML;
import javafx.collections.transformation.FilteredList;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;

/** Màn hình danh sách phiên đấu giá, cập nhật realtime theo sự kiện từ server. */
public class AuctionListController {
    @FXML private Label welcomeLabel;
    @FXML private Label messageLabel;
    @FXML private Label totalCountLabel;
    @FXML private Label activeCountLabel;
    @FXML private TextField searchField;
    @FXML private ComboBox<String> statusFilter;
    @FXML private Button manageButton;
    @FXML private Button usersButton;
    @FXML private TableView<Auction> table;
    @FXML private TableColumn<Auction, String> idCol;
    @FXML private TableColumn<Auction, String> nameCol;
    @FXML private TableColumn<Auction, String> typeCol;
    @FXML private TableColumn<Auction, String> priceCol;
    @FXML private TableColumn<Auction, String> statusCol;
    @FXML private TableColumn<Auction, String> endCol;

    private final AuctionTableModel model = new AuctionTableModel(auction -> true);
    private FilteredList<Auction> filteredRows;
    private final Consumer<AuctionEvent> listener = event -> Platform.runLater(() -> {
        model.apply(event);
        updateSummary();
    });

    @FXML
    private void initialize() {
        UserInfo user = Session.getUser();
        welcomeLabel.setText("Xin chào, " + user.username() + " (" + user.role() + ")");
        Dialogs.setShown(manageButton, user.role() != Role.BIDDER);
        Dialogs.setShown(usersButton, user.role() == Role.ADMIN);

        idCol.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getId())));
        nameCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getItem().getName()));
        typeCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getItem().getType().toString()));
        priceCol.setCellValueFactory(c -> new SimpleStringProperty(Formats.money(c.getValue().getCurrentPrice())));
        statusCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getStatus().toString()));
        endCol.setCellValueFactory(c -> new SimpleStringProperty(Formats.dateTime(c.getValue().getEndTime())));
        filteredRows = new FilteredList<>(model.getRows(), auction -> true);
        table.setItems(filteredRows);
        statusFilter.getItems().setAll("Tất cả trạng thái", "Chưa bắt đầu", "Đang diễn ra",
                "Đã kết thúc", "Đã thanh toán", "Đã hủy");
        statusFilter.getSelectionModel().selectFirst();
        searchField.textProperty().addListener((obs, oldValue, newValue) -> applyFilters());
        statusFilter.valueProperty().addListener((obs, oldValue, newValue) -> applyFilters());
        table.setOnMouseClicked(event -> {
            if (event.getClickCount() == 2) {
                handleOpen();
            }
        });

        ServerConnection.getInstance().addEventListener(listener);
        ViewNavigator.setOnLeave(() -> ServerConnection.getInstance().removeEventListener(listener));
        handleRefresh();
    }

    @FXML
    private void handleRefresh() {
        Async.call(AuctionApi::listAuctions, response -> {
            if (response.success()) {
                List<Auction> auctions = response.dataList(Auction.class);
                model.setAll(auctions);
                applyFilters();
                updateSummary();
                messageLabel.setText("");
            } else {
                messageLabel.setText(response.message());
            }
        });
    }

    private void applyFilters() {
        String query = searchField.getText() == null ? ""
                : searchField.getText().trim().toLowerCase(Locale.ROOT);
        String selectedStatus = statusFilter.getValue();
        filteredRows.setPredicate(auction -> {
            boolean matchesQuery = query.isEmpty()
                    || auction.getItem().getName().toLowerCase(Locale.ROOT).contains(query)
                    || auction.getItem().getDescription().toLowerCase(Locale.ROOT).contains(query)
                    || auction.getItem().getExtra().toLowerCase(Locale.ROOT).contains(query)
                    || auction.getSellerName().toLowerCase(Locale.ROOT).contains(query);
            boolean matchesStatus = selectedStatus == null || selectedStatus.equals("Tất cả trạng thái")
                    || selectedStatus.equals(auction.getStatus().toString());
            return matchesQuery && matchesStatus;
        });
    }

    private void updateSummary() {
        int total = model.getRows().size();
        long active = model.getRows().stream()
                .filter(auction -> auction.getStatus() == AuctionStatus.RUNNING).count();
        totalCountLabel.setText(total + " phiên đấu giá");
        activeCountLabel.setText(active + " đang diễn ra");
    }

    @FXML
    private void handleOpen() {
        Auction selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            messageLabel.setText("Hãy chọn một phiên đấu giá trong bảng");
            return;
        }
        int auctionId = selected.getId();
        Async.call(() -> AuctionApi.getAuction(auctionId), response -> {
            if (response.success()) {
                AuctionRoomController room = ViewNavigator.show("auction-room.fxml", "Phòng đấu giá");
                room.init(response.dataAs(Auction.class));
            } else {
                messageLabel.setText(response.message());
            }
        });
    }

    @FXML
    private void handleManage() {
        ViewNavigator.show("seller.fxml", "Quản lý sản phẩm");
    }

    @FXML
    private void handleUsers() {
        ViewNavigator.show("admin.fxml", "Quản lý người dùng");
    }

    @FXML
    private void handleLogout() {
        ServerConnection.getInstance().close();
        Session.clear();
        ViewNavigator.show("login.fxml", "Đấu giá trực tuyến - Đăng nhập");
    }
}
