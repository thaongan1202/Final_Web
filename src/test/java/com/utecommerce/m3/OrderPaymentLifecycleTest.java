package com.utecommerce.m3;

import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.dto.payment.PaymentResult.Code;
import com.utecommerce.dto.shipper.ShipperStatisticsDTO;
import com.utecommerce.entity.*;
import com.utecommerce.service.OrderReturnFulfillmentContract;
import com.utecommerce.service.PaymentService;
import com.utecommerce.service.ShipperService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.util.UriComponentsBuilder;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrderPaymentLifecycleTest extends M3TestSupport {

    @Autowired PaymentService paymentService;
    @Autowired ShipperService shipperService;
    @Autowired OrderReturnFulfillmentContract fulfillmentContract;

    // ===== Vòng đời đơn =====

    @Test
    @DisplayName("M3-T10: Hủy đơn hoàn kho và voucher đúng một lần; đơn đã xác nhận khách không tự hủy được")
    void cancelRestoresOnce() {
        newVoucher("SAN10", null, Promotion.DiscountType.PERCENTAGE, 10, null, 5);
        cartService.addToCart(customer.getId(), variantA.getId(), 3);
        var request = request(PaymentMethod.COD);
        request.setVoucherCode("SAN10");
        Order order = orderService.placeOrder(customer.getId(), request).get(0);
        assertThat(stock(variantA)).isEqualTo(7);

        assertThatThrownBy(() -> orderService.cancelOrder(order.getId(), otherCustomer.getId(), "x")).isInstanceOf(BusinessException.class);
        orderService.cancelOrder(order.getId(), customer.getId(), "Đổi ý");
        assertThatThrownBy(() -> orderService.cancelOrder(order.getId(), customer.getId(), "x")).isInstanceOf(BusinessException.class);
        assertThat(stock(variantA)).isEqualTo(10);
        assertThat(usage("SAN10")).isZero();

        Order second = placeOrderA(1, PaymentMethod.COD);
        moveTo(second, admin, OrderStatus.CONFIRMED);
        assertThatThrownBy(() -> orderService.cancelOrder(second.getId(), customer.getId(), "x")).isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("M3-T11: Hủy một đơn trong nhóm chưa trả lượt voucher sàn; hủy hết mới trả")
    void platformVoucherReleasedWithLastOrder() {
        newVoucher("SAN10", null, Promotion.DiscountType.PERCENTAGE, 10, null, 5);
        cartService.addToCart(customer.getId(), variantA.getId(), 1);
        cartService.addToCart(customer.getId(), variantB.getId(), 1);
        var request = request(PaymentMethod.COD);
        request.setVoucherCode("SAN10");
        List<Order> orders = orderService.placeOrder(customer.getId(), request);

        orderService.cancelOrder(orders.get(0).getId(), customer.getId(), null);
        assertThat(usage("SAN10")).isEqualTo(1);
        orderService.cancelOrder(orders.get(1).getId(), customer.getId(), null);
        assertThat(usage("SAN10")).isZero();
    }

    @Test
    @DisplayName("M3-T12: Giao thành công ghi nhận COD, cộng ví Shop sau chiết khấu, tăng đã bán và ghi timeline")
    void deliverySettles() {
        Order order = deliver(placeOrderA(2, PaymentMethod.COD));

        assertThat(order.getStatus()).isEqualTo(OrderStatus.DELIVERED);
        assertThat(order.getPaymentStatus()).isEqualTo("PAID");
        assertThat(wallet(storeA)).isEqualByComparingTo("190000");
        assertThat(productRepository.findById(variantA.getProduct().getId()).orElseThrow().getSoldCount()).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject("select count(*) from order_status_histories where order_id = ?",
                Integer.class, order.getId())).isEqualTo(7); // 6 trạng thái + 1 lần phân công shipper

        ShipperStatisticsDTO stats = shipperService.getStatistics(shipper.getId());
        assertThat(stats.delivered()).isEqualTo(1);
        assertThat(stats.successRate()).isEqualTo(100.0);
        assertThat(stats.codCollected()).isEqualByComparingTo("220000");
        assertThatThrownBy(() -> moveTo(order, admin, OrderStatus.CANCELLED)).isInstanceOf(BusinessException.class);
    }

    @Test
    @DisplayName("M3-T13: Phân quyền chuyển trạng thái cho Vendor, Shipper, khách và không nhảy cóc")
    void transitionPermissions() {
        Order order = placeOrderA(1, PaymentMethod.COD);
        assertThatThrownBy(() -> moveTo(order, customer, OrderStatus.CONFIRMED)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> moveTo(order, storeB.getOwner(), OrderStatus.CONFIRMED)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> moveTo(order, shipper, OrderStatus.CONFIRMED)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> moveTo(order, admin, OrderStatus.DELIVERED)).isInstanceOf(BusinessException.class);
        moveTo(order, vendorA, OrderStatus.CONFIRMED, OrderStatus.READY_FOR_PICKUP);
        orderService.assignShipper(order.getId(), shipper.getId(), vendorA.getId());
        assertThatThrownBy(() -> moveTo(order, vendorA, OrderStatus.PICKED_UP)).isInstanceOf(BusinessException.class);
        User stranger = newUser("shipper2", Role.ROLE_SHIPPER);
        assertThatThrownBy(() -> moveTo(order, stranger, OrderStatus.PICKED_UP)).isInstanceOf(BusinessException.class);
        moveTo(order, shipper, OrderStatus.PICKED_UP);
        assertThat(reload(order).getStatus()).isEqualTo(OrderStatus.PICKED_UP);
    }

    @Test
    @DisplayName("M3-T14: Nhiều shipper cùng nhận một đơn thì chỉ một người được")
    void shipperClaimRace() throws Exception {
        Order order = placeOrderA(1, PaymentMethod.COD);
        moveTo(order, admin, OrderStatus.CONFIRMED, OrderStatus.READY_FOR_PICKUP);
        List<User> shippers = java.util.stream.IntStream.range(0, 5)
                .mapToObj(i -> newUser("racer" + i, Role.ROLE_SHIPPER)).toList();
        AtomicInteger success = new AtomicInteger();
        List<Throwable> unexpected = new CopyOnWriteArrayList<>();
        ExecutorService pool = Executors.newFixedThreadPool(5);
        try {
            shippers.forEach(s -> pool.submit(() -> {
                try {
                    shipperService.claimAndPickUp(order.getId(), s.getId());
                    success.incrementAndGet();
                } catch (BusinessException expected) {
                    // người khác đã nhận
                } catch (Throwable ex) {
                    unexpected.add(ex);
                }
            }));
        } finally {
            pool.shutdown();
        }
        assertThat(pool.awaitTermination(60, TimeUnit.SECONDS)).isTrue();
        assertThat(unexpected).isEmpty();
        assertThat(success.get()).isEqualTo(1);
        assertThat(reload(order).getStatus()).isEqualTo(OrderStatus.PICKED_UP);
    }

    @Test
    @DisplayName("M3-T15: Giao thất bại hoàn kho, không cộng ví Shop và tính vào thống kê shipper")
    void failedDelivery() {
        Order order = placeOrderA(2, PaymentMethod.COD);
        moveTo(order, admin, OrderStatus.CONFIRMED, OrderStatus.READY_FOR_PICKUP);
        shipperService.claimAndPickUp(order.getId(), shipper.getId());
        moveTo(order, shipper, OrderStatus.SHIPPED);
        assertThatThrownBy(() -> orderService.updateOrderStatus(order.getId(), OrderStatus.CANCELLED, shipper.getId(), " "))
                .isInstanceOf(BusinessException.class);
        moveTo(order, shipper, OrderStatus.CANCELLED);

        assertThat(stock(variantA)).isEqualTo(10);
        assertThat(wallet(storeA)).isEqualByComparingTo("0");
        assertThat(shipperService.getStatistics(shipper.getId()).failed()).isEqualTo(1);
    }

    @Test
    @DisplayName("M3-T16: Duyệt trả hàng (hợp đồng M3-M4) chuyển đơn RETURNED và hoàn kho đúng một lần")
    void returnContract() {
        Order order = placeOrderA(2, PaymentMethod.COD);
        assertThatThrownBy(() -> fulfillmentContract.onReturnApproved(order.getId(), 1L, BigDecimal.ONE, admin.getId()))
                .isInstanceOf(BusinessException.class);
        deliver(order);
        assertThat(stock(variantA)).isEqualTo(8);

        fulfillmentContract.onReturnApproved(order.getId(), 1L, order.getTotalAmount(), admin.getId());
        fulfillmentContract.onReturnApproved(order.getId(), 1L, order.getTotalAmount(), admin.getId());

        assertThat(reload(order).getStatus()).isEqualTo(OrderStatus.RETURNED);
        assertThat(reload(order).getPaymentStatus()).isEqualTo("REFUNDED");
        assertThat(stock(variantA)).isEqualTo(10);
    }

    // ===== Thanh toán online =====

    @Test
    @DisplayName("M3-T17: VNPAY callback ghi nhận tiền một lần; sai chữ ký hoặc sai số tiền không đổi đơn")
    void vnpayCallback() {
        Order order = placeOrderA(1, PaymentMethod.VNPAY);
        assertThatThrownBy(() -> moveTo(order, admin, OrderStatus.CONFIRMED)).isInstanceOf(BusinessException.class);
        String ref = startVnpay(order);

        Map<String, String> forged = vnpay(ref, 120000, "00");
        forged.put("vnp_SecureHash", "00" + forged.get("vnp_SecureHash").substring(2) + "x");
        assertThat(paymentService.handleCallback(PaymentMethod.VNPAY, forged).code()).isEqualTo(Code.INVALID_SIGNATURE);
        assertThat(paymentService.handleCallback(PaymentMethod.VNPAY, vnpay(ref, 1000, "00")).code()).isEqualTo(Code.INVALID_AMOUNT);
        assertThat(paymentService.handleCallback(PaymentMethod.VNPAY, vnpay("KHONGCO", 120000, "00")).code()).isEqualTo(Code.NOT_FOUND);
        assertThat(reload(order).getPaymentStatus()).isEqualTo("UNPAID");

        assertThat(paymentService.handleCallback(PaymentMethod.VNPAY, vnpay(ref, 120000, "00")).code()).isEqualTo(Code.PAID);
        assertThat(paymentService.handleCallback(PaymentMethod.VNPAY, vnpay(ref, 120000, "00")).code()).isEqualTo(Code.ALREADY_PAID);
        assertThat(reload(order).getPaymentStatus()).isEqualTo("PAID");
        assertThat(wallet(customer)).isEqualByComparingTo("0");
        moveTo(order, admin, OrderStatus.CONFIRMED);
    }

    @Test
    @DisplayName("M3-T18: Thanh toán thất bại vẫn trả lại được bằng giao dịch mới; hủy đơn đã trả thì hoàn ví")
    void retryThenCancelRefundsWallet() {
        Order order = placeOrderA(1, PaymentMethod.VNPAY);
        String first = startVnpay(order);
        assertThat(paymentService.handleCallback(PaymentMethod.VNPAY, vnpay(first, 120000, "24")).code()).isEqualTo(Code.FAILED);
        String second = startVnpay(order);
        assertThat(second).isNotEqualTo(first);
        assertThat(paymentService.handleCallback(PaymentMethod.VNPAY, vnpay(second, 120000, "00")).code()).isEqualTo(Code.PAID);

        orderService.cancelOrder(order.getId(), customer.getId(), "Đổi ý");
        assertThat(wallet(customer)).isEqualByComparingTo("120000");
        assertThat(reload(order).getPaymentStatus()).isEqualTo("REFUNDED");
    }

    @Test
    @DisplayName("M3-T19: Đơn quá hạn tự hủy; tiền về trễ sau khi hủy được hoàn vào ví khách")
    void latePaymentAfterAutoCancel() {
        Order order = placeOrderA(1, PaymentMethod.VNPAY);
        String ref = startVnpay(order);
        orderService.cancelIfStillUnpaid(order.getId());
        assertThat(reload(order).getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(stock(variantA)).isEqualTo(10);

        paymentService.handleCallback(PaymentMethod.VNPAY, vnpay(ref, 120000, "00"));
        assertThat(wallet(customer)).isEqualByComparingTo("120000");
        assertThat(reload(order).getStatus()).isEqualTo(OrderStatus.CANCELLED);
    }

    @Test
    @DisplayName("M3-T20: Đơn đã trả tiền không bị tự hủy")
    void paidOrderIsNotAutoCancelled() {
        Order order = placeOrderA(1, PaymentMethod.VNPAY);
        paymentService.handleCallback(PaymentMethod.VNPAY, vnpay(startVnpay(order), 120000, "00"));
        orderService.cancelIfStillUnpaid(order.getId());
        assertThat(reload(order).getStatus()).isEqualTo(OrderStatus.PENDING_CONFIRMATION);
    }

    @Test
    @DisplayName("M3-T21: Đổi VNPAY sang COD cho cả nhóm đơn; tiền VNPAY về trễ được hoàn vào ví, không tính là đã trả COD")
    void switchToCod() {
        cartService.addToCart(customer.getId(), variantA.getId(), 1);
        cartService.addToCart(customer.getId(), variantB.getId(), 1);
        List<Order> orders = orderService.placeOrder(customer.getId(), request(PaymentMethod.VNPAY));
        Order order = orders.get(0);
        String group = order.getOrderGroupCode();
        String url = paymentService.startOnlinePayment(customer.getId(), group, "127.0.0.1");
        String ref = UriComponentsBuilder.fromUriString(url).build().getQueryParams().getFirst("vnp_TxnRef");
        assertThat(paymentService.getSwitchableMethods(reload(order))).containsExactly(PaymentMethod.COD);

        assertThatThrownBy(() -> paymentService.switchPaymentMethod(otherCustomer.getId(), group, PaymentMethod.COD))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> paymentService.switchPaymentMethod(customer.getId(), group, PaymentMethod.MOMO))
                .isInstanceOf(BusinessException.class);
        paymentService.switchPaymentMethod(customer.getId(), group, PaymentMethod.COD);
        assertThat(orders).allSatisfy(o -> assertThat(reload(o).getPaymentMethod()).isEqualTo("COD"));
        assertThat(paymentService.getSwitchableMethods(reload(order))).isEmpty();
        assertThatThrownBy(() -> paymentService.switchPaymentMethod(customer.getId(), group, PaymentMethod.VNPAY))
                .isInstanceOf(BusinessException.class);

        BigDecimal total = orders.stream().map(Order::getTotalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(paymentService.handleCallback(PaymentMethod.VNPAY, vnpay(ref, total.longValue(), "00")).code()).isEqualTo(Code.PAID);
        assertThat(wallet(customer)).isEqualByComparingTo(total);
        assertThat(reload(order).getPaymentStatus()).isEqualTo("UNPAID");

        orderService.cancelIfStillUnpaid(order.getId());
        assertThat(reload(order).getStatus()).isEqualTo(OrderStatus.PENDING_CONFIRMATION);
        assertThat(reload(deliver(order)).getPaymentStatus()).isEqualTo("PAID");
    }

    @Test
    @DisplayName("M3-T26: Đơn MoMo cũ không thanh toán tiếp được nhưng đổi sang COD hoặc VNPAY được; đơn mới không chọn được MoMo")
    void legacyMomoOrder() {
        Order order = placeOrderA(1, PaymentMethod.VNPAY);
        jdbcTemplate.update("update orders set payment_method = 'MOMO' where id = ?", order.getId());
        assertThat(paymentService.getSwitchableMethods(reload(order))).containsExactly(PaymentMethod.COD, PaymentMethod.VNPAY);
        assertThatThrownBy(() -> paymentService.startOnlinePayment(customer.getId(), order.getOrderGroupCode(), "127.0.0.1"))
                .isInstanceOf(BusinessException.class);
        paymentService.switchPaymentMethod(customer.getId(), order.getOrderGroupCode(), PaymentMethod.VNPAY);
        assertThat(paymentService.handleCallback(PaymentMethod.VNPAY, vnpay(startVnpay(order), 120000, "00")).code()).isEqualTo(Code.PAID);
        assertThat(reload(order).getPaymentStatus()).isEqualTo("PAID");

        assertThatThrownBy(() -> placeOrderA(1, PaymentMethod.MOMO)).isInstanceOf(BusinessException.class);
    }

    private String startVnpay(Order order) {
        String url = paymentService.startOnlinePayment(customer.getId(), order.getOrderGroupCode(), "127.0.0.1");
        var params = UriComponentsBuilder.fromUriString(url).build().getQueryParams();
        Map<String, String> decoded = new HashMap<>();
        params.toSingleValueMap().forEach((k, v) -> decoded.put(k, URLDecoder.decode(v, StandardCharsets.UTF_8)));
        String hash = decoded.remove("vnp_SecureHash");
        assertThat(hash).isEqualTo(vnpayHash(decoded));
        assertThat(decoded.get("vnp_Amount")).isEqualTo("12000000");
        return decoded.get("vnp_TxnRef");
    }

    static Map<String, String> vnpay(String ref, long amount, String responseCode) {
        Map<String, String> params = new HashMap<>(Map.of(
                "vnp_TxnRef", ref, "vnp_Amount", String.valueOf(amount * 100), "vnp_ResponseCode", responseCode,
                "vnp_TransactionStatus", responseCode, "vnp_TransactionNo", "14000001", "vnp_OrderInfo", "Thanh toan don hang"));
        params.put("vnp_SecureHash", vnpayHash(params));
        return params;
    }

    private static String vnpayHash(Map<String, String> params) {
        String raw = new TreeMap<>(params).entrySet().stream()
                .map(e -> e.getKey() + "=" + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
        return hmac("HmacSHA512", VNPAY_SECRET, raw);
    }

    private static String hmac(String algorithm, String key, String data) {
        try {
            Mac mac = Mac.getInstance(algorithm);
            mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), algorithm));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}
