# M3 - Giỏ hàng, Đơn hàng, Thanh toán, Shipper

## Chức năng và đường dẫn

| Đối tượng | Đường dẫn | Chức năng |
|---|---|---|
| Khách | `/cart` | Giỏ hàng gom theo Shop, sửa số lượng, xóa |
| Khách | `/checkout` | Địa chỉ, nhà vận chuyển, voucher Shop và voucher sàn, COD/VNPAY |
| Khách | `/orders`, `/orders/{mã đơn}` | Lọc theo tab, lịch sử trạng thái, hủy đơn, thanh toán lại, đổi phương thức khi thanh toán online không được |
| Admin/Manager | `/admin/orders`, `/admin/orders/{id}` | Tìm, lọc, chuyển trạng thái, phân công shipper, hủy |
| Shipper | `/shipper/orders`, `/shipper/statistics` | Nhận đơn từ kho chung, cập nhật giao hàng, thống kê |
| Cổng thanh toán | `GET /api/v1/payments/vnpay-ipn` | Nhận kết quả thanh toán, xác thực bằng chữ ký HMAC |

## Quy tắc nghiệp vụ

- Giỏ có nhiều Shop thì tách mỗi Shop một đơn, chung `orderGroupCode`. Phí ship tính riêng cho từng đơn.
- Voucher: tối đa 1 mã mỗi Shop (Shop chịu) và 1 mã toàn sàn (sàn chịu, chia theo tỷ lệ cho các đơn).
- Chiết khấu sàn = % gói chiết khấu của Shop x (tiền hàng - voucher Shop).
- Server luôn tự tính lại giá. Nếu tổng khác số khách đã xem thì yêu cầu kiểm tra lại.
- Kho bị trừ khi đặt đơn và được hoàn khi hủy, giao thất bại hoặc trả hàng.
- Đơn online chỉ được xác nhận sau khi đã trả tiền; quá `utecommerce.order.unpaid-timeout-minutes` (mặc định 30 phút) thì tự hủy.
- Khi thanh toán online không được, khách đổi phương thức cho cả nhóm đơn. Tiền của cổng cũ về sau khi đã đổi thì được hoàn vào ví khách.
- Hủy đơn đã trả online: hoàn tiền vào ví khách. Giao thành công: cộng ví Shop phần còn lại sau chiết khấu.

Luồng trạng thái:

```text
PENDING_CONFIRMATION -> CONFIRMED -> (PROCESSING) -> READY_FOR_PICKUP -> PICKED_UP -> SHIPPED -> DELIVERED -> RETURNED
Hủy được từ PENDING_CONFIRMATION đến READY_FOR_PICKUP; SHIPPED -> CANCELLED là giao thất bại.
```

## Điểm nối cho thành viên khác

- M2 (`/vendor/orders`): dùng `OrderService.updateOrderStatus`, `getAllowedTransitions`, `assignShipper`. Quyền chủ Shop đã được kiểm tra bên trong.
- M4 (đổi trả): `OrderReturnFulfillmentService` cài đặt `OrderReturnFulfillmentContract`, đổi đơn thành RETURNED và hoàn kho.

## Cấu hình thanh toán

Điền khóa sandbox của VNPAY vào `application-secret.yml` (theo `application-secret.example.yml`). Khi chưa điền, checkout chỉ cho chọn COD.
IPN không gọi được vào `localhost`, nên Return URL cũng ghi nhận kết quả sau khi kiểm tra chữ ký. Muốn thử IPN thật thì cần tunnel như ngrok.

## Test

`mvn test -Dtest="com.utecommerce.m3.*Test"` chạy 27 test M3-T01 đến M3-T27.
