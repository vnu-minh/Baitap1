package com.auction.client.controller;

import com.auction.client.AuctionApi;
import com.auction.client.ViewNavigator;
import com.auction.client.util.Async;
import com.auction.client.util.Dialogs;
import com.auction.model.UserInfo;
import java.util.List;
import java.util.Locale;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;

/** Màn hình quản trị: xem và xóa người dùng. */
public class AdminController {
    @FXML private TableView<UserInfo> table;
    @FXML private TableColumn<UserInfo, String> idCol;
    @FXML private TableColumn<UserInfo, String> usernameCol;
    @FXML private TableColumn<UserInfo, String> roleCol;
    @FXML private TableColumn<UserInfo, String> phoneCol;
    @FXML private TableColumn<UserInfo, String> emailCol;
    @FXML private Label messageLabel;
    @FXML private TextField searchField;

    private final ObservableList<UserInfo> users = FXCollections.observableArrayList();
    private FilteredList<UserInfo> filteredUsers;

    @FXML
    private void initialize() {
        idCol.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().id())));
        usernameCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().username()));
        roleCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().role().toString()));
        phoneCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().phone()));
        emailCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().email()));
        filteredUsers = new FilteredList<>(users, user -> true);
        table.setItems(filteredUsers);
        searchField.textProperty().addListener((obs, oldValue, newValue) -> applySearch());
        handleRefresh();
    }

    @FXML
    private void handleRefresh() {
        Async.call(AuctionApi::listUsers, response -> {
            if (response.success()) {
                List<UserInfo> loadedUsers = response.dataList(UserInfo.class);
                users.setAll(loadedUsers);
                applySearch();
                messageLabel.setText("");
            } else {
                messageLabel.setText(response.message());
            }
        });
    }

    private void applySearch() {
        String query = searchField.getText() == null ? ""
                : searchField.getText().trim().toLowerCase(Locale.ROOT);
        filteredUsers.setPredicate(user -> query.isEmpty()
                || String.valueOf(user.id()).contains(query)
                || user.username().toLowerCase(Locale.ROOT).contains(query)
                || user.phone().toLowerCase(Locale.ROOT).contains(query)
                || user.email().toLowerCase(Locale.ROOT).contains(query)
                || user.role().toString().toLowerCase(Locale.ROOT).contains(query));
    }

    @FXML
    private void handleDelete() {
        UserInfo selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            messageLabel.setText("Hãy chọn một người dùng để xóa");
            return;
        }
        if (Dialogs.confirm("Xóa người dùng " + selected.username() + "?")) {
            Async.call(() -> AuctionApi.deleteUser(selected.id()), response -> {
                messageLabel.setText(response.success() ? "Đã xóa người dùng" : response.message());
                handleRefresh();
            });
        }
    }

    @FXML
    private void handleBack() {
        ViewNavigator.show("auction-list.fxml", "Danh sách phiên đấu giá");
    }
}
