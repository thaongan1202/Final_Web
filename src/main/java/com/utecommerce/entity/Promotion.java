package com.utecommerce.entity;

import com.utecommerce.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "promotions")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Promotion extends BaseEntity {

    @Column(nullable = false, unique = true, length = 50)
    private String code;

    @Column(length = 200)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private PromotionScope scope = PromotionScope.PLATFORM;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "store_id")
    private Store store;

    @Enumerated(EnumType.STRING)
    @Column(name = "discount_type", nullable = false, length = 25)
    private DiscountType discountType;

    @Column(name = "percent_value")
    private Integer percentValue;

    @Column(name = "fixed_amount", precision = 14, scale = 2)
    private BigDecimal fixedAmount;

    @Column(name = "min_order_amount", precision = 14, scale = 2)
    @Builder.Default
    private BigDecimal minOrderAmount = BigDecimal.ZERO;

    @Column(name = "max_discount", precision = 14, scale = 2)
    private BigDecimal maxDiscount;

    @Column(name = "starts_at", nullable = false)
    private LocalDateTime startsAt;

    @Column(name = "ends_at", nullable = false)
    private LocalDateTime endsAt;

    @Column(name = "usage_limit")
    private Integer usageLimit;

    @Column(name = "usage_count", nullable = false)
    @Builder.Default
    private Integer usageCount = 0;

    @Column(nullable = false)
    @Builder.Default
    private Boolean active = true;

    @Column(name = "featured_on_home", nullable = false)
    @Builder.Default
    private Boolean featuredOnHome = false;

    @Column(name = "banner_subtitle", length = 300)
    private String bannerSubtitle;

    @Enumerated(EnumType.STRING)
    @Column(name = "banner_theme", length = 20)
    @Builder.Default
    private BannerTheme bannerTheme = BannerTheme.RED;

    public enum DiscountType {
        PERCENTAGE,
        FIXED_AMOUNT,
        SHIPPING_DISCOUNT
    }

    public enum PromotionScope {
        PLATFORM,
        SHOP
    }

    public enum BannerTheme {
        RED("Đỏ Lễ Hội (Year-End / Tết)"),
        NAVY("Xanh Navy (Sinh viên / Back to School)"),
        EMERALD("Xanh Ngọc (Siêu hội Freeship)"),
        DARK_GOLD("Đen Ánh Vàng (Flash Sale VIP)");

        private final String displayName;

        BannerTheme(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return displayName;
        }
    }
}
