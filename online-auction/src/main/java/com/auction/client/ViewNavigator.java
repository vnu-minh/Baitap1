package com.auction.client;

import java.io.IOException;
import java.io.UncheckedIOException;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Modality;
import javafx.stage.Stage;

/** Chuyển màn hình bằng cách nạp file FXML. */
public final class ViewNavigator {
    private static final double WIDTH = 1180;
    private static final double HEIGHT = 760;
    private static final double DIALOG_WIDTH = 520;
    private static final double DIALOG_HEIGHT = 750;

    private static Stage stage;
    private static Runnable onLeave;

    private ViewNavigator() {
    }

    public static void init(Stage primaryStage) {
        stage = primaryStage;
    }

    // Màn hình hiện tại đăng ký việc cần dọn khi rời đi (gỡ listener, dừng timer)
    public static void setOnLeave(Runnable action) {
        onLeave = action;
    }

    public static <T> T show(String fxmlFile, String title) {
        if (onLeave != null) {
            Runnable action = onLeave;
            onLeave = null;
            action.run();
        }
        try {
            FXMLLoader loader = new FXMLLoader(ViewNavigator.class.getResource("/fxml/" + fxmlFile));
            Parent root = loader.load();
            Scene scene = new Scene(root, WIDTH, HEIGHT);
            scene.getStylesheets().add(ViewNavigator.class.getResource("/css/style.css").toExternalForm());
            stage.setScene(scene);
            stage.setTitle(title);
            stage.show();
            return loader.getController();
        } catch (IOException e) {
            throw new UncheckedIOException("Không nạp được màn hình " + fxmlFile, e);
        }
    }

    // Mở cửa sổ phụ, cửa sổ chính bị khóa cho tới khi đóng
    public static <T> T showDialog(String fxmlFile, String title) {
        try {
            FXMLLoader loader = new FXMLLoader(ViewNavigator.class.getResource("/fxml/" + fxmlFile));
            Parent root = loader.load();
            Scene scene = new Scene(root, DIALOG_WIDTH, DIALOG_HEIGHT);
            scene.getStylesheets().add(ViewNavigator.class.getResource("/css/style.css").toExternalForm());
            Stage dialog = new Stage();
            dialog.initOwner(stage);
            dialog.initModality(Modality.WINDOW_MODAL);
            dialog.setScene(scene);
            dialog.setResizable(false);
            dialog.setTitle(title);
            dialog.show();
            return loader.getController();
        } catch (IOException e) {
            throw new UncheckedIOException("Không nạp được cửa sổ " + fxmlFile, e);
        }
    }
}
