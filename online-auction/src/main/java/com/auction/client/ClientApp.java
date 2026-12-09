package com.auction.client;

import javafx.application.Application;
import javafx.stage.Stage;

/** Điểm khởi chạy client JavaFX: mvn javafx:run. */
public class ClientApp extends Application {

    @Override
    public void start(Stage stage) {
        ViewNavigator.init(stage);
        ViewNavigator.show("login.fxml", "Đấu giá trực tuyến - Đăng nhập");
    }

    @Override
    public void stop() {
        ServerConnection.getInstance().close();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
