# Hệ thống đấu giá trực tuyến

Bài tập lớn môn Lập trình nâng cao. Chương trình được xây dựng bằng Java, JavaFX và Maven theo mô hình Client-Server.

## 1. Chức năng

- Đăng ký, đăng nhập và phân quyền Bidder, Seller, Admin.
- Seller thêm, sửa, xóa sản phẩm và phiên đấu giá.
- Bidder xem danh sách, xem chi tiết và đặt giá trong phiên đang diễn ra.
- Server kiểm tra giá hợp lệ, xác định người dẫn đầu và tự động kết thúc phiên.
- Admin xem và xóa tài khoản người dùng.
- Các lỗi dữ liệu, quyền truy cập, kết nối và thao tác đấu giá được xử lý bằng thông báo phù hợp.

Các chức năng mở rộng gồm Auto-Bidding, xử lý nhiều lượt đặt giá đồng thời, Anti-sniping và biểu đồ giá cập nhật theo sự kiện.

## 2. Công nghệ sử dụng

- Java 17
- JavaFX + FXML
- Maven
- Socket với dữ liệu JSON
- SQLite, chỉ phía Server truy cập
- JUnit 5
- Checkstyle (một số quy tắc đặt tên, import và cấu trúc theo Java Style Guide) và GitHub Actions

## 3. Chạy chương trình

Cài JDK 17 trở lên và Maven 3.9 trở lên. Máy chạy Client cần có môi trường đồ họa hỗ trợ JavaFX.

Mở terminal thứ nhất tại thư mục dự án và chạy Server:

```bash
mvn compile exec:java
```

Mở terminal khác để chạy Client:

```bash
mvn javafx:run
```

Có thể dùng `run-server.bat` / `run-client.bat` trên Windows hoặc hai file `.sh` trên Linux/macOS.

Server mặc định chạy ở cổng `9999`. Dữ liệu được lưu trong `data/auction.db` và tự tạo khi khởi động lần đầu.

Tài khoản quản trị mặc định:

- Tên đăng nhập: `admin`
- Mật khẩu: `admin123`

Tài khoản này chỉ dùng cho lần chạy thử ban đầu. Không dùng mật khẩu mặc định khi triển khai ngoài môi trường học tập.

## 4. Cách dùng nhanh

1. Khởi động Server.
2. Mở Client, đăng ký tài khoản Seller và đăng nhập.
3. Vào Quản lý sản phẩm, nhập thông tin sản phẩm, giá khởi điểm, bước giá, thời gian bắt đầu và thời lượng phiên.
4. Mở thêm một hoặc hai Client, đăng ký tài khoản Bidder và đăng nhập.
5. Chọn phiên đấu giá để xem chi tiết và đặt giá.
6. Có thể bật Auto-Bidding để đặt mức tối đa và bước giá. Khi có giá mới, các Client đang kết nối nhận sự kiện từ Server.
7. Khi hết thời gian, Server kết thúc phiên và người thắng có thể xác nhận thanh toán để chuyển trạng thái sang PAID.

## 5. Cấu trúc chính

```text
src/main/java/com/auction/
├── model/        Entity, User, Bidder, Seller, Admin, Item, Auction, BidTransaction
├── factory/      ItemFactory
├── observer/     BidListener, AuctionEvent, EventType
├── exception/    Các ngoại lệ nghiệp vụ
├── protocol/     Request, Response, Command, JSON protocol
├── security/     PasswordHasher
├── server/       ClientHandler, AuctionServer, AuctionManager, UserService, DAO
└── client/       Kết nối Server, API và các Controller

src/main/resources/
├── fxml/         Các màn hình JavaFX
└── css/          Giao diện

src/test/java/    Unit test và kiểm thử tích hợp Socket
.github/workflows/ci.yml
```

## 6. Thiết kế

**Client:** View được viết bằng FXML, Controller xử lý sự kiện và gọi `AuctionApi`. Các thao tác mạng chạy ở luồng nền để không làm treo giao diện.

**Server:** `ClientHandler` tiếp nhận yêu cầu, `UserService` và `AuctionManager` xử lý nghiệp vụ, `AppDataDao` định nghĩa thao tác dữ liệu và `SqliteDataStore` lưu dữ liệu vào SQLite. Client không kết nối trực tiếp tới cơ sở dữ liệu.

**Giao tiếp:** Mỗi thông điệp Socket là một dòng JSON. Server trả Response cho yêu cầu và chủ động gửi AuctionEvent đến các Client đang kết nối.

**Đồng thời:** Các thao tác đọc/ghi trạng thái của một Auction được đồng bộ bằng `synchronized`. Mỗi lần thay đổi có version để Client bỏ qua dữ liệu cũ nếu sự kiện đến không đúng thứ tự.

**Lưu trữ:** Server sử dụng SQLite thông qua `AppDataDao`; các bảng lưu thông tin chính của người dùng, phiên đấu giá và dữ liệu đối tượng để khôi phục trạng thái khi khởi động lại.

## 7. OOP và Design Pattern

- Encapsulation: thuộc tính dữ liệu được đóng gói trong các lớp Model.
- Inheritance: `User` được kế thừa bởi `Bidder`, `Seller`, `Admin`; `Item` được kế thừa bởi `Electronics`, `Art`, `Vehicle`.
- Polymorphism: các lớp con cung cấp hành vi riêng như `getRole()`, `getType()` và `printInfo()`.
- Abstraction: sử dụng các lớp trừu tượng và interface cho những hành vi chung.
- Singleton: `AuctionManager` quản lý các phiên đấu giá.
- Factory Method: `ItemFactory` tạo sản phẩm theo loại.
- Observer: `AuctionManager` gửi sự kiện khi phiên đấu giá thay đổi.

## 8. Kiểm thử và Git

Chạy toàn bộ kiểm thử:

```bash
mvn test
```

Kiểm tra cấu hình build, Checkstyle và tạo báo cáo JaCoCo:

```bash
mvn verify
```

Báo cáo JaCoCo nằm tại `target/site/jacoco/index.html`.

GitHub Actions chạy `mvn verify` khi có push hoặc pull request lên nhánh `main` / `dev`.

Nhóm cần tự tạo repository GitHub, phân công công việc và commit thường xuyên theo tiến độ thực tế. Không nên gom toàn bộ mã nguồn vào một commit cuối cùng.

## 9. Lưu ý khi demo

- Khởi động Server trước khi mở Client.
- Dùng ít nhất hai tài khoản Bidder để kiểm tra đặt giá và cập nhật realtime.
- Thử đặt giá thấp hơn giá hiện tại và thử để Seller đặt giá để kiểm tra xử lý ngoại lệ.
- Thử hai Client đặt giá gần như cùng lúc để kiểm tra concurrency.
- Tạo phiên có thời lượng ngắn để kiểm tra tự động kết thúc.
- Thử một lượt đặt giá trong 30 giây cuối để kiểm tra Anti-sniping.
- Tắt Server đúng cách để dữ liệu được lưu trước khi mở lại.
