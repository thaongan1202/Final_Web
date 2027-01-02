<div align="center">

# 🛍️ UTECommerce — Sàn Thương Mại Điện Tử Thời Trang Đa Gian Hàng

**Nhóm 19 · Đồ án môn Lập trình Web · Trường Đại học Sư phạm Kỹ thuật TP.HCM (HCMUTE)**  
*Hệ thống thương mại điện tử thời trang Multi-Vendor theo kiến trúc 3 tầng (Spring Boot · Thymeleaf · Bootstrap 5 · MySQL/TiDB Cloud)*

<p>
  <a href="https://utecommerce-web.onrender.com">
    <img src="https://img.shields.io/badge/LIVE_DEMO-utecommerce--web.onrender.com-E11D48?style=for-the-badge&logo=render&logoColor=white" alt="Live Demo"/>
  </a>
  <img src="https://img.shields.io/badge/Java-17-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white" alt="Java 17"/>
  <img src="https://img.shields.io/badge/Spring_Boot-4.1.2-6DB33F?style=for-the-badge&logo=springboot&logoColor=white" alt="Spring Boot 4.1.2"/>
  <img src="https://img.shields.io/badge/Bootstrap-5.3-7952B3?style=for-the-badge&logo=bootstrap&logoColor=white" alt="Bootstrap 5.3"/>
  <img src="https://img.shields.io/badge/Tests-103%20Passed-16A34A?style=for-the-badge&logo=junit5&logoColor=white" alt="103 Tests Passed"/>
</p>

**[🌐 Truy cập Live Demo](https://utecommerce-web.onrender.com)** · **[👥 Nhóm 19](#-thông-tin-nhóm-19--phân-công-nhiệm-vụ)** · **[🔑 Tài khoản chấm bài](#-tài-khoản-demo-chấm-bài-nhanh-6-vai-trò)** · **[📸 Giao diện thực tế](#-thư-viện-giao-diện-thực-tế)** · **[🚀 Hướng dẫn chạy local](#-hướng-dẫn-cài-đặt--chạy-dự-án)**

</div>

---

## 👥 Thông Tin Nhóm 19 & Phân Công Nhiệm Vụ

- **Nhóm thực hiện:** **Nhóm 19** (4 thành viên)
- **Trường:** Đại học Sư phạm Kỹ thuật TP.HCM (**HCMUTE**)
- **Đề tài:** Xây dựng sàn thương mại điện tử thời trang đa gian hàng **UTECommerce**
- **Quy trình làm việc:** GitFlow (`main` / `develop` / `feature/*`)

| STT | Họ và tên | MSSV | Trụ cột (Module) | Phạm vi chức năng & thành phần chính |
| :---: | :--- | :---: | :--- | :--- |
| 1 | **Lâm Ngọc Yến Vy** | `24133076` | **M1 — Identity, Security & User** | `SecurityConfig`, xác thực **JWT (HS256 Bearer + HttpOnly Cookie)** & Spring Security, đăng ký/đăng nhập/đăng xuất, kích hoạt & quên mật khẩu qua **Email OTP** (Brevo API / SMTP), đổi mật khẩu, mã hóa **BCrypt**, hồ sơ cá nhân & sổ nhiều địa chỉ nhận hàng (thêm/sửa/xóa), phân quyền 6 vai trò. |
| 2 | **Nguyễn Thị Ngọc Trâm** | `24133066` | **M2 — Catalog, Variant, Vendor & Cloudinary** | `catalog/`, `discovery/`, `media/` (Cloudinary SDK), quản lý sản phẩm & biến thể (`SKU`, `Size`, `Color`, tồn kho, giá), bộ lọc & tìm kiếm đa chiều, Top 20 sản phẩm phân trang, danh sách cửa hàng & gian hàng Vendor, upload ảnh/video gallery trên Cloudinary. |
| 3 | **Trần Thị Quế Trân** | `24133067` | **M3 — Cart, Order, Payment & Shipper** | `cart/`, `order/`, `payment/`, `promotion/`, `shipper/`, giỏ hàng lưu DB tách theo từng Shop, đặt hàng & thanh toán (**COD, VNPAY** có xác thực chữ ký IPN), áp voucher Shop & Sàn, trừ/hoàn tồn kho an toàn (Pessimistic Lock), luồng hủy đơn đa chặng, quản lý giao vận Shipper & thống kê COD. |
| 4 | **Phạm Thị Thảo Ngân** | `24133041` | **M4 — Reviews, Returns, Realtime & Admin Ops** | `review/`, `returns/`, `notification/`, `dashboard/`, `vendor/`, `admin/`, đánh giá sản phẩm đã mua (`≥ 50 ký tự` + ảnh/video) tích hợp **AI Sentiment Analysis**, đổi trả hoàn tiền 7 ngày & Ví hoàn tiền, thông báo **WebSocket STOMP Realtime**, quản lý Shop/Chiết khấu/Khuyến mãi/Hero Banner động & Dashboard quản trị. |

---

## 🔑 Tài Khoản Demo Chấm Bài Nhanh (6 Vai Trò)

> Hệ thống tự động khởi tạo dữ liệu mẫu (`DataInitializer` & `M4DemoDataInitializer`) gồm **6 tài khoản đã xác thực sẵn**, **2 cửa hàng hoạt động** (`UTE Official Store`, `Urban Minimal Studio`), **15 sản phẩm thời trang nhiều biến thể**, **3 nhà vận chuyển** (GHN, GHTK, Viettel Post) và các mã giảm giá (`UTE2026`, `BACK2UTE`, `FREESHIPUTE`).

| Vai trò | Email đăng nhập | Mật khẩu | Cổng truy cập chính |
| :--- | :--- | :--- | :--- |
| **Admin (Quản trị sàn)** | `admin@utecommerce.com` | `admin123` | [`/admin/dashboard`](https://utecommerce-web.onrender.com/admin/dashboard) · Quản trị toàn sàn, Hero Banner, Shop, Chiết khấu, Đơn hàng |
| **Manager (Quản lý sàn)** | `manager@utecommerce.com` | `manager123` | [`/admin/dashboard`](https://utecommerce-web.onrender.com/admin/dashboard) · Quản lý User, Shop, Sản phẩm, Danh mục, Khuyến mãi, ĐVVC |
| **Vendor (Chủ Shop)** | `vendor@utecommerce.com` | `vendor123` | [`/vendor/dashboard`](https://utecommerce-web.onrender.com/vendor/dashboard) · Kênh Người Bán (`UTE Official Store`), Đơn hàng, Đổi trả, Doanh thu |
| **Shipper (Giao hàng)** | `shipper@utecommerce.com` | `shipper123` | [`/shipper/orders`](https://utecommerce-web.onrender.com/shipper/orders) · Kho đơn, Nhận & giao hàng, Xử lý yêu cầu hủy khi đang giao, Thống kê |
| **User (Khách hàng)** | `user@utecommerce.com` | `user123` | [`/orders`](https://utecommerce-web.onrender.com/orders) · Mua hàng, Giỏ hàng, VNPAY/COD, Ví hoàn tiền [`/account/wallet`](https://utecommerce-web.onrender.com/account/wallet) |
| **User (Đang chờ duyệt Shop)** | `seller2@utecommerce.com` | `seller123` | [`/vendor/register-store`](https://utecommerce-web.onrender.com/vendor/register-store) · Test luồng duyệt mở gian hàng từ phía Admin/Manager |

---

## 📸 Thư Viện Giao Diện Thực Tế

Giao diện thiết kế theo phong cách tối giản hiện đại (**UNIQLO LifeWear Editorial**), sử dụng font **Be Vietnam Pro**, hỗ trợ **Responsive 100%** trên Desktop, Tablet và Mobile.

<table>
  <tr>
    <td width="50%" align="center">
      <img src="docs/screenshots/01-home-hero.png" alt="Trang chủ Hero Banner chiến dịch động" width="100%"/>
      <br/><sub><b>Trang chủ &amp; Hero Banner Chiến Dịch Động</b> (Admin ghim/tắt &amp; đếm ngược tự động)</sub>
    </td>
    <td width="50%" align="center">
      <img src="docs/screenshots/02-products-catalog.png" alt="Danh mục sản phẩm & Bộ lọc đa chiều" width="100%"/>
      <br/><sub><b>Danh sách Sản phẩm &amp; Bộ lọc đa chiều</b> (Nhãn cửa hàng Multi-Store, Swatches màu/size)</sub>
    </td>
  </tr>
  <tr>
    <td width="50%" align="center">
      <img src="docs/screenshots/03-product-detail.png" alt="Chi tiết sản phẩm" width="100%"/>
      <br/><sub><b>Chi tiết Sản phẩm</b> (Thẻ gian hàng, Zoom Lightbox, Hướng dẫn Size, Mua ngay, Review AI)</sub>
    </td>
    <td width="50%" align="center">
      <img src="docs/screenshots/05-top20-bestselling.png" alt="Top 20 sản phẩm nổi bật" width="100%"/>
      <br/><sub><b>Top 20 Sản phẩm Nổi bật</b> (Mới nhất · Bán chạy · Đánh giá cao · Yêu thích nhất)</sub>
    </td>
  </tr>
  <tr>
    <td width="50%" align="center">
      <img src="docs/screenshots/04-stores-marketplace.png" alt="Hệ thống nhiều cửa hàng" width="100%"/>
      <br/><sub><b>Danh sách Cửa hàng Chính hãng (Multi-Vendor)</b> &amp; Trang riêng của từng Shop</sub>
    </td>
    <td width="50%" align="center">
      <img src="docs/screenshots/06-login.png" alt="Trang đăng nhập hiện đại" width="100%"/>
      <br/><sub><b>Đăng nhập Split-Screen</b> (Hiện/ẩn mật khẩu, kích hoạt OTP qua Gmail, Quên mật khẩu)</sub>
    </td>
  </tr>
</table>

---

## ✨ Tính Năng & Nghiệp Vụ Đã Triển Khai

### 1. Chức năng theo từng vai trò (Đáp ứng 100% yêu cầu đề tài)

<details open>
<summary><b>🛒 Guest &amp; User (Khách vãng lai &amp; Khách hàng)</b></summary>

- **Khám phá & Tìm kiếm:** Trang chủ hiển thị sản phẩm bán `> 10` sắp xếp giảm dần; lọc theo danh mục, khoảng giá, kích cỡ, thương hiệu; thanh tìm kiếm thông minh gợi ý từ khóa; xem **Top 20** (Mới nhất, Bán chạy, Đánh giá cao, Yêu thích nhất) có phân trang.
- **Tài khoản & Bảo mật:** Đăng ký gửi **mã OTP qua Email** (tự động xóa tài khoản quá hạn chưa xác thực, cho phép đăng ký lại mượt mà), đăng nhập/đăng xuất (cấp kèm **JWT HS256**), quên mật khẩu OTP, **đổi mật khẩu** kiểm tra BCrypt, đổi email xác thực OTP, quản lý **nhiều địa chỉ giao hàng** (thêm/sửa/xóa/đặt mặc định) và hồ sơ kèm xem trước avatar.
- **Giỏ hàng & Thanh toán 3 bước:** Giỏ hàng lưu database tự nhóm theo từng cửa hàng, thanh tiến trình **Freeship từ 150.000đ**, chọn nhà vận chuyển, áp đồng thời **Voucher Shop + Voucher Sàn**, thanh toán **COD, VNPAY**, đổi phương thức khi thanh toán online không được (tự hủy đơn online quá hạn 30 phút chưa thanh toán).
- **Vòng đời đơn hàng chuẩn Shopee:**
  - Theo dõi timeline trực quan 5 chặng, lọc đơn theo đầy đủ trạng thái (`Chờ xác nhận`, `Đã xác nhận`, `Đang giao`, `Đã giao`, `Đã hủy`, `Trả hàng - Hoàn tiền`).
  - **Sửa địa chỉ / SĐT người nhận 1 lần** khi đơn còn chờ xác nhận; **Xác nhận Đã nhận được hàng** khi đang giao; **Mua lại đơn cũ 1 click**.
  - **Hủy đơn đa chặng kèm Dropdown lý do + Lý do khác:** Hủy ngay khi chờ xác nhận; hủy nhanh tự động với đơn thường chưa bàn giao ĐVVC; gửi tối đa **1 lần yêu cầu hủy** (phản hồi 48h) với đơn Hỏa tốc/Voucher/Đang giao; quá 48h chưa phản hồi hệ thống tự động duyệt hủy.
  - **Ví UTECommerce (`/account/wallet`):** Hiển thị số dư và sổ lịch sử hoàn tiền chi tiết cho từng đơn hủy online hoặc đơn đổi trả được duyệt.
- **Tương tác & Đổi trả:** Yêu thích sản phẩm, theo dõi Shop, lịch sử sản phẩm đã xem, đánh giá sản phẩm đã mua (`≥ 50 ký tự` kèm ảnh/video), gửi **yêu cầu đổi trả trong 7 ngày** kèm ảnh/video minh chứng Cloudinary.

</details>

<details>
<summary><b>🏪 Vendor (Chủ cửa hàng / Người bán)</b></summary>

- Đăng ký mở gian hàng (`/vendor/register-store`) và tự động nâng quyền `ROLE_VENDOR` sau khi Admin/Manager phê duyệt.
- Quản lý trang chủ cửa hàng (tên, mô tả, ảnh bìa/avatar, trạng thái mở/tạm đóng cửa).
- Quản lý sản phẩm, biến thể, tồn kho và bật/tắt kinh doanh sản phẩm của riêng Shop.
- **Quản lý đơn hàng toàn trình (`/vendor/orders`):** Xác nhận đơn → Đóng gói hàng (`PROCESSING`) → Sẵn sàng giao Shipper (`READY_FOR_PICKUP`), hủy đơn kèm dropdown lý do, duyệt/từ chối **Yêu cầu hủy 48h** của khách.
- **Xử lý Đổi trả trực tiếp (`/vendor/returns`):** Xem ảnh/video minh chứng của khách, duyệt hoàn tiền (tự động hoàn kho, cộng ví khách, đối soát ví Shop) hoặc từ chối kèm lý do.
- Tạo chương trình khuyến mãi riêng cho Shop và theo dõi **Doanh thu, Chiết khấu sàn, Số dư ví Shop**.

</details>

<details>
<summary><b>🛡️ Admin &amp; Manager (Quản trị &amp; Quản lý sàn)</b></summary>

- **Dashboard thống kê trực quan:** Doanh thu thực nhận, tổng đơn, khách hàng, tỷ lệ đổi trả, biểu đồ doanh thu & phân bố cảm xúc đánh giá AI.
- **Quản trị Multi-Store:** Duyệt / tạm khóa gian hàng, cấu hình gói **chiết khấu ứng dụng (%)** cho từng Shop, kiểm duyệt sản phẩm theo từng cửa hàng.
- **Quản trị danh mục, người dùng & nhà vận chuyển:** CRUD danh mục, thương hiệu, nhà vận chuyển (tên, cước phí, số ngày dự kiến), quản lý tài khoản & khóa/mở khóa user.
- **Chiến dịch Khuyến mãi &amp; Hero Banner Động (`/admin/promotions`):** Tạo/chỉnh sửa voucher giảm `%`, giảm tiền cố định hoặc giảm phí vận chuyển; ghim chiến dịch lên Hero Banner trang chủ theo 4 chủ đề màu (`RED`, `NAVY`, `EMERALD`, `DARK_GOLD`), tự động ẩn khi hết hạn.
- Quản lý toàn bộ đơn hàng, phân công Shipper, duyệt yêu cầu hủy/đổi trả và kiểm duyệt đánh giá sản phẩm.

</details>

<details>
<summary><b>🛵 Shipper (Nhân viên giao hàng — Phần mở rộng)</b></summary>

- Xem kho đơn sẵn sàng lấy hàng (`POOL`) với cơ chế nhận đơn an toàn chống tranh chấp (`UPDATE` nguyên tử).
- Cập nhật trạng thái giao vận: `Đã lấy hàng` → `Bắt đầu giao` → `Đã giao thành công` (tự ghi nhận thu hộ COD & quyết toán ví Shop) hoặc `Giao thất bại` (hoàn tồn kho).
- Nhận thông báo realtime khi được phân công đơn hoặc khi khách gửi yêu cầu hủy lúc đang giao; có quyền duyệt hủy hoàn hàng về Shop hoặc từ chối (tiếp tục giao).
- Trang **Thống kê giao hàng (`/shipper/statistics`):** Tổng đơn, đang giao, giao thành công, tỷ lệ thành công (%) và tổng tiền COD đã thu hộ.

</details>

### 2. Các chức năng sáng tạo nổi bật (Điểm cộng đồ án)

| Tính năng sáng tạo | Mô tả kỹ thuật |
| :--- | :--- |
| **🔐 JWT Authentication (HS256)** | Cấp và xác thực chuẩn RFC 7519 `HMAC-SHA256` JWT qua `JwtTokenProvider` & `JwtAuthenticationFilter` (hỗ trợ cả `Authorization: Bearer <token>` ở `POST /api/v1/auth/login`, `GET /api/v1/auth/me` lẫn HttpOnly cookie `UTE_JWT` đồng bộ khi đăng nhập web). |
| **🤖 AI Sentiment Analysis** | Tích hợp dịch vụ phân tích cảm xúc đánh giá (Tích cực / Trung lập / Tiêu cực + điểm tin cậy) hiển thị nhãn cảm xúc trên bình luận và thống kê trên Admin Dashboard. |
| **🔔 WebSocket STOMP Realtime** | Đẩy thông báo chuông & popup Toast tức thì cho Khách hàng, Shop, Admin và Shipper mỗi khi có đơn mới, đổi trạng thái, phân công giao hàng, yêu cầu hủy hoặc duyệt đổi trả. |
| **💬 Chatbox hỗ trợ (AI + Nhân viên)** | Bong bóng chat ở mọi trang. Tab **Trợ lý AI** tư vấn theo sản phẩm, voucher, phí ship, chính sách và đơn của chính khách; có `ANTHROPIC_API_KEY` thì dùng Claude, không có hoặc gọi lỗi thì trả lời từ dữ liệu của shop. Tab **Nhân viên** nhắn trực tiếp với Admin/Manager, trả lời tại `/admin/chat`, cập nhật tức thì qua WebSocket. |
| **💳 VNPAY Payment Gateway** | Tích hợp cổng thanh toán trực tuyến có xác thực chữ ký HMAC-SHA, chống cộng tiền trùng (idempotent callback), hoàn tiền tự động vào Ví nếu đơn bị hủy trong lúc thanh toán. |
| **⏱️ Scheduled Automation** | 3 tác vụ nền tự động: hủy đơn online chưa thanh toán sau 30p (`UnpaidOrderScheduler`), duyệt yêu cầu hủy quá hạn 48h (`CancelRequestTimeoutScheduler`), dọn tài khoản chưa xác thực OTP (`UnverifiedAccountScheduler`). |
| **☁️ Cloud-Native Deployment** | Đóng gói multi-stage `Dockerfile`, chạy thực tế trên **Render + TiDB Cloud (MySQL-compatible)**, gửi OTP qua **Brevo Transactional Email API** và endpoint `/health` giữ server thức 24/7. |

---

## 🏗️ Kiến Trúc 3 Tầng & Công Nghệ Sử Dụng

```mermaid
flowchart LR
    Client["Trình duyệt (Guest / User / Vendor / Shipper / Admin)"]
    UI["Tầng Giao diện (Thymeleaf + Bootstrap 5.3 + SockJS/STOMP)"]
    Controller["Tầng Controller (Spring MVC + Spring Security + REST API)"]
    Service["Tầng Service (Business Logic + Lock + Schedulers + Events)"]
    Repo["Tầng Repository (Spring Data JPA / Hibernate)"]
    DB[("MySQL / TiDB Cloud")]
    Ext["Dịch vụ ngoài: Cloudinary · VNPAY · Brevo Mail · Cloud Sentiment AI"]

    Client --> UI --> Controller --> Service --> Repo --> DB
    Service --> Ext
```

<details>
<summary><b>📂 Xem cấu trúc thư mục mã nguồn (250 lớp Java · 103 bài test tự động)</b></summary>

```text
utecommerce/
├── Dockerfile & render.yaml               # Cấu hình triển khai đám mây Render
├── docs/                                  # Tài liệu thiết kế M3, M4, Marketplace & ảnh giao diện
│   ├── M3_CART_ORDER_PAYMENT.md
│   ├── M4_ENGAGEMENT_OPERATIONS.md
│   ├── MARKETPLACE_UPGRADE_DESIGN.md
│   └── screenshots/
└── src/
    ├── main/
    │   ├── java/com/utecommerce/
    │   │   ├── common/                    # BaseEntity, CurrentUserHelper, BusinessException
    │   │   ├── config/                    # SecurityConfig, WebSocketConfig, CloudinaryConfig, DataInitializers
    │   │   ├── controller/                # Home, Auth, Product, Cart, Checkout, Order, Payment, Profile,
    │   │   │   ├── admin/                 # Vendor, Shipper, Return, Review, Notification & 14 Admin Controllers
    │   │   │   └── api/                   # REST API (Dashboard, Notifications, Reviews, Payment IPN)
    │   │   ├── dto/                       # Request/Response DTOs cho Auth, Product, Cart, Order, Vendor, Admin
    │   │   ├── entity/                    # 24+ thực thể JPA (User, Store, Product, Variant, Order, Wallet, ...)
    │   │   ├── event/                     # Domain Events cho Notification Realtime
    │   │   ├── repository/                # Spring Data JPA Repositories + Pessimistic Locks
    │   │   └── service/ & impl/           # Tầng nghiệp vụ + Schedulers + Payment Gateways + Brevo/AI Clients
    │   └── resources/
    │       ├── application.yml            # Cấu hình mặc định + biến môi trường production
    │       ├── static/                    # css/style.css, js/main.js, js/catalog-detail.js
    │       └── templates/                 # layout/, fragments/, client/, account/, vendor/, shipper/, admin/
    └── test/java/com/utecommerce/         # 103 Unit & Integration Tests (H2 in-memory, MockMvc, Spring Security)
```

</details>

---

## 🚀 Hướng Dẫn Cài Đặt & Chạy Dự Án (Local)

### Yêu cầu môi trường
- **Java JDK 17+**
- **MySQL 8.0+** (chạy ở cổng `3306`) hoặc **TiDB Cloud**
- Maven Wrapper (`./mvnw`) đã kèm sẵn trong dự án — không cần cài Maven ngoài.

### Bước 1: Tạo Database MySQL
```sql
CREATE DATABASE IF NOT EXISTS utecommerce_db
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;
```

### Bước 2: Cấu hình thông tin bí mật (Không commit lên Git)
> **Ngọc Trâm** phụ trách tài khoản Cloudinary và phần tích hợp upload ảnh; các secret (Cloudinary, Mail/Brevo, VNPAY) được giữ riêng bằng file `application-secret.yml` đã nằm trong `.gitignore`.

Tạo file cấu hình cá nhân từ file mẫu ở thư mục gốc dự án:

```bash
# macOS / Linux
cp application-secret.example.yml application-secret.yml
```
```powershell
# Windows PowerShell
Copy-Item application-secret.example.yml application-secret.yml
```

Mở `application-secret.yml` và điền thông tin kết nối cục bộ (MySQL password, Cloudinary, Brevo/Gmail nếu test gửi mail thật). **Tuyệt đối không commit hoặc chia sẻ công khai file `application-secret.yml`.** Khi deploy lên Render, các giá trị được nạp an toàn qua Environment Variables (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `CLOUDINARY_*`, `BREVO_API_KEY`, `VNPAY_*`, `ANTHROPIC_API_KEY` cho chatbox AI, có thể bỏ trống).

### Bước 3: Khởi chạy ứng dụng
```bash
./mvnw spring-boot:run
```
Hoặc mở dự án bằng **IntelliJ IDEA** và chạy class `com.utecommerce.UtecommerceApplication`.

Truy cập ứng dụng tại: **http://localhost:8080**

### Bước 4: Chạy toàn bộ bộ kiểm thử tự động (103 Tests)
Bộ test dùng profile `test` (H2 in-memory), không cần MySQL chạy sẵn:
```bash
./mvnw clean test
```
Kết quả chuẩn: **`Tests run: 103, Failures: 0, Errors: 0, Skipped: 0 — BUILD SUCCESS`**.

---

## 🌿 Quy Trình Git & Tài Liệu Tham Khảo

- **`main`**: Nhánh production ổn định, tự động deploy lên Render (`https://utecommerce-web.onrender.com`).
- **`develop`**: Nhánh tích hợp toàn bộ tính năng của 4 thành viên trước khi tạo Pull Request vào `main`.
- **Quy ước nhánh & commit:** `feature/<module>-*` · Conventional Commits (`feat(...)`, `fix(...)`, `refactor(...)`, `docs(...)`, `test(...)`).
- **Tài liệu thiết kế chi tiết trong dự án:**
  - [Thiết kế Giỏ hàng, Đơn hàng, Thanh toán & Shipper (M3)](docs/M3_CART_ORDER_PAYMENT.md)
  - [Thiết kế Đánh giá, Đổi trả, Thông báo Realtime & Dashboard (M4)](docs/M4_ENGAGEMENT_OPERATIONS.md)
  - [Đặc tả nâng cấp Sàn thương mại điện tử đa gian hàng (Multi-Vendor)](docs/MARKETPLACE_UPGRADE_DESIGN.md)
