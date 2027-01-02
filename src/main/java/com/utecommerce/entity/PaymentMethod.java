package com.utecommerce.entity;

import java.util.List;

public enum PaymentMethod {
    COD,
    VNPAY,
    /** Đã ngừng hỗ trợ; chỉ giữ lại để đọc được các đơn và giao dịch cũ trong database. */
    MOMO;

    /** Các phương thức khách chọn được khi đặt hàng. */
    public static List<PaymentMethod> offered() {
        return List.of(COD, VNPAY);
    }
}
