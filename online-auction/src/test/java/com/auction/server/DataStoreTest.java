package com.auction.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.auction.exception.AuctionException;
import com.auction.model.Auction;
import com.auction.model.Bidder;
import com.auction.model.ItemType;
import com.auction.model.Role;
import com.auction.model.Seller;
import com.auction.protocol.AuctionForm;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DataStoreTest {

    @Test
    void loadFromNewDatabaseReturnsEmptyData(@TempDir Path dir) throws Exception {
        AppData data = new SqliteDataStore(dir.resolve("auction.db")).load();
        assertTrue(data.users().isEmpty());
        assertTrue(data.auctions().isEmpty());
    }

    @Test
    void saveThenLoadRestoresUsersAndAuctions(@TempDir Path dir)
            throws IOException, ClassNotFoundException, AuctionException {
        UserService users = new UserService();
        users.register("alice", "secret", Role.BIDDER);
        Seller seller = new Seller(10, "sam", "h");
        AuctionManager manager = new AuctionManager();
        LocalDateTime now = LocalDateTime.now().plusDays(1);
        Auction created = manager.createAuction(seller,
                new AuctionForm(ItemType.ART, "Tranh", "đẹp", 500, "Van Gogh", 0, 600), now);
        manager.placeBid(new Bidder(11, "bob", "h"), created.getId(), 900, now.plusSeconds(1));

        SqliteDataStore store = new SqliteDataStore(dir.resolve("sub").resolve("auction.db"));
        store.save(new AppData(users.allUsers(), manager.snapshotForPersistence()));
        AppData loaded = store.load();

        assertEquals(1, loaded.users().size());
        assertEquals("alice", loaded.users().get(0).getUsername());
        List<Auction> auctions = loaded.auctions();
        assertEquals(1, auctions.size());
        assertEquals("Tranh", auctions.get(0).getItem().getName());
        assertEquals("Van Gogh", auctions.get(0).getItem().getExtra());
        assertEquals(900, auctions.get(0).getCurrentPrice());
        assertEquals(1, auctions.get(0).getBids().size());
    }
}
