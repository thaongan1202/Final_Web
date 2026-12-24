package com.utecommerce.m3;

import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.dto.cart.CartDTO;
import com.utecommerce.dto.order.CheckoutQuoteDTO;
import com.utecommerce.dto.order.CheckoutRequest;
import com.utecommerce.entity.*;
import com.utecommerce.service.CheckoutPricingService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CartCheckoutIntegrationTest extends M3TestSupport {

    @Autowired CheckoutPricingService pricingService;

    @Test
    @DisplayName("M3-T01: Giỏ hàng cộng dồn số lượng, gom theo Shop, chặn số lượng sai và vượt tồn")
    void cartMergesGroupsAndValidates() {
        Long userId = customer.getId();
        cartService.addToCart(userId, variantA.getId(), 1);
        cartService.addToCart(userId, variantA.getId(), 2);
        CartDTO cart = cartService.addToCart(userId, variantB.getId(), 1);

        assertThat(cart.getItems()).hasSize(2);
        assertThat(cart.getGroups()).hasSize(2);
        assertThat(cart.getTotalQuantity()).isEqualTo(4);
        assertThat(cart.getTotalAmount()).isEqualByComparingTo("350000");
        assertThat(cartService.countItems(userId)).isEqualTo(4);

        assertThatThrownBy(() -> cartService.addToCart(userId, variantA.getId(), 8)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> cartService.addToCart(userId, variantA.getId(), 0)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> cartService.addToCart(userId, variantA.getId(), -1)).isInstanceOf(BusinessException.class);
        assertThat(cartService.countItems(userId)).isEqualTo(4);
    }

    @Test
    @DisplayName("M3-T02: Không sửa hoặc xóa được dòng giỏ hàng của người khác")
    void cartItemOwnership() {
        Long itemId = cartService.addToCart(customer.getId(), variantA.getId(), 1).getItems().get(0).getId();

        assertThatThrownBy(() -> cartService.updateQuantity(otherCustomer.getId(), itemId, 5)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> cartService.removeFromCart(otherCustomer.getId(), itemId)).isInstanceOf(BusinessException.class);
        assertThat(cartService.countItems(customer.getId())).isEqualTo(1);
    }

    @Test
    @DisplayName("M3-T03: Giỏ 2 Shop tách 2 đơn, voucher 2 tầng phân bổ đúng, chiết khấu tính trên doanh thu Shop")
    void multiShopCheckout() {
        newVoucher("SHOPA10", storeA, Promotion.DiscountType.PERCENTAGE, 10, null, 5);
        newVoucher("SAN30K", null, Promotion.DiscountType.FIXED_AMOUNT, null, "30000", 5);
        cartService.addToCart(customer.getId(), variantA.getId(), 2); // 200.000 - 20.000 = 180.000
        cartService.addToCart(customer.getId(), variantB.getId(), 2); // 100.000
        CheckoutRequest request = request(PaymentMethod.COD);
        request.setVoucherCode("san30k");
        request.setShopVoucherCodes(Map.of(storeA.getId(), "SHOPA10"));

        List<Order> orders = orderService.placeOrder(customer.getId(), request);

        assertThat(orders).hasSize(2);
        assertThat(orders).extracting(Order::getOrderGroupCode).containsOnly(orders.get(0).getOrderGroupCode());
        Order a = orders.stream().filter(o -> o.getStore().getId().equals(storeA.getId())).findFirst().orElseThrow();
        Order b = orders.stream().filter(o -> o.getStore().getId().equals(storeB.getId())).findFirst().orElseThrow();
        // 30.000 chia theo 180.000 : 100.000, làm tròn vẫn đủ 30.000
        assertThat(a.getDiscountAmount().add(b.getDiscountAmount())).isEqualByComparingTo("50000");
        assertThat(a.getTotalAmount().add(b.getTotalAmount())).isEqualByComparingTo("290000");
        assertThat(a.getCommissionAmount()).isEqualByComparingTo("9000");
        assertThat(a.getStoreNetAmount()).isEqualByComparingTo("171000");
        assertThat(b.getCommissionAmount()).isEqualByComparingTo("0");
        assertThat(b.getStoreNetAmount()).isEqualByComparingTo("100000");

        assertThat(stock(variantA)).isEqualTo(8);
        assertThat(stock(variantB)).isEqualTo(8);
        assertThat(usage("SHOPA10")).isEqualTo(1);
        assertThat(usage("SAN30K")).isEqualTo(1);
        assertThat(cartService.countItems(customer.getId())).isZero();
        assertThat(paymentRepository.count()).isEqualTo(2);
    }

    @Test
    @DisplayName("M3-T04: Đơn giữ snapshot tên và giá dù sản phẩm đổi sau khi đặt")
    void orderKeepsSnapshot() {
        Order order = placeOrderA(1, PaymentMethod.COD);
        jdbcTemplate.update("update products set name = 'Tên mới' where id = ?", variantA.getProduct().getId());
        jdbcTemplate.update("update product_variants set price = 999000 where id = ?", variantA.getId());

        Map<String, Object> item = jdbcTemplate.queryForMap(
                "select product_name_snapshot, unit_price from order_items where order_id = ?", order.getId());
        assertThat(item.get("PRODUCT_NAME_SNAPSHOT")).isEqualTo("Áo A " + uid);
        assertThat((BigDecimal) item.get("UNIT_PRICE")).isEqualByComparingTo("100000");
    }

    @Test
    @DisplayName("M3-T05: Một sản phẩm hết hàng thì cả lần đặt bị hủy, kho và giỏ giữ nguyên")
    void insufficientStockRollsBackEverything() {
        newVoucher("SAN10", null, Promotion.DiscountType.PERCENTAGE, 10, null, 5);
        cartService.addToCart(customer.getId(), variantA.getId(), 2);
        cartService.addToCart(customer.getId(), variantB.getId(), 5);
        jdbcTemplate.update("update product_variants set stock_quantity = 1 where id = ?", variantB.getId());
        CheckoutRequest request = request(PaymentMethod.COD);
        request.setVoucherCode("SAN10");

        assertThatThrownBy(() -> orderService.placeOrder(customer.getId(), request)).isInstanceOf(BusinessException.class);

        assertThat(orderRepository.count()).isZero();
        assertThat(stock(variantA)).isEqualTo(10);
        assertThat(usage("SAN10")).isZero();
        assertThat(cartService.countItems(customer.getId())).isEqualTo(7);
    }

    @Test
    @DisplayName("M3-T06: 8 khách cùng mua, kho còn 3 thì chỉ 3 đơn thành công")
    void concurrentCheckoutNeverOversells() throws Exception {
        jdbcTemplate.update("update product_variants set stock_quantity = 3 where id = ?", variantA.getId());
        List<User> buyers = java.util.stream.IntStream.range(0, 8)
                .mapToObj(i -> newUser("buyer" + i, Role.ROLE_USER)).toList();
        buyers.forEach(b -> cartService.addToCart(b.getId(), variantA.getId(), 1));

        AtomicInteger success = new AtomicInteger();
        List<Throwable> unexpected = new CopyOnWriteArrayList<>();
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            for (User buyer : buyers) {
                pool.submit(() -> {
                    try {
                        start.await();
                        orderService.placeOrder(buyer.getId(), request(PaymentMethod.COD));
                        success.incrementAndGet();
                    } catch (BusinessException expected) {
                        // hết hàng
                    } catch (Throwable ex) {
                        unexpected.add(ex);
                    }
                });
            }
            start.countDown();
        } finally {
            pool.shutdown();
        }
        assertThat(pool.awaitTermination(60, TimeUnit.SECONDS)).isTrue();

        assertThat(unexpected).isEmpty();
        assertThat(success.get()).isEqualTo(3);
        assertThat(stock(variantA)).isZero();
        assertThat(orderRepository.count()).isEqualTo(3);
    }

    @Test
    @DisplayName("M3-T07: Giá đổi sau khi khách xem thì không đặt được với tổng tiền cũ")
    void priceChangeGuard() {
        cartService.addToCart(customer.getId(), variantA.getId(), 1);
        CheckoutRequest request = request(PaymentMethod.COD);
        request.setExpectedTotal(new BigDecimal("120000"));
        jdbcTemplate.update("update product_variants set price = 150000 where id = ?", variantA.getId());

        assertThatThrownBy(() -> orderService.placeOrder(customer.getId(), request)).isInstanceOf(BusinessException.class);
        request.setExpectedTotal(new BigDecimal("170000"));
        assertThat(orderService.placeOrder(customer.getId(), request).get(0).getTotalAmount()).isEqualByComparingTo("170000");
    }

    @Test
    @DisplayName("M3-T08: Voucher sai Shop, hết hạn, hết lượt, chưa đủ tối thiểu đều bị từ chối")
    void voucherRules() {
        newVoucher("SHOPB", storeB, Promotion.DiscountType.PERCENTAGE, 10, null, null);
        Promotion expired = newVoucher("HETHAN", null, Promotion.DiscountType.PERCENTAGE, 10, null, null);
        expired.setEndsAt(java.time.LocalDateTime.now().minusHours(1));
        promotionRepository.save(expired);
        newVoucher("HETLUOT", null, Promotion.DiscountType.PERCENTAGE, 10, null, 0);
        Promotion minimum = newVoucher("TOITHIEU", null, Promotion.DiscountType.PERCENTAGE, 10, null, null);
        minimum.setMinOrderAmount(new BigDecimal("500000"));
        promotionRepository.save(minimum);
        cartService.addToCart(customer.getId(), variantA.getId(), 1);

        for (String code : List.of("SHOPB", "HETHAN", "HETLUOT", "TOITHIEU", "KHONGCO")) {
            CheckoutRequest request = request(PaymentMethod.COD);
            request.setVoucherCode(code);
            CheckoutQuoteDTO quote = pricingService.preview(customer.getId(), request);
            assertThat(quote.getPlatformVoucherError()).as(code).isNotBlank();
            assertThat(quote.getDiscount()).as(code).isEqualByComparingTo("0");
            assertThatThrownBy(() -> orderService.placeOrder(customer.getId(), request)).as(code)
                    .isInstanceOf(BusinessException.class);
        }
        CheckoutRequest wrongShop = request(PaymentMethod.COD);
        wrongShop.setShopVoucherCodes(Map.of(storeA.getId(), "SHOPB"));
        assertThatThrownBy(() -> orderService.placeOrder(customer.getId(), wrongShop)).isInstanceOf(BusinessException.class);
        assertThat(orderRepository.count()).isZero();
    }

    @Test
    @DisplayName("M3-T09: Voucher freeship không giảm quá phí ship; giảm giá không làm tổng tiền âm")
    void discountIsCapped() {
        newVoucher("SHIP50K", null, Promotion.DiscountType.SHIPPING_DISCOUNT, null, "50000", null);
        newVoucher("A999K", storeA, Promotion.DiscountType.FIXED_AMOUNT, null, "999000", null);
        cartService.addToCart(customer.getId(), variantA.getId(), 1);
        CheckoutRequest request = request(PaymentMethod.COD);
        request.setVoucherCode("SHIP50K");
        request.setShopVoucherCodes(Map.of(storeA.getId(), "A999K"));

        CheckoutQuoteDTO quote = pricingService.quoteForOrder(customer.getId(), request);
        assertThat(quote.getShippingDiscount()).isEqualByComparingTo("20000");
        assertThat(quote.getDiscount()).isEqualByComparingTo("100000");
        assertThat(quote.getTotal()).isEqualByComparingTo("0");
    }
}
