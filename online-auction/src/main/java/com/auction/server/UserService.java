package com.auction.server;

import com.auction.exception.AuctionException;
import com.auction.exception.AuthenticationException;
import com.auction.model.Admin;
import com.auction.model.Bidder;
import com.auction.model.Role;
import com.auction.model.Seller;
import com.auction.model.User;
import com.auction.model.UserInfo;
import com.auction.security.PasswordHasher;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

/** Quản lý người dùng: đăng ký, đăng nhập, xem/xóa (Admin). */
public class UserService {
    private static final String DEFAULT_ADMIN = "admin";
    private static final String DEFAULT_ADMIN_PASSWORD = "admin123";
    private static final int MIN_PASSWORD_LENGTH = 6;
    private static final Pattern USERNAME_PATTERN = Pattern.compile("[A-Za-z0-9_.]{3,30}");
    private static final Pattern PHONE_PATTERN = Pattern.compile("(0|\\+84)[0-9]{9}");
    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+");

    private final Map<Integer, User> users = new ConcurrentHashMap<>();
    private final AtomicInteger nextId = new AtomicInteger(1);

    /** Đăng ký đầy đủ: bắt buộc số điện thoại và email hợp lệ. */
    public synchronized User register(String username, String password, String phone, String email, Role role)
            throws AuctionException {
        return create(username, password, phone, email, role, true);
    }

    /** Đăng ký không cần thông tin liên hệ (dùng cho tài khoản admin mặc định). */
    public synchronized User register(String username, String password, Role role) throws AuctionException {
        return create(username, password, "", "", role, false);
    }

    private User create(String username, String password, String phone, String email, Role role,
                        boolean requireContact) throws AuctionException {
        String name = username == null ? "" : username.trim();
        if (!USERNAME_PATTERN.matcher(name).matches()) {
            throw new AuctionException("Tên đăng nhập: 3-30 ký tự chữ, số, dấu chấm hoặc gạch dưới");
        }
        if (password == null || password.length() < MIN_PASSWORD_LENGTH) {
            throw new AuctionException("Mật khẩu phải có ít nhất " + MIN_PASSWORD_LENGTH + " ký tự");
        }
        String normalizedPhone = "";
        String normalizedEmail = "";
        if (requireContact) {
            normalizedPhone = normalizePhone(phone);
            normalizedEmail = normalizeEmail(email);
        }
        for (User existing : users.values()) {
            if (existing.getUsername().equalsIgnoreCase(name)) {
                throw new AuctionException("Tên đăng nhập đã tồn tại");
            }
            if (!normalizedEmail.isEmpty() && existing.getEmail().equalsIgnoreCase(normalizedEmail)) {
                throw new AuctionException("Email này đã được dùng cho một tài khoản khác");
            }
        }
        int id = nextId.getAndIncrement();
        String hash = PasswordHasher.hash(password);
        User user = switch (role) {
            case BIDDER -> new Bidder(id, name, hash, normalizedPhone, normalizedEmail);
            case SELLER -> new Seller(id, name, hash, normalizedPhone, normalizedEmail);
            case ADMIN -> new Admin(id, name, hash, normalizedPhone, normalizedEmail);
        };
        users.put(id, user);
        return user;
    }

    private String normalizePhone(String phone) throws AuctionException {
        String cleaned = phone == null ? "" : phone.replaceAll("[\\s.\\-]", "");
        if (!PHONE_PATTERN.matcher(cleaned).matches()) {
            throw new AuctionException("Số điện thoại không hợp lệ (0912345678 hoặc +84912345678)");
        }
        return cleaned;
    }

    private String normalizeEmail(String email) throws AuctionException {
        String cleaned = email == null ? "" : email.trim().toLowerCase();
        if (!EMAIL_PATTERN.matcher(cleaned).matches()) {
            throw new AuctionException("Email không hợp lệ (ví dụ: ten@gmail.com)");
        }
        return cleaned;
    }

    public User login(String username, String password) throws AuthenticationException {
        if (username != null && password != null) {
            for (User user : users.values()) {
                if (user.getUsername().equalsIgnoreCase(username.trim())
                        && user.checkPassword(password)) {
                    return user;
                }
            }
        }
        throw new AuthenticationException("Sai tên đăng nhập hoặc mật khẩu");
    }

    /** Trả về null nếu người dùng không còn tồn tại (ví dụ đã bị admin xóa). */
    public User findById(int id) {
        return users.get(id);
    }

    public List<UserInfo> listUsers(User actor) throws AuctionException {
        requireAdmin(actor);
        List<UserInfo> result = new ArrayList<>();
        for (User user : users.values()) {
            result.add(user.toInfo());
        }
        result.sort(Comparator.comparingInt(UserInfo::id));
        return result;
    }

    public void deleteUser(User actor, int targetId) throws AuctionException {
        requireAdmin(actor);
        User target = users.get(targetId);
        if (target == null) {
            throw new AuctionException("Không tìm thấy người dùng");
        }
        if (target.canAdmin()) {
            throw new AuctionException("Không thể xóa tài khoản quản trị viên");
        }
        users.remove(targetId);
    }

    /** Tạo tài khoản admin mặc định nếu hệ thống chưa có admin nào. */
    public void ensureDefaultAdmin() {
        boolean hasAdmin = users.values().stream().anyMatch(User::canAdmin);
        if (!hasAdmin) {
            try {
                register(DEFAULT_ADMIN, DEFAULT_ADMIN_PASSWORD, Role.ADMIN);
            } catch (AuctionException e) {
                throw new IllegalStateException("Không tạo được admin mặc định", e);
            }
        }
    }

    public List<User> allUsers() {
        return new ArrayList<>(users.values());
    }

    public void load(Collection<User> loaded) {
        int max = 0;
        for (User user : loaded) {
            users.put(user.getId(), user);
            max = Math.max(max, user.getId());
        }
        nextId.set(max + 1);
    }

    private void requireAdmin(User actor) throws AuctionException {
        if (actor == null || !actor.canAdmin()) {
            throw new AuctionException("Chỉ quản trị viên mới có quyền này");
        }
    }
}
