package com.auction.client.controller;

import com.auction.client.AuctionApi;
import com.auction.client.Session;
import com.auction.client.ViewNavigator;
import com.auction.client.util.Async;
import com.auction.model.UserInfo;
import com.auction.protocol.Response;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;

/** Màn hình đăng nhập. Bấm "Tạo tài khoản mới" sẽ mở cửa sổ đăng ký riêng. */
public class LoginController {
    private static final String OK_STYLE = "-fx-text-fill: #27ae60;";

    @FXML private TextField hostField;
    @FXML private TextField usernameField;
    @FXML private PasswordField passwordField;
    @FXML private Label messageLabel;

    @FXML
    private void initialize() {
        hostField.setText("localhost");
    }

    @FXML
    private void handleLogin() {
        String host = hostField.getText().trim();
        String username = usernameField.getText().trim();
        String password = passwordField.getText();
        showMessage("Đang kết nối...", true);
        Async.call(() -> {
            Response connected = AuctionApi.connect(host);
            return connected.success() ? AuctionApi.login(username, password) : connected;
        }, this::onLoginResult);
    }

    @FXML
    private void handleOpenRegister() {
        RegisterController dialog = ViewNavigator.showDialog("register.fxml", "Đăng ký tài khoản");
        dialog.setHost(hostField.getText().trim());
        dialog.setOnRegistered(username -> {
            usernameField.setText(username);
            passwordField.clear();
            showMessage("Đăng ký thành công! Hãy đăng nhập bằng tài khoản vừa tạo.", true);
        });
    }

    private void onLoginResult(Response response) {
        if (!response.success()) {
            showMessage(response.message(), false);
            return;
        }
        UserInfo user = response.dataAs(UserInfo.class);
        Session.setUser(user);
        ViewNavigator.show("auction-list.fxml", "Danh sách phiên đấu giá");
    }

    private void showMessage(String text, boolean ok) {
        messageLabel.setText(text);
        messageLabel.setStyle(ok ? OK_STYLE : "");
    }
}
