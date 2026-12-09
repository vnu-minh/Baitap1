package com.auction.client.util;

import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;

/** Hộp thoại dùng chung. */
public final class Dialogs {

    private Dialogs() {
    }

    public static void error(String message) {
        show(Alert.AlertType.ERROR, message);
    }

    public static void info(String message) {
        show(Alert.AlertType.INFORMATION, message);
    }

    public static boolean confirm(String message) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, message, ButtonType.YES, ButtonType.NO);
        alert.setHeaderText(null);
        return alert.showAndWait().filter(button -> button == ButtonType.YES).isPresent();
    }

    // Ẩn hoặc hiện một control (ẩn thì không chiếm chỗ)
    public static void setShown(Node node, boolean shown) {
        node.setVisible(shown);
        node.setManaged(shown);
    }

    private static void show(Alert.AlertType type, String message) {
        Alert alert = new Alert(type, message, ButtonType.OK);
        alert.setHeaderText(null);
        alert.showAndWait();
    }
}
