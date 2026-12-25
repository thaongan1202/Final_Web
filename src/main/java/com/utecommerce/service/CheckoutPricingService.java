package com.utecommerce.service;

import com.utecommerce.dto.order.CheckoutQuoteDTO;
import com.utecommerce.dto.order.CheckoutRequest;

public interface CheckoutPricingService {

    /** Tính tiền để hiển thị: voucher sai chỉ kèm thông báo lỗi, không làm hỏng trang. */
    CheckoutQuoteDTO preview(Long userId, CheckoutRequest request);

    /** Tính tiền để đặt hàng: giỏ, nhà vận chuyển hoặc voucher không hợp lệ đều ném BusinessException. */
    CheckoutQuoteDTO quoteForOrder(Long userId, CheckoutRequest request);
}
