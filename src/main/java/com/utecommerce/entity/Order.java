package com.utecommerce.entity;

import com.utecommerce.common.BaseEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "orders")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Order extends BaseEntity {

    @Column(name = "order_code", nullable = false, unique = true, length = 50)
    private String orderCode;

    @Column(name = "order_group_code", length = 60)
    private String orderGroupCode;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "store_id")
    private Store store;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "carrier_id")
    private ShippingCarrier shippingCarrier;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "shipper_id")
    private User shipper;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    @Builder.Default
    private OrderStatus status = OrderStatus.PENDING_CONFIRMATION;

    @Column(name = "payment_method", nullable = false, length = 30)
    @Builder.Default
    private String paymentMethod = "COD"; // COD, VNPAY, etc.

    @Column(name = "payment_status", nullable = false, length = 20)
    @Builder.Default
    private String paymentStatus = "UNPAID"; // UNPAID, PAID, REFUNDED

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal subtotal;

    @Column(name = "discount_amount", precision = 14, scale = 2)
    @Builder.Default
    private BigDecimal discountAmount = BigDecimal.ZERO;

    @Column(name = "shipping_fee", precision = 14, scale = 2)
    @Builder.Default
    private BigDecimal shippingFee = BigDecimal.ZERO;

    @Column(name = "shipping_discount", precision = 14, scale = 2)
    @Builder.Default
    private BigDecimal shippingDiscount = BigDecimal.ZERO;

    @Column(name = "commission_amount", precision = 14, scale = 2)
    @Builder.Default
    private BigDecimal commissionAmount = BigDecimal.ZERO;

    @Column(name = "store_net_amount", precision = 14, scale = 2)
    @Builder.Default
    private BigDecimal storeNetAmount = BigDecimal.ZERO;

    @Column(name = "total_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal totalAmount;

    // Snapshot thông tin giao hàng tại thời điểm đặt đơn
    @Column(name = "recipient_name", nullable = false, length = 100)
    private String recipientName;

    @Column(name = "recipient_phone", nullable = false, length = 20)
    private String recipientPhone;

    @Column(name = "shipping_address", nullable = false, length = 500)
    private String shippingAddress;

    @Column(name = "address_edited", nullable = false)
    @Builder.Default
    private Boolean addressEdited = false;

    @Column(name = "order_note", length = 500)
    private String orderNote;

    // Voucher đã áp dụng (dùng để hoàn lượt sử dụng khi hủy đơn)
    @Column(name = "shop_voucher_code", length = 50)
    private String shopVoucherCode;

    @Column(name = "platform_voucher_code", length = 50)
    private String platformVoucherCode;

    // Nghiệp vụ yêu cầu hủy đơn (tối đa 1 lần sau khi Shop xác nhận / đang vận chuyển)
    @Enumerated(EnumType.STRING)
    @Column(name = "cancel_request_status", length = 20)
    @Builder.Default
    private CancelRequestStatus cancelRequestStatus = CancelRequestStatus.NONE;

    @Column(name = "cancel_request_reason", length = 500)
    private String cancelRequestReason;

    @Column(name = "cancel_request_response", length = 500)
    private String cancelRequestResponse;

    @Column(name = "cancel_requested_at")
    private LocalDateTime cancelRequestedAt;

    public enum CancelRequestStatus {
        NONE,
        PENDING,
        APPROVED,
        REJECTED
    }

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<OrderItem> items = new ArrayList<>();

    // Timeline trạng thái đơn, xóa cùng đơn hàng
    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    @Builder.Default
    private List<OrderStatusHistory> statusHistory = new ArrayList<>();
}

