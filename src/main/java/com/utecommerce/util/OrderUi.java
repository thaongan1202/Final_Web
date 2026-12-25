package com.utecommerce.util;

import com.utecommerce.entity.OrderStatus;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;

/** Nhãn tiếng Việt và định dạng dùng trong template: ${@orderUi.label(order.status)}. */
@Component("orderUi")
public class OrderUi {

    public String label(OrderStatus status) {
        return switch (status) {
            case PENDING_CONFIRMATION -> "Chờ xác nhận";
            case CONFIRMED -> "Đã xác nhận";
            case PROCESSING -> "Đang đóng gói";
            case READY_FOR_PICKUP -> "Chờ lấy hàng";
            case PICKED_UP -> "Đã lấy hàng";
            case SHIPPED -> "Đang giao hàng";
            case DELIVERED -> "Đã giao hàng";
            case CANCELLED -> "Đã hủy";
            case RETURN_REQUESTED -> "Yêu cầu đổi trả";
            case RETURNED -> "Đã trả hàng - hoàn tiền";
        };
    }

    public String badge(OrderStatus status) {
        return switch (status) {
            case PENDING_CONFIRMATION -> "bg-warning-subtle text-warning-emphasis";
            case CONFIRMED -> "bg-info-subtle text-info-emphasis";
            case PROCESSING, READY_FOR_PICKUP -> "bg-primary-subtle text-primary";
            case PICKED_UP, SHIPPED -> "bg-secondary-subtle text-secondary";
            case DELIVERED -> "bg-success-subtle text-success";
            case CANCELLED, RETURNED -> "bg-danger-subtle text-danger";
            case RETURN_REQUESTED -> "bg-warning text-dark";
        };
    }

    /** Tên nút bấm để chuyển sang trạng thái này. */
    public String action(OrderStatus target) {
        return switch (target) {
            case CONFIRMED -> "Xác nhận đơn";
            case PROCESSING -> "Bắt đầu đóng gói";
            case READY_FOR_PICKUP -> "Sẵn sàng giao cho shipper";
            case PICKED_UP -> "Đã lấy hàng";
            case SHIPPED -> "Bắt đầu giao";
            case DELIVERED -> "Đã giao thành công";
            case CANCELLED -> "Hủy đơn";
            default -> label(target);
        };
    }

    public String paymentStatus(String status) {
        return switch (status) {
            case "PAID" -> "Đã thanh toán";
            case "REFUNDED" -> "Đã hoàn tiền";
            default -> "Chưa thanh toán";
        };
    }

    public String paymentMethod(Object method) {
        return switch (String.valueOf(method)) {
            case "COD" -> "Thanh toán khi nhận hàng (COD)";
            case "VNPAY" -> "VNPAY";
            case "MOMO" -> "Ví MoMo";
            default -> String.valueOf(method);
        };
    }

    public String money(BigDecimal amount) {
        BigDecimal value = amount == null ? BigDecimal.ZERO : amount.setScale(0, RoundingMode.HALF_UP);
        return String.format(Locale.GERMANY, "%,d", value.toBigInteger()) + "đ";
    }
}
