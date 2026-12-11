package com.utecommerce.entity;

public enum OrderStatus {
    PENDING_CONFIRMATION, // Đơn mới chờ xác nhận
    CONFIRMED,            // Shop đã xác nhận
    PROCESSING,           // Đang đóng gói
    READY_FOR_PICKUP,     // Sẵn sàng bàn giao cho Shipper
    PICKED_UP,            // Shipper đã lấy hàng
    SHIPPED,              // Đang giao hàng
    DELIVERED,            // Đã giao hàng thành công
    CANCELLED,            // Đã hủy
    RETURN_REQUESTED,     // Đang yêu cầu đổi trả
    RETURNED              // Đã trả hàng - hoàn tiền
}
