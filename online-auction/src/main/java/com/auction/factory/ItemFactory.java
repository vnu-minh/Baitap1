package com.auction.factory;

import com.auction.exception.AuctionException;
import com.auction.model.Art;
import com.auction.model.Auction;
import com.auction.model.Electronics;
import com.auction.model.Item;
import com.auction.model.ItemType;
import com.auction.model.Vehicle;
import java.util.Base64;

/** Factory: tạo đúng loại Item (Electronics, Art, Vehicle) theo ItemType và kiểm tra dữ liệu nhập. */
public final class ItemFactory {
    public static final int MAX_IMAGE_BYTES = 1_000_000;

    private ItemFactory() {
    }

    public static Item create(ItemType type, int id, String name, String description,
                              long startingPrice, String extra) throws AuctionException {
        return create(type, id, name, description, startingPrice, extra,
                "Đã qua sử dụng", "", "");
    }

    public static Item create(ItemType type, int id, String name, String description,
                              long startingPrice, String extra, String condition,
                              String location, String imageData) throws AuctionException {
        if (type == null) {
            throw new AuctionException("Chưa chọn loại sản phẩm");
        }
        if (name == null || name.isBlank()) {
            throw new AuctionException("Tên sản phẩm không được để trống");
        }
        if (startingPrice <= 0 || startingPrice > Auction.MAX_PRICE) {
            throw new AuctionException("Giá khởi điểm phải lớn hơn 0 và không quá " + Auction.MAX_PRICE);
        }
        if (condition == null || condition.isBlank()) {
            throw new AuctionException("Vui lòng chọn tình trạng sản phẩm");
        }
        String itemName = name.trim();
        String desc = description == null ? "" : description.trim();
        String detail = extra == null ? "" : extra.trim();
        String itemCondition = condition.trim();
        String itemLocation = location == null ? "" : location.trim();
        if (itemName.length() > 120 || desc.length() > 3000 || detail.length() > 120
                || itemCondition.length() > 80 || itemLocation.length() > 150) {
            throw new AuctionException("Thông tin sản phẩm vượt quá độ dài cho phép");
        }
        String itemImage = imageData == null ? "" : imageData.trim();
        validateImage(itemImage);
        return switch (type) {
            case ELECTRONICS -> new Electronics(id, itemName, desc, startingPrice, detail,
                    itemCondition, itemLocation, itemImage);
            case ART -> new Art(id, itemName, desc, startingPrice, detail,
                    itemCondition, itemLocation, itemImage);
            case VEHICLE -> new Vehicle(id, itemName, desc, startingPrice, detail,
                    itemCondition, itemLocation, itemImage);
        };
    }

    // Ảnh phải là Base64 hợp lệ và không quá 1 MB
    private static void validateImage(String imageData) throws AuctionException {
        if (imageData.isEmpty()) {
            return;
        }
        try {
            byte[] bytes = Base64.getDecoder().decode(imageData);
            if (bytes.length > MAX_IMAGE_BYTES) {
                throw new AuctionException("Ảnh sản phẩm phải có dung lượng tối đa 1 MB");
            }
        } catch (IllegalArgumentException e) {
            throw new AuctionException("Dữ liệu ảnh không hợp lệ");
        }
    }
}
