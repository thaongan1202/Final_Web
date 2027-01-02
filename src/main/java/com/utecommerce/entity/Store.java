package com.utecommerce.entity;

import com.utecommerce.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Table(
        name = "stores",
        indexes = {
                @Index(name = "idx_stores_owner", columnList = "owner_id"),
                @Index(name = "idx_stores_status", columnList = "status")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Store extends BaseEntity {

    @Column(nullable = false, unique = true, length = 150)
    private String name;

    @Column(nullable = false, unique = true, length = 160)
    private String slug;

    @Column(columnDefinition = "TEXT")
    private String description;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    private User owner;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "commission_id")
    private Commission commission;

    @Column(name = "avatar_url", length = 1000)
    private String avatarUrl;

    @Column(name = "cover_url", length = 1000)
    private String coverUrl;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private StoreStatus status = StoreStatus.PENDING;

    @Column(name = "is_open", nullable = false)
    @Builder.Default
    private Boolean isOpen = true;

    @Column(name = "rating_avg", nullable = false)
    @Builder.Default
    private Double ratingAvg = 0.0;

    @Column(name = "wallet_balance", nullable = false, precision = 14, scale = 2)
    @Builder.Default
    private BigDecimal walletBalance = BigDecimal.ZERO;

    @Column(name = "admin_note", length = 500)
    private String adminNote;

    @Column(length = 100)
    @Builder.Default
    private String city = "TP. Hồ Chí Minh";

    @Column(length = 300)
    private String address;

    @Column(length = 30)
    private String phone;

    @Column(name = "opening_hours", length = 120)
    @Builder.Default
    private String openingHours = "08:30 – 21:30 hằng ngày";

    @Enumerated(EnumType.STRING)
    @Column(name = "store_type", length = 30)
    @Builder.Default
    private StoreType storeType = StoreType.LOCAL_BRAND;

    private Double latitude;

    private Double longitude;

    @Column(name = "support_click_collect", nullable = false)
    @Builder.Default
    private Boolean supportClickCollect = true;

    @Column(name = "has_parking", nullable = false)
    @Builder.Default
    private Boolean hasParking = true;

    @Column(name = "support_alteration", nullable = false)
    @Builder.Default
    private Boolean supportAlteration = false;

    @Column(name = "support_in_store_exchange", nullable = false)
    @Builder.Default
    private Boolean supportInStoreExchange = true;

    public enum StoreType {
        UTE_MALL("UTE Mall Chính hãng"),
        FLAGSHIP("Cửa hàng Flagship"),
        LOCAL_BRAND("Local Brand Đối tác");

        private final String displayName;

        StoreType(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return displayName;
        }
    }
}
