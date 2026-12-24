package com.utecommerce.service;

import com.utecommerce.entity.Promotion;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;

/** Nghiệp vụ áp voucher lúc checkout. Việc tạo/sửa voucher thuộc trang admin (sàn) và vendor (shop). */
public interface PromotionService {

    /** Voucher đang hiệu lực của sàn và của các shop, để gợi ý ở trang checkout. */
    List<Promotion> getUsablePromotions(Collection<Long> storeIds);

    Promotion requirePlatformVoucher(String code, BigDecimal merchandiseSubtotal);

    Promotion requireShopVoucher(String code, Long storeId, BigDecimal storeSubtotal);

    /** Số tiền giảm trên base (tiền hàng hoặc phí ship), làm tròn xuống đồng, không vượt quá base. */
    BigDecimal calculateDiscount(Promotion promotion, BigDecimal base);

    /** Trừ 1 lượt dùng; ném lỗi nếu voucher vừa hết lượt. */
    void consume(String code);

    void release(String code);
}
