package com.auction.factory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.auction.exception.AuctionException;
import com.auction.model.Art;
import com.auction.model.Electronics;
import com.auction.model.Item;
import com.auction.model.ItemType;
import com.auction.model.Vehicle;
import org.junit.jupiter.api.Test;

class ItemFactoryTest {

    @Test
    void createsCorrectSubclassForEachType() throws AuctionException {
        Item phone = ItemFactory.create(ItemType.ELECTRONICS, 1, "Phone", "d", 100, "Apple");
        Item art = ItemFactory.create(ItemType.ART, 2, "Mona", "d", 200, "Leonardo");
        Item car = ItemFactory.create(ItemType.VEHICLE, 3, "Car", "d", 300, "30A-12345");
        assertTrue(phone instanceof Electronics);
        assertTrue(art instanceof Art);
        assertTrue(car instanceof Vehicle);
        assertEquals("Apple", phone.getExtra());
        assertEquals("Thương hiệu", phone.getExtraLabel());
        assertEquals("Nghệ sĩ", art.getExtraLabel());
        assertEquals("Biển số", car.getExtraLabel());
    }

    @Test
    void printInfoShowsDetailOfEachItemType() throws AuctionException {
        Item phone = ItemFactory.create(ItemType.ELECTRONICS, 1, "iPhone", "", 100, "Apple");
        Item car = ItemFactory.create(ItemType.VEHICLE, 2, "Xe", "", 100, "30A-12345");
        assertTrue(phone.printInfo().contains("Thương hiệu: Apple"));
        assertTrue(car.printInfo().contains("Biển số: 30A-12345"));
    }

    @Test
    void trimsAndDefaultsOptionalFields() throws AuctionException {
        Item item = ItemFactory.create(ItemType.ART, 1, "  Tranh  ", null, 50, null);
        assertEquals("Tranh", item.getName());
        assertEquals("", item.getDescription());
        assertEquals("", item.getExtra());
    }

    @Test
    void storesSellerProvidedProductDetails() throws AuctionException {
        Item item = ItemFactory.create(ItemType.ELECTRONICS, 7, "  Laptop  ", "Mô tả", 5000,
                "Lenovo", "Như mới", "Cầu Giấy, Hà Nội", "");
        assertEquals("Như mới", item.getCondition());
        assertEquals("Cầu Giấy, Hà Nội", item.getLocation());
        assertEquals("", item.getImageData());
    }

    @Test
    void rejectsMissingCondition() {
        assertThrows(AuctionException.class, () -> ItemFactory.create(ItemType.ART, 1, "Tranh", "",
                100, "", "", "Hà Nội", ""));
    }

    @Test
    void rejectsInvalidInput() {
        assertThrows(AuctionException.class, () -> ItemFactory.create(null, 1, "A", "", 10, ""));
        assertThrows(AuctionException.class, () -> ItemFactory.create(ItemType.ART, 1, "  ", "", 10, ""));
        assertThrows(AuctionException.class, () -> ItemFactory.create(ItemType.ART, 1, "A", "", 0, ""));
        assertThrows(AuctionException.class, () -> ItemFactory.create(ItemType.ART, 1, "A", "", -5, ""));
    }
}
