package com.utecommerce.m3;

import com.utecommerce.config.M4DemoDataInitializer;
import com.utecommerce.entity.Order;
import com.utecommerce.entity.OrderStatus;
import com.utecommerce.entity.OrderStatusHistory;
import com.utecommerce.entity.Product;
import com.utecommerce.entity.Promotion;
import com.utecommerce.entity.Review;
import com.utecommerce.entity.ReviewStatus;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.AutowireCapableBeanFactory;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** M3-04 đến M3-07. Chạy trên database riêng và rollback để dữ liệu mẫu không lẫn sang test khác. */
@AutoConfigureMockMvc
@Transactional
@TestPropertySource(properties =
        "spring.datasource.url=jdbc:h2:mem:m3demo-test;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE")
class DemoDataConsistencyTest extends M3TestSupport {

    @Autowired AutowireCapableBeanFactory beanFactory;
    @Autowired EntityManager entityManager;
    @Autowired MockMvc mockMvc;

    private M4DemoDataInitializer initializer;

    @BeforeEach
    void createInitializer() {
        initializer = beanFactory.createBean(M4DemoDataInitializer.class);
    }

    private void seed() {
        initializer.seedDemoData();
        entityManager.flush();
        entityManager.clear();
    }

    private Order sample(String code) {
        return orderRepository.findByOrderCode(code).orElseThrow();
    }

    private List<OrderStatus> steps(Order order) {
        return order.getStatusHistory().stream().map(OrderStatusHistory::getToStatus).toList();
    }

    @Test
    @DisplayName("M3-04: đơn mẫu mới có lịch sử khớp với trạng thái hiện tại")
    void newSampleOrdersHaveHistory() {
        seed();
        assertThat(steps(sample("UTE-2026-0001"))).containsExactly(
                OrderStatus.PENDING_CONFIRMATION, OrderStatus.CONFIRMED, OrderStatus.READY_FOR_PICKUP,
                OrderStatus.PICKED_UP, OrderStatus.SHIPPED, OrderStatus.DELIVERED);
        assertThat(steps(sample("UTE-2026-0003"))).containsExactly(OrderStatus.PENDING_CONFIRMATION);
        assertThat(steps(sample("UTE-2026-0004"))).endsWith(OrderStatus.SHIPPED).hasSize(5);
    }

    @Test
    @DisplayName("M3-04: đơn mẫu cũ trong database được bổ sung đúng 1 lần, giờ lấy theo giờ đặt đơn")
    void oldSampleOrdersAreBackfilledOnce() {
        seed();
        LocalDateTime orderedAt = LocalDateTime.of(2026, 12, 26, 14, 38);
        entityManager.createQuery("DELETE FROM OrderStatusHistory").executeUpdate();
        entityManager.createQuery("UPDATE Order o SET o.createdAt = :t").setParameter("t", orderedAt).executeUpdate();
        entityManager.clear();

        seed();
        seed();

        Order order = sample("UTE-2026-0002");
        assertThat(order.getStatusHistory()).hasSize(6)
                .allSatisfy(h -> assertThat(h.getCreatedAt()).isEqualTo(orderedAt));
    }

    @Test
    @DisplayName("M3-05: điểm sao của sản phẩm và shop khớp với đánh giá thật")
    void ratingsMatchReviews() throws Exception {
        seed();
        Product hoodie = productRepository.findBySlug("ao-hoodie-zip-boxy-ute").orElseThrow();
        assertThat(hoodie.getRatingAvg()).isZero();
        mockMvc.perform(get("/products/ao-hoodie-zip-boxy-ute")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Chưa có đánh giá")));

        Order order = sample("UTE-2026-0001");
        reviewRepository.save(Review.builder().product(hoodie).user(order.getUser()).order(order)
                .rating(4).comment("Áo đẹp").status(ReviewStatus.VISIBLE).build());
        seed();

        Product reviewed = productRepository.findBySlug("ao-hoodie-zip-boxy-ute").orElseThrow();
        assertThat(reviewed.getRatingAvg()).isEqualTo(4.0);
        assertThat(reviewed.getStore().getRatingAvg()).isEqualTo(4.0);
    }

    @Test
    @DisplayName("M3-06: trang chi tiết gửi giá gốc để tính phần trăm giảm theo biến thể")
    void detailPageExposesOriginalPrice() throws Exception {
        seed();
        mockMvc.perform(get("/products/ao-hoodie-zip-boxy-ute")).andExpect(status().isOk())
                .andExpect(content().string(containsString("data-original-price=\"550000")))
                .andExpect(content().string(containsString("id=\"variantDiscountBadge\"")));
    }

    @Test
    @DisplayName("M3-07: đồng hồ có múi giờ Việt Nam, chưa tải xong thì hiện -- thay vì 00")
    void countdownUsesVietnamTime() throws Exception {
        Promotion promotion = newVoucher("HERO" + uid, null, Promotion.DiscountType.PERCENTAGE, 10, null, null);
        promotion.setFeaturedOnHome(true);
        promotion.setEndsAt(LocalDateTime.of(2099, 1, 7, 23, 59, 59));
        promotion.setMinOrderAmount(BigDecimal.ZERO);
        entityManager.flush();

        mockMvc.perform(get("/")).andExpect(status().isOk())
                .andExpect(content().string(containsString("data-countdown-end=\"2099-01-07T23:59:59+07:00\"")))
                .andExpect(content().string(not(containsString("data-countdown-seconds>00<"))));
    }

    @Test
    @DisplayName("M3-08: các màu của một sản phẩm mẫu dùng chung một ảnh gốc; ảnh Shop tự tải lên không bị ghi đè")
    void sampleColorImagesShareOnePhoto() {
        seed();
        Product polo = productRepository.findBySlug("ao-polo-nam-pique-coolmax").orElseThrow();
        String uploaded = "https://res.cloudinary.com/demo/image/upload/polo.jpg";
        polo.getImages().get(0).setSecureUrl("https://images.unsplash.com/photo-anh-cu?w=800");
        polo.getImages().get(1).setSecureUrl(uploaded);
        seed();

        polo = productRepository.findBySlug("ao-polo-nam-pique-coolmax").orElseThrow();
        assertThat(polo.getImages().get(0).getSecureUrl()).isEqualTo("/images/products/polo-blk.webp");
        assertThat(polo.getImages().get(1).getSecureUrl()).isEqualTo(uploaded);

        var colorImages = productRepository.findAll().stream().flatMap(p -> p.getVariants().stream())
                .filter(v -> v.getImageUrl() != null && v.getImageUrl().startsWith("/images/products/")).toList();
        assertThat(colorImages).isNotEmpty().allSatisfy(v ->
                assertThat(getClass().getResource("/static" + v.getImageUrl())).as(v.getImageUrl()).isNotNull());
        var photosPerProduct = colorImages.stream().collect(java.util.stream.Collectors.groupingBy(
                v -> v.getProduct().getSlug(), java.util.stream.Collectors.mapping(
                        v -> v.getImageUrl().replaceAll("-[a-z]+\\.webp$", ""), java.util.stream.Collectors.toSet())));
        assertThat(photosPerProduct).hasSizeGreaterThanOrEqualTo(24)
                .allSatisfy((slug, photos) -> assertThat(photos).as(slug).hasSize(1));
    }
}
