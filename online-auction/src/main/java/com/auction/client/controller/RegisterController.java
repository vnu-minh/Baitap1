package com.auction.client.controller;

import com.auction.client.AuctionApi;
import com.auction.client.util.Async;
import com.auction.model.Role;
import com.auction.protocol.RegisterForm;
import com.auction.protocol.Response;
import java.util.function.Consumer;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.stage.Stage;

/** Cửa sổ đăng ký: tên đăng nhập, mật khẩu, số điện thoại, email và vai trò. */
public class RegisterController {
    @FXML private TextField usernameField;
    @FXML private PasswordField passwordField;
    @FXML private PasswordField confirmField;
    @FXML private TextField phoneField;
    @FXML private TextField emailField;
    @FXML private ComboBox<Role> roleCombo;
    @FXML private Label messageLabel;

    private String host = "localhost";
    private Consumer<String> onRegistered = username -> { };

    @FXML
    private void initialize() {
        roleCombo.getItems().addAll(Role.BIDDER, Role.SELLER);
        roleCombo.getSelectionModel().selectFirst();
    }

    // Địa chỉ server lấy từ màn hình đăng nhập
    public void setHost(String host) {
        this.host = host;
    }

    // Đăng ký thành công thì trả tên đăng nhập về màn hình đăng nhập
    public void setOnRegistered(Consumer<String> callback) {
        this.onRegistered = callback;
    }

    @FXML
    private void handleRegister() {
        String username = usernameField.getText().trim();
        String password = passwordField.getText();
        String phone = phoneField.getText().trim();
        String email = emailField.getText().trim();
        if (username.isEmpty() || password.isEmpty() || phone.isEmpty() || email.isEmpty()) {
            messageLabel.setText("Vui lòng điền đầy đủ tất cả các ô");
            return;
        }
        if (!password.equals(confirmField.getText())) {
            messageLabel.setText("Mật khẩu nhập lại không khớp");
            return;
        }
        RegisterForm form = new RegisterForm(username, password, phone, email, roleCombo.getValue());
        messageLabel.setText("Đang đăng ký...");
        Async.call(() -> {
            Response connected = AuctionApi.connect(host);
            return connected.success() ? AuctionApi.register(form) : connected;
        }, response -> onResult(response, username));
    }

    @FXML
    private void handleCancel() {
        close();
    }

    private void onResult(Response response, String username) {
        if (response.success()) {
            onRegistered.accept(username);
            close();
        } else {
            messageLabel.setText(response.message());
        }
    }

    private void close() {
        ((Stage) usernameField.getScene().getWindow()).close();
    }
}
