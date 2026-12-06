# Tài Liệu Bổ Sung Thiết Kế Hệ Thống — UTECommerce (Multi-Vendor Marketplace)

> **Mục đích:** Tài liệu này bổ sung và mở rộng cho `UTECommerce_Project_Design.docx` (bản 1.0) nhằm đáp ứng **100% yêu cầu đồ án cuối kỳ môn Lập trình Web** và tài liệu khảo sát `docs/KhaoSat_PhanTichHeThong.docx`.
> **Trạng thái hiện tại:** Nhánh `develop` đã có sẵn khung Spring Boot MVC + Thymeleaf + Bootstrap 5 + Cloudinary + WebSocket STOMP + trọn bộ module **M4 Phase 1** (Reviews, Returns, Notification STOMP, Admin Dashboard). Tài liệu này là **bản chốt chung** để cả 4 thành viên cùng nâng cấp lên mô hình **Sàn TMĐT nhiều cửa hàng (Multi-Vendor Marketplace)** và hoàn thiện đầy đủ nghiệp vụ.

---

## 1. Kiến trúc & Công nghệ giữ nguyên (Không đập đi làm lại)

- **Backend:** Java 17+, Spring Boot MVC, Spring Security (BCrypt, CSRF, Session/Cookie), Spring Data JPA/Hibernate, Spring Mail (Gmail SMTP cho OTP), Spring WebSocket + STOMP.
- **Database:** MySQL 8 (`utecommerce_db`, cổng `3306`).
- **Frontend:** Thymeleaf + Bootstrap 5.3 + Bootstrap Icons + Chart.js + SockJS/STOMP (1 template đồng nhất, responsive).
- **Media:** Cloudinary SDK (lưu ảnh sản phẩm, avatar/cover shop, ảnh/video đánh giá và minh chứng đổi trả).
- **Thanh toán Online (Sandbox thật có chữ ký):** COD + VNPAY Sandbox (HMAC-SHA512) + MoMo Sandbox (HMAC-SHA256).

---

## 2. Mở rộng Phân quyền (Roles & Security Matrix)

Bổ sung vào `com.utecommerce.entity.Role` và `SecurityConfig`:

| Role | Ký hiệu Spring Security | Phạm vi Route được phép |
| :--- | :--- | :--- |
| **Guest** | Anonymous | `/`, `/home`, `/products/**`, `/stores/**`, `/login`, `/register`, `/forgot-password/**` |
| **User (Customer)** | `ROLE_USER` | Toàn bộ trang Guest + `/profile/**`, `/account/**`, `/wishlist/**`, `/cart/**`, `/checkout/**`, `/orders/**`, `/api/v1/notifications/**` |
| **Vendor (Seller)** | `ROLE_VENDOR` | Toàn bộ quyền `ROLE_USER` + `/vendor/**` (quản lý shop, sản phẩm, khuyến mãi shop, đơn hàng shop, ví & doanh thu shop) |
| **Shipper** | `ROLE_SHIPPER` | `/shipper/**` (nhận đơn được phân công / chờ lấy, cập nhật trạng thái giao hàng, thống kê đơn giao & tiền thu hộ COD) |
| **Manager** | `ROLE_MANAGER` | `/admin/**`, `/manager/**`, `/api/v1/admin/**` (quản lý user, shop, kiểm duyệt SP, danh mục, chiết khấu app, nhà vận chuyển, khuyến mãi sàn, dashboard) |
| **Admin** | `ROLE_ADMIN` | Toàn quyền hệ thống (`/admin/**`, `/manager/**`, quản trị phân quyền user/role) |

> **Lưu ý bảo mật (6 điểm logic/security):** Mọi endpoint `/vendor/**`, `/shipper/**`, `/admin/**` đều kiểm tra role tại `SecurityConfig` VÀ kiểm tra **quyền sở hữu (ownership)** tại tầng Service (Vendor A không sửa được sản phẩm/đơn của Shop B; Shipper A không cập nhật được đơn do Shipper B đang giao; User A không xem/hủy/đánh giá được đơn của User B).

---

## 3. Thiết kế Database & Entity bổ sung (Schema chuẩn dùng chung)

Các bảng hiện có được giữ lại và mở rộng như sau:

### 3.1. Bảng/Entity mới cần thêm ở Lõi dùng chung

| Bảng / Entity | Các trường chính & Ràng buộc | Mục đích nghiệp vụ |
| :--- | :--- | :--- |
| `otp_tokens` (`OtpToken`) | `id`, `email`, `otp_code` (6 số), `otp_type` (`REGISTER` \| `FORGOT_PASSWORD`), `expires_at` (+5 phút), `used` (`boolean`), `attempt_count` (`int`, max 5), `created_at` | Xác thực Email khi đăng ký tài khoản & đặt lại mật khẩu |
| `commissions` (`Commission`) | `id`, `name` (unique), `rate_percent` (`DECIMAL(5,2)`, VD `5.00` = 5%), `description`, `active` | Chiết khấu app mà sàn thu trên từng đơn thành công của Shop |
| `stores` (`Store`) | `id`, `name`, `slug` (unique), `description`, `owner_id` (FK `users`), `commission_id` (FK `commissions`), `avatar_url`, `cover_url`, `status` (`PENDING` \| `ACTIVE` \| `SUSPENDED` \| `REJECTED`), `is_open` (`boolean`), `rating_avg` (`DOUBLE`), `wallet_balance` (`DECIMAL(14,2)`) | Cửa hàng của Vendor; Admin/Manager duyệt mở shop & gán mức chiết khấu |
| `shipping_carriers` (`ShippingCarrier`) | `id`, `name` (unique, VD: GHN, GHTK, Viettel Post), `description`, `base_fee` (`DECIMAL(14,2)`), `estimated_days`, `active` | Quản lý nhà vận chuyển & phí vận chuyển (Admin/Manager CRUD; User chọn khi checkout) |
| `wishlist_items` (`WishlistItem`) | `id`, `user_id`, `product_id`, `created_at`; `UNIQUE(user_id, product_id)` | Thích / Lưu sản phẩm yêu thích & thống kê Top 20 SP yêu thích |
| `product_view_histories` (`ProductViewHistory`) | `id`, `user_id`, `product_id`, `viewed_at`; `UNIQUE(user_id, product_id)` | Lưu lịch sử sản phẩm User đã xem |
| `store_follows` (`StoreFollow`) | `id`, `user_id`, `store_id`, `created_at`; `UNIQUE(user_id, store_id)` | User theo dõi cửa hàng yêu thích |
| `wallet_transactions` (`WalletTransaction`) | `id`, `user_id` (nullable), `store_id` (nullable), `order_id` (nullable), `type` (`ORDER_SETTLEMENT` \| `COMMISSION_FEE` \| `RETURN_REFUND` \| `WITHDRAWAL`), `amount` (`DECIMAL(14,2)`), `balance_after` (`DECIMAL(14,2)`), `note`, `created_at` | Minh bạch dòng tiền: cộng tiền cho Shop sau chiết khấu, hoàn tiền ví User khi trả hàng |

### 3.2. Cột bổ sung vào các Entity hiện có

| Entity hiện có | Cột / Giá trị bổ sung | Lý do |
| :--- | :--- | :--- |
| `User` | `emailVerified` (`Boolean`), `walletBalance` (`BigDecimal`) | Tài khoản chỉ đăng nhập được sau khi xác thực OTP; ví nhận tiền hoàn |
| `Product` | `store` (`ManyToOne Store`), `soldCount` (`Integer`), `ratingAvg` (`Double`), `approved` (`Boolean`) | Gắn SP về Shop; trang chủ Guest lọc `soldCount > 10` sắp giảm dần; Admin duyệt/cấm SP |
| `Promotion` | `scope` (`PLATFORM` \| `SHOP`), `store` (`ManyToOne Store`, nullable), thêm `DiscountType.SHIPPING_DISCOUNT` | Hỗ trợ cả khuyến mãi của Shop và khuyến mãi toàn sàn (giảm % SP + giảm phí vận chuyển) |
| `Order` | `orderGroupCode` (`String`), `store` (`ManyToOne Store`), `shippingCarrier` (`ManyToOne ShippingCarrier`), `shipper` (`ManyToOne User`), `shippingDiscount` (`BigDecimal`), `commissionAmount` (`BigDecimal`), `storeNetAmount` (`BigDecimal`) | Checkout tự **tách đơn theo từng Shop** nhưng gom nhóm khi thanh toán VNPAY/MoMo; tính chiết khấu app & gán Shipper |
| `OrderStatus` | Đầy đủ luồng: `PENDING_CONFIRMATION` (Đơn mới) → `CONFIRMED` (Đã xác nhận) → `READY_FOR_PICKUP` (Chờ lấy hàng) → `PICKED_UP` (Đã lấy hàng) → `SHIPPING` (Đang giao) → `DELIVERED` (Đã giao) → `CANCELLED` (Hủy) \| `RETURN_REQUESTED` \| `RETURNED` (Trả hàng - Hoàn tiền) | Khớp trọn vẹn trạng thái của User, Vendor và Shipper |
| `Payment` (tách entity riêng) | `orderGroupCode`, `order` (nullable nếu thanh toán gộp nhiều shop), `method` (`COD` \| `VNPAY` \| `MOMO`), `status` (`PENDING` \| `PAID` \| `FAILED` \| `REFUNDED`), `amount`, `gatewayTransactionId`, `signatureVerified`, `paidAt` | Phục vụ thanh toán COD, VNPAY Sandbox, MoMo Sandbox và đối soát IPN idempotent |
| `Review` | `vendorReply` (`TEXT`), `vendorRepliedAt` (`LocalDateTime`); `comment` tối thiểu **50 ký tự**; `imageUrls` đổi tên/mở rộng chứa URL **ảnh & video** Cloudinary | Đúng yêu cầu *"bình luận text (tối thiểu 50 ký tự), hình ảnh/video"* + nghiệp vụ Shop phản hồi |

---

## 4. Phân công chi tiết & Danh sách việc cần bổ sung cho 4 thành viên

> Phân công bám sát **Mục (b)** và **Mục (d) — Viết báo cáo theo vai trò `User+Guest`, `Vendor`, `Admin/Manager`, `Shipper`**.

### Thành viên 1 — Yến Vy (`Guest + User Auth, Profile, Discovery`)
**Nhánh Git:** `feature/auth-otp-*`, `feature/user-discovery-*`

1. **Xác thực & Email OTP thật (Spring Security + Spring Mail):**
   - Đăng ký tài khoản (`POST /register`): tạo user `emailVerified = false`, gửi mã **OTP 6 số qua Gmail SMTP** (hết hạn 5 phút), trang nhập OTP (`/verify-otp`) kích hoạt tài khoản; có nút gửi lại OTP (cooldown 60s).
   - Quên mật khẩu (`/forgot-password`): nhập email → gửi OTP qua Gmail → xác thực OTP → đặt mật khẩu mới (hash BCrypt).
   - Đăng nhập / Đăng xuất / Đổi mật khẩu (kiểm tra mật khẩu cũ, chặn tài khoản chưa kích hoạt OTP hoặc bị khóa).
2. **Guest & Khám phá sản phẩm:**
   - **Trang chủ Guest (`/`):** Hiển thị danh sách sản phẩm bán chạy của các shop có **`soldCount > 10` sắp xếp giảm dần** (`ORDER BY soldCount DESC`) kèm thông tin Shop.
   - **4 danh sách Top 20 có phân trang (`/products` hoặc tab riêng):**
     1. Top 20 Sản phẩm mới nhất (`createdAt DESC`)
     2. Top 20 Sản phẩm bán chạy nhất (`soldCount DESC`)
     3. Top 20 Sản phẩm đánh giá cao nhất (`ratingAvg DESC`)
     4. Top 20 Sản phẩm được yêu thích nhiều nhất (`COUNT(wishlist_items) DESC`)
   - Tìm kiếm & lọc đa tiêu chí (từ khóa, danh mục, thương hiệu, shop, khoảng giá, số sao).
3. **Tính năng tương tác của User (`/profile/**`, `/account/**`, `/wishlist/**`):**
   - Trang Profile User: cập nhật họ tên, SĐT, avatar Cloudinary; **CRUD nhiều địa chỉ nhận hàng khác nhau** & chọn địa chỉ mặc định.
   - **Thích sản phẩm (`Wishlist`):** nút Tim trên card & chi tiết sản phẩm + trang danh sách sản phẩm đã thích.
   - **Sản phẩm đã xem (`Recently Viewed`):** tự ghi nhận khi User xem `/products/{slug}` + hiển thị block "Sản phẩm bạn đã xem".
   - **Theo dõi cửa hàng (`StoreFollow`):** bấm Theo dõi trên trang Shop.

---

### Thành viên 2 — Ngọc Trâm (`Vendor / Seller & Quản lý Shop`)
**Nhánh Git:** `feature/vendor-store-*`, `feature/vendor-catalog-*`, `feature/vendor-orders-*`

1. **Đăng ký & Quản lý trang chủ Shop:**
   - User đăng ký mở Shop (`/vendor/register`): nhập tên shop, mô tả, upload logo & ảnh bìa Cloudinary → tạo `Store` ở trạng thái `PENDING`. Sau khi Manager/Admin duyệt → User được cấp `ROLE_VENDOR`.
   - Trang quản trị Shop (`/vendor/store`): sửa thông tin, avatar, cover, bật/tắt trạng thái mở cửa (`isOpen`).
   - Trang chủ công khai của Shop (`/stores/{slug}`): hiển thị thông tin shop, số người theo dõi, điểm đánh giá, bộ sưu tập sản phẩm & thanh tìm kiếm trong shop (cho Guest & User tham quan).
2. **Quản lý Sản phẩm & Biến thể của Shop (`/vendor/products/**`):**
   - CRUD Sản phẩm (chỉ sửa/xóa được sản phẩm có `product.store.owner == currentUser`) + CRUD biến thể (SKU unique, Size, Color, Price, Stock) + Gallery ảnh Cloudinary.
   - Bật/tắt kinh doanh (`ACTIVE` / `INACTIVE`), cảnh báo biến thể tồn kho thấp.
3. **Khuyến mãi riêng của Shop (`/vendor/promotions/**`):**
   - Vendor tạo/sửa/tắt mã giảm giá `scope = SHOP` gắn `store_id` của mình (giảm `%` có trần tối đa hoặc giảm số tiền cố định, đơn tối thiểu, thời gian hiệu lực, giới hạn lượt dùng).
4. **Quản lý Đơn hàng của Shop (`/vendor/orders/**`):**
   - Lọc đơn hàng thuộc `store_id` của shop theo từng trạng thái: `Đơn mới`, `Đã xác nhận`, `Chờ lấy hàng`, `Đang giao`, `Đã giao`, `Đã hủy`, `Trả hàng - Hoàn tiền`.
   - Xác nhận đơn (`PENDING_CONFIRMATION` → `CONFIRMED`), đóng gói xong chuyển `READY_FOR_PICKUP` (có thể chọn gán trước cho 1 Shipper hoặc đẩy lên kho chờ nhận).
   - Xử lý yêu cầu đổi trả của khách gửi cho shop mình (phối hợp contract với M4).
5. **Quản lý Ví & Doanh thu Shop (`/vendor/revenue`):**
   - Xem số dư ví shop, biểu đồ doanh thu của shop theo ngày/tháng, tổng tiền đơn `DELIVERED`, **tổng chiết khấu đã trừ cho sàn**, và lịch sử giao dịch (`WalletTransaction`).

---

### Thành viên 3 — Quế Trân (`User Cart/Checkout, VNPAY + MoMo, Shipper`)
**Nhánh Git:** `feature/cart-checkout-*`, `feature/payment-vnpay-momo-*`, `feature/shipper-delivery-*`

1. **Giỏ hàng Database đa Shop (`/cart/**`):**
   - Lưu bền vững trên MySQL (`carts`, `cart_items`), hiển thị gom nhóm theo từng `Store`.
   - Validate biến thể đang kinh doanh, sản phẩm đã được duyệt, số lượng > 0 và ≤ tồn kho khả dụng.
2. **Checkout đa Shop & Áp Voucher 2 tầng (`/checkout/**`):**
   - Cho User chọn **Địa chỉ nhận hàng** (từ sổ địa chỉ), chọn **Nhà vận chuyển (`ShippingCarrier`)** và tự cộng phí ship, áp tối đa **1 mã Shop + 1 mã Sàn (giảm % SP hoặc Freeship)**.
   - Trong `@Transactional`: khóa biến thể & **trừ tồn kho atomic** (rollback toàn bộ nếu 1 sản phẩm thiếu hàng); **tự động tách thành từng `Order` theo `store_id`**, tính và lưu snapshot giá, `commissionAmount`, `storeNetAmount`, và gắn `orderGroupCode`.
   - Khi commit thành công: gọi `ApplicationEventPublisher` phát `OrderCreatedEvent` để M4 bắn thông báo realtime cho cả User & Vendor.
3. **Thanh toán Online thật (COD + VNPAY Sandbox + MoMo Sandbox):**
   - Tách interface `PaymentGateway` cho **VNPAY** (`HMAC-SHA512`, `vnp_TmnCode` + `vnp_HashSecret`) và **MoMo** (`HMAC-SHA256`, `test-payment.momo.vn`).
   - Xử lý Return URL (hiển thị kết quả cho User) và IPN/Callback URL (kiểm tra chữ ký, số tiền, chống replay idempotent trước khi cập nhật `Payment = PAID`).
4. **Lịch sử mua hàng của User (`/orders/**`):**
   - Tabs lọc theo đủ trạng thái: *Tất cả / Đơn mới / Đã xác nhận / Đang giao / Đã giao / Đã hủy / Trả hàng - Hoàn tiền*.
   - Xem chi tiết đơn + timeline `OrderStatusHistory`; cho hủy đơn khi còn `PENDING_CONFIRMATION` (hoàn tồn kho idempotent 1 lần).
   - Nút nhanh **"Đánh giá sản phẩm"** (khi `DELIVERED`) và **"Yêu cầu đổi trả"** liên kết trực tiếp tới M4.
5. **Phân hệ Shipper (`/shipper/**`):**
   - **Quản lý đơn hàng được phân công / chờ nhận (`/shipper/orders`):**
     - Tab *Đơn được gán cho tôi*, Tab *Kho đơn chờ nhận* (`READY_FOR_PICKUP` chưa có shipper), Tab *Đang giao*, Tab *Lịch sử đã giao*.
     - Thao tác bấm **Nhận đơn & Đã lấy hàng (`PICKED_UP`)** (cập nhật có điều kiện `WHERE shipper_id IS NULL` để chống 2 shipper nhận trùng 1 đơn) → **Đang giao (`SHIPPING`)** → **Đã giao thành công (`DELIVERED`)**.
     - Khi đơn chuyển `DELIVERED`: tăng `Product.soldCount`, ghi nhận thu hộ COD (nếu COD) và cộng tiền sau chiết khấu (`storeNetAmount`) vào ví Shop (`WalletTransaction`), đồng thời phát `OrderStatusChangedEvent`.
   - **Thống kê Shipper (`/shipper/statistics`):** Tổng đơn được phân công, số đơn đã lấy / đang giao / hoàn thành / hủy, tỷ lệ giao thành công, và tổng tiền COD đã thu hộ.

---

### Thành viên 4 — Thảo Ngân (`Manager / Admin + Review, Returns, STOMP, Dashboard`)
**Nhánh Git:** `feature/m4-marketplace-upgrade` (sau khi đồng bộ `develop`)

1. **Nâng cấp Review theo đúng yêu cầu thầy:**
   - Sửa validation comment tối thiểu **`50` ký tự** (thay cho `5` ký tự hiện tại).
   - Cho phép đính kèm **cả ảnh và video** (`image/*,video/*`, tối đa 5 tệp lên Cloudinary).
   - Bổ sung **Vendor phản hồi đánh giá (`vendorReply`)** cho sản phẩm của shop mình.
   - Tự động tính lại `Product.ratingAvg` và `Store.ratingAvg` mỗi khi tạo/ẩn/hiện/xóa đánh giá.
2. **Nâng cấp Đổi trả - Hoàn tiền (`Returns`):**
   - Hỗ trợ **Vendor** xem & xử lý yêu cầu đổi trả cho đơn của shop mình; **Admin/Manager** giám sát toàn sàn & xử lý tranh chấp.
   - Khi duyệt hoàn: hoàn tồn kho biến thể qua contract M3, cộng tiền hoàn vào `User.walletBalance` và trừ ngược vào doanh thu/ví Shop (`WalletTransaction`).
3. **Khu vực Manager / Admin Operations (`/admin/**`, `/manager/**`):**
   - **Quản lý User:** Tìm kiếm theo tên/email, lọc theo role, khóa/mở tài khoản, cấp quyền (`ROLE_USER`/`ROLE_SHIPPER`/`ROLE_MANAGER`).
   - **Quản lý Shop (`Store`):** Xem danh sách shop chờ duyệt → bấm **Duyệt mở shop** (tự cấp `ROLE_VENDOR` cho chủ shop) hoặc **Từ chối / Tạm khóa shop**.
   - **Quản lý Sản phẩm từng Shop:** Lọc sản phẩm theo từng Shop, kiểm duyệt / ẩn / cấm sản phẩm vi phạm.
   - **Quản lý Danh mục (`Category`):** CRUD danh mục cha/con, slug, ảnh Cloudinary, ẩn/hiện.
   - **Quản lý Chiết khấu App (`Commission`):** CRUD các gói `%` chiết khấu & gán mức chiết khấu áp dụng cho từng Shop.
   - **Quản lý Nhà vận chuyển (`ShippingCarrier`):** CRUD tên nhà vận chuyển, phí ship cơ bản, thời gian giao dự kiến, bật/tắt hoạt động.
   - **Quản lý Khuyến mãi sàn (`PLATFORM`):** CRUD voucher giảm `%` sản phẩm & **voucher giảm phí vận chuyển (Freeship)** toàn sàn.
4. **Nâng cấp WebSocket STOMP & Dashboard:**
   - Thêm kênh thông báo realtime cho **Vendor** (`/user/queue/notifications` khi có đơn mới của shop, review mới, yêu cầu đổi trả) và **Shipper** (khi có đơn được gán đi giao).
   - Nâng cấp **Admin Dashboard**: hiển thị **Tổng GMV toàn sàn**, **Tổng tiền chiết khấu App thu được**, Doanh thu theo từng Shop, Top Shop / Top Sản phẩm bán chạy, biểu đồ Chart.js & cảnh báo tồn kho.

---

## 5. Hợp đồng tích hợp chéo giữa 4 thành viên (Tránh Merge Conflict)

| Sự kiện / Contract | Bên phát (Producer) | Bên nhận (Consumer) | Quy tắc phối hợp |
| :--- | :--- | :--- | :--- |
| `OrderCreatedEvent` | **M3** (`OrderService`) | **M4** (`NotificationEventListener`) | M3 phát qua `ApplicationEventPublisher` trong transaction đặt đơn; M4 tự lưu DB & đẩy STOMP cho User + Vendor sau commit. |
| `OrderStatusChangedEvent` | **M2 / M3** (Vendor xác nhận, Shipper giao) | **M4** (`NotificationEventListener`) | Phát khi đổi trạng thái đơn; M4 tự gửi thông báo realtime cho User / Shipper / Vendor tương ứng. |
| `OrderReturnFulfillmentContract` | **M4** (`ReturnService`) | **M3** (hoàn tồn kho & ví) | M4 không tự sửa `Order.status` hay `ProductVariant.stockQuantity`; M3 implement contract để hoàn tồn kho khi Return được `APPROVED`. |
| `ReviewRatingSync` | **M4** (`ReviewService`) | **M1 / M2** (`Product`, `Store`) | M4 cập nhật `Product.ratingAvg` & `Store.ratingAvg` sau khi review hợp lệ hoặc Admin ẩn/hiện review để trang chủ & shop hiển thị đồng bộ. |
| **Shared Files** | **Chủ sở hữu (Owner)** | Cả nhóm | Không sửa trực tiếp `pom.xml`, `application*.yml`, `SecurityConfig`, `templates/layout/*` nếu chưa báo cả nhóm & mở PR riêng. |

---

## 6. Cấu hình `application-secret.yml` dùng chung cho nhóm (Ngoài Git)

Khi cần chạy đủ **Cloudinary + Gmail OTP + VNPAY + MoMo**, mỗi thành viên tạo file `application-secret.yml` tại thư mục gốc (đã được `.gitignore` bỏ qua) theo cấu trúc sau:

```yaml
cloudinary:
  cloud-name: <cloud_name>
  api-key: <api_key>
  api-secret: <api_secret>

spring:
  mail:
    host: smtp.gmail.com
    port: 587
    username: <gmail_cua_nhom@gmail.com>
    password: <app_password_16_ky_tu>
    properties:
      mail.smtp.auth: true
      mail.smtp.starttls.enable: true

payment:
  vnpay:
    tmn-code: <vnp_TmnCode_sandbox>
    hash-secret: <vnp_HashSecret_sandbox>
    pay-url: https://sandbox.vnpayment.vn/paymentv2/vpcpay.html
    return-url: http://localhost:8080/payment/vnpay-return
  momo:
    partner-code: <momo_partner_code>
    access-key: <momo_access_key>
    secret-key: <momo_secret_key>
    endpoint: https://test-payment.momo.vn/v2/gateway/api/create
    redirect-url: http://localhost:8080/payment/momo-return
    ipn-url: http://localhost:8080/api/v1/payments/momo-ipn
```

---

## 7. Checklist viết Báo cáo cuối kỳ (Theo đúng Mục d)

Khi viết file Word báo cáo nộp thầy, 4 thành viên viết **4 chương/phần độc lập khớp đúng vai trò**:
1. **Thành viên 1 (Yến Vy):** Phần **Guest + User (Auth OTP, Profile, Discovery)** — kèm ảnh chụp email OTP thật, trang chủ `sold > 10`, Top 20 phân trang, sổ địa chỉ, Wishlist, SP đã xem.
2. **Thành viên 2 (Ngọc Trâm):** Phần **Vendor (Seller)** — kèm luồng đăng ký Shop, trang chủ Shop, CRUD SP & biến thể, khuyến mãi Shop, quản lý đơn Shop, ví & thống kê doanh thu Shop.
3. **Thành viên 3 (Quế Trân):** Phần **User (Cart/Checkout/Order) + Shipper** — kèm tách đơn đa shop, thanh toán COD + VNPAY + MoMo (chữ ký & callback), lịch sử đơn, và toàn bộ màn hình nhận/giao/thống kê của Shipper.
4. **Thành viên 4 (Thảo Ngân):** Phần **Manager / Admin + Sáng tạo (STOMP, Cloudinary, Dashboard)** — kèm quản lý User, duyệt Shop, kiểm duyệt SP từng Shop, Danh mục, Chiết khấu app (`Commission`), Nhà vận chuyển, Khuyến mãi sàn, Review (≥ 50 ký tự + ảnh/video + Vendor reply), Đổi trả - hoàn tiền, WebSocket STOMP & Dashboard.
