package com.auction.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.auction.exception.AuctionException;
import com.auction.exception.AuthenticationException;
import com.auction.model.Role;
import com.auction.model.User;
import com.auction.security.PasswordHasher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class UserServiceTest {
    private UserService service;

    @BeforeEach
    void setUp() {
        service = new UserService();
    }

    @Test
    void registerAndLoginSucceed() throws AuctionException {
        User registered = service.register("alice", "secret", Role.BIDDER);
        User loggedIn = service.login("ALICE", "secret");
        assertEquals(registered.getId(), loggedIn.getId());
        assertTrue(loggedIn.canBid());
    }

    @Test
    void rolesGetDifferentPermissions() throws AuctionException {
        User seller = service.register("sam", "secret", Role.SELLER);
        User admin = service.register("root", "secret", Role.ADMIN);
        assertTrue(seller.canSell());
        assertTrue(admin.canAdmin());
        assertEquals(Role.SELLER, seller.getRole());
    }

    @Test
    void duplicateOrInvalidRegistrationIsRejected() throws AuctionException {
        service.register("alice", "secret", Role.BIDDER);
        assertThrows(AuctionException.class, () -> service.register("Alice", "other", Role.SELLER));
        assertThrows(AuctionException.class, () -> service.register("ab", "secret", Role.BIDDER));
        assertThrows(AuctionException.class, () -> service.register("bobby", "123", Role.BIDDER));
    }

    @Test
    void wrongCredentialsAreRejected() throws AuctionException {
        service.register("alice", "secret", Role.BIDDER);
        assertThrows(AuthenticationException.class, () -> service.login("alice", "wrong"));
        assertThrows(AuthenticationException.class, () -> service.login("nobody", "secret"));
        assertThrows(AuthenticationException.class, () -> service.login(null, null));
    }

    @Test
    void passwordIsHashedWithRandomSalt() throws AuctionException {
        String h1 = PasswordHasher.hash("secret");
        assertNotEquals("secret", h1);
        assertNotEquals(h1, PasswordHasher.hash("secret"));
        assertTrue(PasswordHasher.verify(h1, "secret"));
        assertFalse(PasswordHasher.verify(h1, "wrong"));

        User registered = service.register("alice", "secret", Role.BIDDER);
        assertTrue(registered.checkPassword("secret"));
        assertFalse(registered.checkPassword("incorrect"));
    }

    @Test
    void onlyAdminCanListAndDeleteUsers() throws AuctionException {
        User bidder = service.register("alice", "secret", Role.BIDDER);
        User admin = service.register("root", "secret", Role.ADMIN);
        assertThrows(AuctionException.class, () -> service.listUsers(bidder));
        assertEquals(2, service.listUsers(admin).size());
        assertThrows(AuctionException.class, () -> service.deleteUser(bidder, admin.getId()));
        assertThrows(AuctionException.class, () -> service.deleteUser(admin, admin.getId()));
        assertThrows(AuctionException.class, () -> service.deleteUser(admin, 999));
        service.deleteUser(admin, bidder.getId());
        assertEquals(1, service.listUsers(admin).size());
    }

    @Test
    void defaultAdminIsCreatedOnlyOnce() throws AuctionException {
        service.ensureDefaultAdmin();
        service.ensureDefaultAdmin();
        User admin = service.login("admin", "admin123");
        assertEquals(1, service.listUsers(admin).size());
    }

    @Test
    void loadRestoresUsersAndNextId() throws AuctionException {
        User alice = service.register("alice", "secret", Role.BIDDER);
        UserService other = new UserService();
        other.load(service.allUsers());
        assertEquals(alice.getId(), other.login("alice", "secret").getId());
        User next = other.register("bobby", "secret", Role.SELLER);
        assertTrue(next.getId() > alice.getId());
    }

    @Test
    void registrationStoresAndNormalizesContactInformation() throws AuctionException {
        User user = service.register("alice", "secret1", "0912 345.678", "Alice@Gmail.COM", Role.BIDDER);
        assertEquals("0912345678", user.getPhone());
        assertEquals("alice@gmail.com", user.getEmail());
        assertEquals("0912345678", user.toInfo().phone());
        assertEquals("alice@gmail.com", user.toInfo().email());
        User international = service.register("bob.nguyen", "secret1", "+84912345679", "bob@mail.vn", Role.SELLER);
        assertEquals("+84912345679", international.getPhone());
    }

    @Test
    void invalidPhoneEmailUsernameOrShortPasswordAreRejected() {
        assertThrows(AuctionException.class,
                () -> service.register("carol", "secret1", "12345", "carol@gmail.com", Role.BIDDER));
        assertThrows(AuctionException.class,
                () -> service.register("carol", "secret1", "", "carol@gmail.com", Role.BIDDER));
        assertThrows(AuctionException.class,
                () -> service.register("carol", "secret1", "0912345678", "khong-phai-email", Role.BIDDER));
        assertThrows(AuctionException.class,
                () -> service.register("carol", "secret1", "0912345678", null, Role.BIDDER));
        assertThrows(AuctionException.class,
                () -> service.register("ca rol!", "secret1", "0912345678", "carol@gmail.com", Role.BIDDER));
        assertThrows(AuctionException.class,
                () -> service.register("carol", "12345", "0912345678", "carol@gmail.com", Role.BIDDER));
    }

    @Test
    void duplicateEmailIsRejectedIgnoringCase() throws AuctionException {
        service.register("alice", "secret1", "0912345678", "shared@gmail.com", Role.BIDDER);
        assertThrows(AuctionException.class,
                () -> service.register("alice2", "secret1", "0912345679", "SHARED@gmail.com", Role.BIDDER));
        assertThrows(AuctionException.class,
                () -> service.register("ALICE", "secret1", "0912345679", "other@gmail.com", Role.BIDDER));
    }

    @Test
    void accountsRegisteredWithContactCanLogin() throws AuctionException {
        service.register("alice", "secret1", "0912345678", "alice@gmail.com", Role.BIDDER);
        assertEquals("alice@gmail.com", service.login("alice", "secret1").getEmail());
    }
}
