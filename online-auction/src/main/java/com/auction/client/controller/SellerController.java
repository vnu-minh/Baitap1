package com.auction.client.controller;

import com.auction.client.AuctionApi;
import com.auction.client.ServerConnection;
import com.auction.client.Session;
import com.auction.client.ViewNavigator;
import com.auction.client.model.AuctionTableModel;
import com.auction.client.util.Async;
import com.auction.client.util.Dialogs;
import com.auction.client.util.Formats;
import com.auction.factory.ItemFactory;
import com.auction.model.Auction;
import com.auction.model.ItemType;
import com.auction.model.Role;
import com.auction.model.UserInfo;
import com.auction.observer.AuctionEvent;
import com.auction.protocol.AuctionForm;
import com.auction.protocol.Response;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Base64;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.stage.FileChooser;

/** Quản lý sản phẩm đấu giá (CRUD) dành cho người bán; admin thấy và quản lý tất cả. */
public class SellerController {
    private static final int MAX_IMAGE_BYTES = ItemFactory.MAX_IMAGE_BYTES;
    private static final int MAX_DELAY_MINUTES = 365 * 24 * 60;
    private static final int MAX_DURATION_MINUTES = 30 * 24 * 60;

    @FXML private TableView<Auction> table;
    @FXML private TableColumn<Auction, String> idCol;
    @FXML private TableColumn<Auction, String> nameCol;
    @FXML private TableColumn<Auction, String> typeCol;
    @FXML private TableColumn<Auction, String> priceCol;
    @FXML private TableColumn<Auction, String> statusCol;
    @FXML private TableColumn<Auction, String> endCol;
    @FXML private TextField searchField;
    @FXML private ComboBox<ItemType> typeCombo;
    @FXML private ComboBox<String> conditionCombo;
    @FXML private TextField nameField;
    @FXML private TextArea descriptionArea;
    @FXML private TextField priceField;
    @FXML private TextField incrementField;
    @FXML private TextField extraField;
    @FXML private TextField locationField;
    @FXML private TextField delayField;
    @FXML private TextField durationField;
    @FXML private Label extraLabel;
    @FXML private Label messageLabel;
    @FXML private Label imagePlaceholder;
    @FXML private Label imageNameLabel;
    @FXML private ImageView imagePreview;

    private String imageData = "";
    private FilteredList<Auction> filteredRows;
    private final AuctionTableModel model = new AuctionTableModel(this::isMine);
    private final Consumer<AuctionEvent> listener = event -> Platform.runLater(() -> model.apply(event));

    @FXML
    private void initialize() {
        idCol.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getId())));
        nameCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getItem().getName()));
        typeCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getItem().getType().toString()));
        priceCol.setCellValueFactory(c -> new SimpleStringProperty(Formats.money(c.getValue().getCurrentPrice())));
        statusCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getStatus().toString()));
        endCol.setCellValueFactory(c -> new SimpleStringProperty(Formats.dateTime(c.getValue().getEndTime())));
        filteredRows = new FilteredList<>(model.getRows(), auction -> true);
        table.setItems(filteredRows);
        searchField.textProperty().addListener((obs, oldValue, newValue) -> applySearch());
        table.getSelectionModel().selectedItemProperty().addListener((obs, oldValue, selected) -> {
            if (selected != null) {
                fillForm(selected);
            }
        });

        typeCombo.getItems().addAll(ItemType.values());
        conditionCombo.getItems().addAll(
                "Mới 100%", "Như mới", "Đã qua sử dụng - tốt",
                "Đã qua sử dụng - có dấu hiệu hao mòn", "Đã qua sử dụng", "Cần sửa chữa");
        typeCombo.valueProperty().addListener((obs, oldValue, type) -> {
            if (type != null) {
                extraLabel.setText(type.getExtraLabel());
            }
        });
        typeCombo.getSelectionModel().selectFirst();
        conditionCombo.setValue("Đã qua sử dụng - tốt");
        delayField.setText("0");
        durationField.setText("60");
        incrementField.setText("10000");
        updateImagePreview();

        ServerConnection.getInstance().addEventListener(listener);
        ViewNavigator.setOnLeave(() -> ServerConnection.getInstance().removeEventListener(listener));
        Async.call(AuctionApi::listAuctions, response -> {
            if (response.success()) {
                List<Auction> auctions = response.dataList(Auction.class);
                model.setAll(auctions);
                applySearch();
            }
        });
    }

    private void applySearch() {
        String query = searchField.getText() == null ? ""
                : searchField.getText().trim().toLowerCase(java.util.Locale.ROOT);
        filteredRows.setPredicate(auction -> query.isEmpty()
                || auction.getItem().getName().toLowerCase(java.util.Locale.ROOT).contains(query)
                || auction.getItem().getType().toString().toLowerCase(java.util.Locale.ROOT).contains(query)
                || auction.getStatus().toString().toLowerCase(java.util.Locale.ROOT).contains(query));
    }

    private boolean isMine(Auction auction) {
        UserInfo user = Session.getUser();
        return user.role() == Role.ADMIN || auction.getSellerId() == user.id();
    }

    @FXML
    private void handleChooseImage() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Chọn ảnh sản phẩm");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(
                "Ảnh sản phẩm (PNG, JPG, GIF)", "*.png", "*.jpg", "*.jpeg", "*.gif"));
        java.io.File selected = chooser.showOpenDialog(imagePreview.getScene().getWindow());
        if (selected == null) {
            return;
        }
        try {
            long fileSize = Files.size(selected.toPath());
            if (fileSize <= 0 || fileSize > MAX_IMAGE_BYTES) {
                showMessage("Ảnh phải có dung lượng từ 1 byte đến 1 MB", false);
                return;
            }
            byte[] bytes = Files.readAllBytes(selected.toPath());
            Image image = new Image(new ByteArrayInputStream(bytes), 320, 180, true, true);
            if (image.isError()) {
                showMessage("Không thể đọc ảnh. Hãy chọn tệp PNG, JPG hoặc GIF hợp lệ", false);
                return;
            }
            imageData = Base64.getEncoder().encodeToString(bytes);
            updateImagePreview();
            imageNameLabel.setText(selected.getName() + " · " + formatBytes(fileSize));
            showMessage("Đã tải ảnh lên biểu mẫu. Ảnh sẽ được gửi khi lưu sản phẩm.", true);
        } catch (IOException e) {
            showMessage("Không thể đọc tệp ảnh: " + e.getMessage(), false);
        }
    }

    @FXML
    private void handleRemoveImage() {
        imageData = "";
        updateImagePreview();
        imageNameLabel.setText("Chưa chọn ảnh sản phẩm.");
        showMessage("Đã bỏ ảnh khỏi biểu mẫu", true);
    }

    @FXML
    private void handleCreate() {
        AuctionForm form = readForm();
        if (form != null) {
            Async.call(() -> AuctionApi.createAuction(form), response -> showResult(response,
                    "Đã tạo phiên đấu giá và lưu thông tin sản phẩm"));
        }
    }

    @FXML
    private void handleUpdate() {
        Auction selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            showMessage("Hãy chọn một phiên trong bảng để sửa", false);
            return;
        }
        AuctionForm form = readForm();
        if (form != null) {
            Async.call(() -> AuctionApi.updateAuction(selected.getId(), form),
                    response -> showResult(response, "Đã cập nhật thông tin sản phẩm"));
        }
    }

    @FXML
    private void handleDelete() {
        Auction selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            showMessage("Hãy chọn một phiên trong bảng để xóa", false);
            return;
        }
        if (Dialogs.confirm("Xóa phiên #" + selected.getId() + " (" + selected.getItem().getName() + ")?")) {
            Async.call(() -> AuctionApi.deleteAuction(selected.getId()),
                    response -> showResult(response, "Đã xóa phiên đấu giá"));
        }
    }

    @FXML
    private void handleCancel() {
        Auction selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            showMessage("Hãy chọn một phiên trong bảng để hủy", false);
            return;
        }
        if (Dialogs.confirm("Hủy phiên #" + selected.getId() + "?")) {
            Async.call(() -> AuctionApi.cancelAuction(selected.getId()),
                    response -> showResult(response, "Đã hủy phiên đấu giá"));
        }
    }

    @FXML
    private void handleBack() {
        ViewNavigator.show("auction-list.fxml", "Danh sách phiên đấu giá");
    }

    private void showResult(Response response, String successMessage) {
        showMessage(response.success() ? successMessage : response.message(), response.success());
    }

    private AuctionForm readForm() {
        try {
            long price = Long.parseLong(priceField.getText().trim().replace(",", "").replace(".", ""));
            long increment = Long.parseLong(incrementField.getText().trim().replace(",", "").replace(".", ""));
            int delayMinutes = Integer.parseInt(delayField.getText().trim());
            int durationMinutes = Integer.parseInt(durationField.getText().trim());
            if (nameField.getText() == null || nameField.getText().isBlank()) {
                showMessage("Tên sản phẩm không được để trống", false);
                return null;
            }
            if (price <= 0 || increment <= 0) {
                showMessage("Giá khởi điểm và bước giá phải lớn hơn 0", false);
                return null;
            }
            if (delayMinutes < 0 || delayMinutes > MAX_DELAY_MINUTES
                    || durationMinutes <= 0 || durationMinutes > MAX_DURATION_MINUTES) {
                showMessage("Thời gian bắt đầu tối đa 365 ngày; phiên tối đa 30 ngày", false);
                return null;
            }
            if (descriptionArea.getText().length() > 3000) {
                showMessage("Mô tả không được dài quá 3.000 ký tự", false);
                return null;
            }
            return new AuctionForm(typeCombo.getValue(), nameField.getText(), descriptionArea.getText(),
                    price, extraField.getText(), delayMinutes * 60, durationMinutes * 60,
                    conditionCombo.getValue(), locationField.getText(), imageData, increment);
        } catch (NumberFormatException e) {
            showMessage("Giá, bước giá và thời gian phải là số nguyên hợp lệ", false);
            return null;
        }
    }

    private void fillForm(Auction auction) {
        typeCombo.setValue(auction.getItem().getType());
        nameField.setText(auction.getItem().getName());
        descriptionArea.setText(auction.getItem().getDescription());
        priceField.setText(String.valueOf(auction.getItem().getStartingPrice()));
        extraField.setText(auction.getItem().getExtra());
        conditionCombo.setValue(auction.getItem().getCondition());
        locationField.setText(auction.getItem().getLocation());
        incrementField.setText(String.valueOf(auction.getMinimumBidIncrement()));
        LocalDateTime now = LocalDateTime.now();
        long delaySeconds = Math.max(0, Duration.between(now, auction.getStartTime()).getSeconds());
        long durationSeconds = Duration.between(auction.getStartTime(), auction.getEndTime()).getSeconds();
        delayField.setText(String.valueOf((delaySeconds + 59) / 60));
        durationField.setText(String.valueOf(Math.max(1, (durationSeconds + 59) / 60)));
        imageData = auction.getItem().getImageData();
        updateImagePreview();
        imageNameLabel.setText(imageData.isBlank() ? "Sản phẩm chưa có ảnh."
                : "Đã có ảnh · chọn ảnh khác để thay thế.");
        showMessage("Đang chỉnh sửa phiên #" + auction.getId(), true);
    }

    private void updateImagePreview() {
        if (imageData == null || imageData.isBlank()) {
            imagePreview.setImage(null);
            imagePreview.setVisible(false);
            imagePlaceholder.setText("Chưa có ảnh sản phẩm\nPNG, JPG hoặc GIF · tối đa 1 MB");
            imagePlaceholder.setVisible(true);
            return;
        }
        try {
            byte[] bytes = Base64.getDecoder().decode(imageData);
            Image image = new Image(new ByteArrayInputStream(bytes), 320, 180, true, true);
            if (image.isError()) {
                throw new IllegalArgumentException("Dữ liệu ảnh không hợp lệ");
            }
            imagePreview.setImage(image);
            imagePreview.setVisible(true);
            imagePlaceholder.setVisible(false);
        } catch (IllegalArgumentException e) {
            imagePreview.setImage(null);
            imagePreview.setVisible(false);
            imagePlaceholder.setVisible(true);
            imagePlaceholder.setText("Không thể hiển thị ảnh này. Hãy chọn ảnh khác.");
        }
    }

    private void showMessage(String message, boolean success) {
        messageLabel.setText(message);
        messageLabel.getStyleClass().removeAll("error", "success");
        messageLabel.getStyleClass().add(success ? "success" : "error");
    }

    private String formatBytes(long bytes) {
        return String.format("%.0f KB", bytes / 1024.0);
    }
}
