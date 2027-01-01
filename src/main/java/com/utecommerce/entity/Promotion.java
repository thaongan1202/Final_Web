package com.utecommerce.entity;

import com.utecommerce.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.Set;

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

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "promotion_featured_products",
            joinColumns = @JoinColumn(name = "promotion_id"),
            inverseJoinColumns = @JoinColumn(name = "product_id")
    )
    @OrderBy("id ASC")
    @Builder.Default
    private Set<Product> featuredProducts = new LinkedHashSet<>();

    public BigDecimal computeEventSalePrice(BigDecimal basePrice) {
        if (basePrice == null) {
            return BigDecimal.ZERO;
        }
        if (discountType == DiscountType.PERCENTAGE && percentValue != null && percentValue > 0) {
            BigDecimal discount = basePrice.multiply(BigDecimal.valueOf(percentValue))
                    .divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP);
            if (maxDiscount != null && maxDiscount.compareTo(BigDecimal.ZERO) > 0 && discount.compareTo(maxDiscount) > 0) {
                discount = maxDiscount;
            }
            BigDecimal discounted = basePrice.subtract(discount);
            return discounted.compareTo(BigDecimal.valueOf(1000)) > 0 ? discounted : BigDecimal.valueOf(1000);
        }
        if (discountType == DiscountType.FIXED_AMOUNT && fixedAmount != null && fixedAmount.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal discounted = basePrice.subtract(fixedAmount);
            return discounted.compareTo(BigDecimal.valueOf(1000)) > 0 ? discounted : BigDecimal.valueOf(1000);
        }
        return basePrice;
    }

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
        NEW_YEAR_BLUSH("Hồng Phấn Năm Mới (New Year Celebration)"),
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
