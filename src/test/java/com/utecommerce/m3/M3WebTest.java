package com.utecommerce.m3;

import com.utecommerce.entity.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class M3WebTest extends M3TestSupport {

    @Autowired WebApplicationContext context;
    MockMvc mvc;

    @BeforeEach
    void setUpMvc() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    private static RequestPostProcessor as(User user) {
        return user(user.getEmail()).roles(user.getRole().name().substring("ROLE_".length()));
    }

    @Test
    @DisplayName("M3-T22: Luồng mua hàng qua giao diện: giỏ, checkout, voucher, đặt hàng, chi tiết, hủy")
    void shoppingFlow() throws Exception {
        newVoucher("SHOPA10", storeA, Promotion.DiscountType.PERCENTAGE, 10, null, 5);
        mvc.perform(get("/cart").with(as(customer))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Giỏ hàng đang trống")));
        cartService.addToCart(customer.getId(), variantA.getId(), 1);
        cartService.addToCart(customer.getId(), variantB.getId(), 1);

        mvc.perform(get("/cart").with(as(customer))).andExpect(status().isOk())
                .andExpect(content().string(containsString(storeA.getName())))
                .andExpect(content().string(containsString(storeB.getName())));
        mvc.perform(get("/checkout").with(as(customer))).andExpect(status().isOk())
                .andExpect(view().name("client/checkout"))
                .andExpect(content().string(containsString("VNPAY")))
                .andExpect(content().string(not(containsString("MoMo"))));
        mvc.perform(post("/checkout/preview").with(as(customer)).with(csrf())
                        .param("carrierId", carrier.getId().toString())
                        .param("shopVoucherCodes[" + storeA.getId() + "]", "shopa10")
                        .param("voucherCode", "KHONGCO"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Đã áp dụng SHOPA10")))
                .andExpect(content().string(containsString("KHONGCO không tồn tại")));
        mvc.perform(post("/checkout").with(as(customer)).with(csrf())
                        .param("recipientName", "A").param("recipientPhone", "123").param("shippingAddress", "")
                        .param("carrierId", carrier.getId().toString()).param("paymentMethod", "COD"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Số điện thoại không hợp lệ")))
                .andExpect(content().string(containsString("Vui lòng nhập địa chỉ giao hàng")));
        assertThat(orderRepository.count()).isZero();

        mvc.perform(post("/checkout").with(as(customer)).with(csrf())
                        .param("recipientName", "A").param("recipientPhone", "0912345678").param("shippingAddress", "Số 1 VVN")
                        .param("carrierId", carrier.getId().toString()).param("paymentMethod", "COD")
                        .param("shopVoucherCodes[" + storeA.getId() + "]", "SHOPA10").param("expectedTotal", "180000"))
                .andExpect(redirectedUrl("/orders"));
        List<Order> orders = orderRepository.findAll();
        assertThat(orders).hasSize(2);
        String code = orders.get(0).getOrderCode();
        mvc.perform(get("/orders").with(as(customer))).andExpect(status().isOk())
                .andExpect(content().string(containsString(code)));
        mvc.perform(get("/orders/" + code).with(as(customer))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Khách đặt hàng")));
        mvc.perform(get("/orders/" + code).with(as(otherCustomer))).andExpect(status().isNotFound());
        mvc.perform(post("/orders/" + code + "/cancel").with(as(customer)).with(csrf()))
                .andExpect(redirectedUrl("/orders/" + code)).andExpect(flash().attributeExists("successMessage"));
    }

    @Test
    @DisplayName("M3-T23: Trang admin và shipper hiển thị, xử lý đơn từ xác nhận đến giao xong")
    void adminAndShipperPages() throws Exception {
        Order order = placeOrderA(1, PaymentMethod.COD);
        String admin1 = "/admin/orders/" + order.getId();
        mvc.perform(get("/admin/orders").param("keyword", order.getOrderCode()).param("status", "PENDING_CONFIRMATION").with(as(admin)))
                .andExpect(status().isOk()).andExpect(content().string(containsString(order.getOrderCode())));
        mvc.perform(get(admin1).with(as(admin))).andExpect(status().isOk());
        for (String s : List.of("CONFIRMED", "READY_FOR_PICKUP")) {
            mvc.perform(post(admin1 + "/status").param("status", s).with(as(admin)).with(csrf()))
                    .andExpect(flash().attributeExists("successMessage"));
            mvc.perform(get(admin1).with(as(admin))).andExpect(status().isOk());
        }
        mvc.perform(get("/shipper/orders").param("tab", "POOL").with(as(shipper))).andExpect(status().isOk())
                .andExpect(content().string(containsString(order.getOrderCode())))
                .andExpect(content().string(not(containsString("Nguyễn Văn A"))));
        mvc.perform(post("/shipper/orders/" + order.getId() + "/claim").with(as(shipper)).with(csrf()))
                .andExpect(flash().attributeExists("successMessage"));
        mvc.perform(get("/shipper/orders").param("tab", "DELIVERING").with(as(shipper))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Bắt đầu giao")));
        for (String s : List.of("SHIPPED", "DELIVERED")) {
            mvc.perform(post("/shipper/orders/" + order.getId() + "/status").param("status", s).with(as(shipper)).with(csrf()))
                    .andExpect(flash().attributeExists("successMessage"));
        }
        mvc.perform(get("/shipper/statistics").with(as(shipper))).andExpect(status().isOk())
                .andExpect(content().string(containsString("120.000đ")));
        mvc.perform(get("/orders/" + order.getOrderCode()).with(as(customer))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Yêu cầu đổi trả")));
    }

    @Test
    @DisplayName("M3-T24: Chặn sai vai trò, thiếu CSRF; IPN không cần đăng nhập nhưng phải đúng chữ ký")
    void security() throws Exception {
        mvc.perform(get("/admin/orders").with(as(customer))).andExpect(status().isForbidden());
        mvc.perform(get("/shipper/orders").with(as(customer))).andExpect(status().isForbidden());
        mvc.perform(get("/orders")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/checkout")).andExpect(status().is3xxRedirection());
        mvc.perform(post("/cart/clear").with(as(customer))).andExpect(status().isForbidden());

        mvc.perform(get("/api/v1/payments/vnpay-ipn").param("vnp_TxnRef", "x")).andExpect(status().isOk())
                .andExpect(jsonPath("$.RspCode").value("97"));
        var ok = get("/api/v1/payments/vnpay-ipn");
        OrderPaymentLifecycleTest.vnpay("KHONGCO", 1000, "00").forEach(ok::param);
        mvc.perform(ok).andExpect(jsonPath("$.RspCode").value("01"));
        mvc.perform(get("/payment/vnpay-return").param("vnp_TxnRef", "x").with(as(customer))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Không xác minh được giao dịch")));
    }

    @Test
    @DisplayName("M3-T25: Đơn online chưa trả tiền có nút thanh toán lại, chuyển đến VNPAY")
    void onlineOrderPages() throws Exception {
        Order order = placeOrderA(1, PaymentMethod.VNPAY);
        mvc.perform(get("/orders/" + order.getOrderCode()).with(as(customer))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Thanh toán ngay")));
        mvc.perform(post("/orders/" + order.getOrderCode() + "/pay").with(as(customer)).with(csrf()))
                .andExpect(redirectedUrlPattern("https://sandbox.vnpayment.vn/paymentv2/vpcpay.html?*"));
        mvc.perform(get("/admin/orders/" + order.getId()).with(as(admin))).andExpect(status().isOk());

        // Khách hủy trên VNPAY: trang kết quả gợi ý đổi phương thức
        String ref = paymentRepository.findByOrderGroupCodeOrderByCreatedAtDesc(order.getOrderGroupCode()).get(0).getTransactionRef();
        var failed = get("/payment/vnpay-return").with(as(customer));
        OrderPaymentLifecycleTest.vnpay(ref, 120000, "24").forEach(failed::param);
        mvc.perform(failed).andExpect(status().isOk())
                .andExpect(content().string(containsString("Thanh toán chưa thành công")))
                .andExpect(content().string(containsString("Đổi sang Thanh toán khi nhận hàng (COD)")));
        mvc.perform(post("/orders/" + order.getOrderCode() + "/payment-method").param("method", "COD")
                        .with(as(customer)).with(csrf()))
                .andExpect(redirectedUrl("/orders/" + order.getOrderCode())).andExpect(flash().attributeExists("successMessage"));
        mvc.perform(get("/orders/" + order.getOrderCode()).with(as(customer))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Đổi phương thức thanh toán từ VNPAY sang COD")))
                .andExpect(content().string(not(containsString("Thanh toán ngay"))));
    }

    @Test
    @DisplayName("M3-T27: Trang đơn MoMo cũ không còn nút thanh toán ngay mà mời đổi sang COD hoặc VNPAY")
    void legacyMomoOrderPage() throws Exception {
        Order order = placeOrderA(1, PaymentMethod.VNPAY);
        jdbcTemplate.update("update orders set payment_method = 'MOMO' where id = ?", order.getId());
        mvc.perform(get("/orders/" + order.getOrderCode()).with(as(customer))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Ví MoMo hiện không dùng được")))
                .andExpect(content().string(containsString("Đổi sang Thanh toán khi nhận hàng (COD)")))
                .andExpect(content().string(not(containsString("Thanh toán ngay"))));
        mvc.perform(post("/orders/" + order.getOrderCode() + "/payment-method").param("method", "VNPAY")
                        .with(as(customer)).with(csrf()))
                .andExpect(redirectedUrlPattern("https://sandbox.vnpayment.vn/paymentv2/vpcpay.html?*"));
    }
}
