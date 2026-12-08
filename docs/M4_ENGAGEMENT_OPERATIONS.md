# Tài liệu Module M4 — Engagement & Operations (Thảo Ngân)

Phạm vi phụ trách của **M4 (Thảo Ngân)** trong dự án **UTECommerce**:
1. **Product Reviews & Moderation** (`FR-R01`, `FR-R02`, `UC-11`)
2. **Order Returns & Evidence** (`FR-O08`)
3. **Notification Persistence & Realtime WebSocket/STOMP** (`FR-N01`, `FR-N02`, `UC-10`)
4. **Admin Analytics Dashboard** (`FR-A06`, `FR-A07`)

---

## 1. Danh mục Route & API của M4

### A. Giao diện Khách hàng (MVC - Thymeleaf)
| Route | Quyền | Chức năng |
| :--- | :--- | :--- |
| `GET /products/{slug}` | Public | Hiển thị đánh giá thực tế (`VISIBLE`), điểm trung bình, biểu đồ 5★–1★ và form đánh giá nếu đủ điều kiện |
| `POST /products/{slug}/reviews` | Authenticated + CSRF | Gửi đánh giá (sao tổng + chất liệu/form/màu + tối đa 5 ảnh Cloudinary) cho đơn `DELIVERED` |
| `GET /account/reviews` | Authenticated | Xem sản phẩm chờ đánh giá và lịch sử đánh giá của bản thân |
| `GET /account/returns` | Authenticated | Danh sách đơn đủ điều kiện đổi trả + lịch sử yêu cầu đổi trả |
| `POST /account/returns` | Authenticated + CSRF | Gửi yêu cầu đổi trả (lý do ≥ 10 ký tự + ảnh/video minh chứng lên Cloudinary) |
| `GET /account/notifications` | Authenticated | Hộp thư thông báo cá nhân (lọc tất cả / chưa đọc, đánh dấu đã đọc) |
| `POST /account/notifications/{id}/read` | Authenticated + CSRF | Đánh dấu 1 thông báo đã đọc (kiểm tra ownership) |
| `POST /account/notifications/read-all` | Authenticated + CSRF | Đánh dấu tất cả thông báo cá nhân đã đọc |

### B. Giao diện Quản trị viên (Admin MVC - `ROLE_ADMIN`)
| Route | Quyền | Chức năng |
| :--- | :--- | :--- |
| `GET /admin/dashboard` | `ROLE_ADMIN` | Bảng điều khiển tổng quan: KPI doanh thu thuần, 3 biểu đồ Chart.js, Top 5 sản phẩm bán chạy, Đơn gần đây, Biến thể sắp hết hàng |
| `GET /admin/reviews` | `ROLE_ADMIN` | Lọc đánh giá theo sản phẩm, số sao, trạng thái (`VISIBLE`/`HIDDEN`) |
| `POST /admin/reviews/{id}/status` | `ROLE_ADMIN` + CSRF | Ẩn / Hiện đánh giá (cập nhật ngay điểm trung bình công khai) |
| `POST /admin/reviews/{id}/delete` | `ROLE_ADMIN` + CSRF | Xóa đánh giá vi phạm |
| `GET /admin/returns` | `ROLE_ADMIN` | Thống kê đổi trả (Doanh thu gộp / Tổng hoàn / Doanh thu sau hoàn) & danh sách theo trạng thái |
| `POST /admin/returns/{id}/approve` | `ROLE_ADMIN` + CSRF | Duyệt yêu cầu đổi trả, gọi hợp đồng M3 và thông báo khách hàng |
| `POST /admin/returns/{id}/reject` | `ROLE_ADMIN` + CSRF | Từ chối yêu cầu đổi trả (bắt buộc nhập `decisionNote`) |
| `GET /admin/notifications` | `ROLE_ADMIN` | Hộp thư vận hành quản trị + gửi thông báo realtime hệ thống |
| `POST /admin/notifications/broadcast` | `ROLE_ADMIN` + CSRF | Lưu và phát thông báo realtime qua STOMP |

### C. REST / AJAX Endpoints & WebSocket STOMP
| Endpoint / Channel | Quyền | Mô tả |
| :--- | :--- | :--- |
| `GET /api/v1/admin/dashboard/{overview, revenue-chart, order-status-chart, user-registration-chart, top-products, recent-orders, low-stock-products}` | `ROLE_ADMIN` | Cung cấp dữ liệu biểu đồ động cho Dashboard (read-only) |
| `GET /api/v1/notifications`, `GET /unread-count`, `POST /{id}/read`, `POST /read-all` | Authenticated | Chuông thông báo trên Header cho khách hàng |
| `GET /api/v1/admin/notifications`, `GET /unread-count`, `POST /{id}/read`, `POST /read-all` | `ROLE_ADMIN` | Chuông thông báo trên Header cho quản trị viên |
| `GET / POST /api/v1/products/{productId}/reviews` | Public / Authenticated | Đọc & gửi đánh giá sản phẩm dạng JSON |
| STOMP `/ws-utecommerce` (và `/ws`) | SockJS | Endpoint bắt tay WebSocket |
| STOMP `/user/queue/notifications` | Authenticated (owner only) | Kênh nhận thông báo cá nhân realtime (chặn subscribe user khác) |
| STOMP `/topic/admin/notifications` | `ROLE_ADMIN` only | Kênh nhận thông báo vận hành Admin (chặn `ROLE_USER` và anonymous) |

---

## 2. Hợp đồng tích hợp với M3 (Order / Checkout)

Để tránh conflict và giữ đúng ranh giới module (Section 08.6):

1. **M3 phát sự kiện khi đặt đơn / đổi trạng thái** (chỉ cần inject `ApplicationEventPublisher`):
   ```java
   eventPublisher.publishEvent(new OrderCreatedEvent(order.getId(), order.getOrderCode(), userId, LocalDateTime.now()));
   eventPublisher.publishEvent(new OrderStatusChangedEvent(order.getId(), order.getOrderCode(), userId, oldStatus, newStatus, LocalDateTime.now()));
   ```
   `NotificationEventListener` của M4 sẽ tự động lưu DB và đẩy STOMP **sau khi transaction commit**.

2. **M4 không sửa trực tiếp `Order.status` hay `ProductVariant.stockQuantity` khi duyệt đổi trả**:
   Khi Admin duyệt đổi trả, `ReturnServiceImpl` gọi `OrderReturnFulfillmentContract.onReturnApproved(orderId, returnRequestId, refundAmount, adminUserId)`.
   Hiện có `DefaultOrderReturnFulfillmentContract` (`@Fallback`); khi M3 triển khai hoàn tồn kho/hoàn tiền chỉ cần tạo 1 `@Service` implement `OrderReturnFulfillmentContract` là Spring tự động thay thế.

---

## 3. Chính sách nghiệp vụ áp dụng

- **Đánh giá sản phẩm**: Chỉ khách hàng sở hữu đơn hàng ở trạng thái `DELIVERED` có chứa sản phẩm mới được đánh giá; chặn trùng theo `(order_id, user_id, product_id)`; tối đa 5 ảnh Cloudinary (≤ 5MB/ảnh).
- **Đổi trả hàng**: Trong vòng **7 ngày** (cấu hình qua `utecommerce.return.window-days`) kể từ thời điểm đơn hàng giao thành công; lý do tối thiểu 10 ký tự; bắt buộc ít nhất 1 ảnh/video minh chứng (upload Cloudinary thành công trước khi ghi DB để tránh tạo bản ghi mồ côi).
- **Định nghĩa doanh thu (D-10)**:
  `Doanh thu thuần = Tổng đơn Đã giao (DELIVERED) - Tổng số tiền hoàn trả đã duyệt (APPROVED)` (không âm).
- **Thông báo Realtime**: Payload STOMP tối giản (`notificationId`, `type`, `referenceId`, `referenceUrl`, `title`, `message`, `createdAt`) — **không chứa PII**; chỉ đẩy sau DB `afterCommit`.

---

## 4. Ma trận kiểm thử tự động M4 (`src/test/java/com/utecommerce/m4/`)

| Test ID | Lớp kiểm thử | Nội dung xác minh |
| :--- | :--- | :--- |
| `M4-T01` | `ReviewServiceIntegrationTest` | Đánh giá đơn `DELIVERED` hợp lệ kèm sub-rating & ảnh |
| `M4-T02` / `T-REV-01` | `ReviewServiceIntegrationTest` | Từ chối đơn `PENDING_CONFIRMATION` và đơn của user khác |
| `M4-T03` | `ReviewServiceIntegrationTest` | Chặn đánh giá trùng cùng `(order, user, product)` |
| `M4-T04` | `ReviewServiceIntegrationTest` | Admin ẩn/hiện cập nhật ngay hiển thị công khai và điểm TB |
| `M4-T05` | `ReturnServiceIntegrationTest` | Kiểm tra ranh giới đúng ngày hạn đổi trả vs quá hạn 1 giây & quyền sở hữu |
| `M4-T06` | `ReturnServiceIntegrationTest` | Upload minh chứng thất bại không tạo `ReturnRequest` mồ côi |
| `M4-T07` / `T-WS-01` | `StompAuthorizationInterceptorTest` | User chỉ subscribe hàng đợi của chính mình, chặn subscribe user khác |
| `M4-T08` / `T-WS-01` | `StompAuthorizationInterceptorTest` | Chặn `ROLE_USER` / anonymous subscribe `/topic/admin/notifications` |
| `M4-T09` | `NotificationServiceIntegrationTest` | Lưu offline, đếm chưa đọc, đánh dấu đã đọc có kiểm tra owner |
| `M4-T10` / `T-WS-02` | `NotificationServiceIntegrationTest` | Chỉ đẩy STOMP sau `afterCommit`, rollback không gửi thông báo ma |
| `M4-T11` | `DashboardAndSecurityIntegrationTest` | Kiểm tra doanh thu thuần, biên ngày 7 ngày, trạng thái đơn, top SP, tồn kho thấp |
| `M4-T12` | `DashboardAndSecurityIntegrationTest` | Chặn `ROLE_USER` truy cập toàn bộ `/admin/**` & `/api/v1/admin/**` (403) + kiểm tra CSRF |

---

## 5. Nhánh Git & Thứ tự Merge Pull Request vào `develop`

Các tính năng M4 được tách thành 4 nhánh nhỏ theo quy ước mục `08.1` & `09.2` (mỗi nhánh đều đã build & pass test độc lập):

1. `feature/notification-realtime-stomp` (4 commits — nền tảng thông báo, STOMP bảo mật, chuông Header)
2. `feature/review-product-moderation` (4 commits — đánh giá đơn `DELIVERED`, upload ảnh, duyệt/ẩn/xóa)
3. `feature/admin-ops-returns` (4 commits — đổi trả hàng, minh chứng Cloudinary, hợp đồng M3)
4. `feature/admin-ops-dashboard` (4 commits — Dashboard Chart.js, dữ liệu demo local, tài liệu & test bảo mật)

> Khi merge lần lượt từng PR vào `develop` trên GitHub theo thứ tự 1 → 2 → 3 → 4, chọn **Create a merge commit** để các PR kế tiếp chỉ hiện đúng phần diff của riêng tính năng đó và không phát sinh xung đột.
