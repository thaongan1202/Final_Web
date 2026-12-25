package com.utecommerce.service.impl;

import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.entity.Promotion;
import com.utecommerce.repository.PromotionRepository;
import com.utecommerce.service.PromotionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class PromotionServiceImpl implements PromotionService {

    private final PromotionRepository promotionRepository;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public List<Promotion> getUsablePromotions(Collection<Long> storeIds) {
        // -1 giữ cho mệnh đề IN luôn có phần tử
        List<Long> ids = storeIds.stream().filter(Objects::nonNull).toList();
        return promotionRepository.findUsable(LocalDateTime.now(clock), ids.isEmpty() ? List.of(-1L) : ids);
    }

    @Override
    // Voucher sai chỉ là thông báo ở bước xem trước, không được làm hỏng transaction của trang checkout
    @Transactional(readOnly = true, noRollbackFor = BusinessException.class)
    public Promotion requirePlatformVoucher(String code, BigDecimal merchandiseSubtotal) {
        Promotion promotion = findActive(code);
        if (promotion.getScope() != Promotion.PromotionScope.PLATFORM) {
            throw BusinessException.badRequest("Mã " + promotion.getCode()
                    + " là voucher của Shop, vui lòng nhập ở ô voucher của Shop đó.");
        }
        checkConditions(promotion, merchandiseSubtotal);
        return promotion;
    }

    @Override
    // Voucher sai chỉ là thông báo ở bước xem trước, không được làm hỏng transaction của trang checkout
    @Transactional(readOnly = true, noRollbackFor = BusinessException.class)
    public Promotion requireShopVoucher(String code, Long storeId, BigDecimal storeSubtotal) {
        Promotion promotion = findActive(code);
        if (promotion.getScope() != Promotion.PromotionScope.SHOP
                || promotion.getStore() == null
                || !promotion.getStore().getId().equals(storeId)) {
            throw BusinessException.badRequest("Mã " + promotion.getCode() + " không áp dụng cho Shop này.");
        }
        checkConditions(promotion, storeSubtotal);
        return promotion;
    }

    @Override
    public BigDecimal calculateDiscount(Promotion promotion, BigDecimal base) {
        BigDecimal discount;
        if (promotion.getPercentValue() != null) {
            discount = base.multiply(BigDecimal.valueOf(promotion.getPercentValue()))
                    .divide(BigDecimal.valueOf(100), 0, RoundingMode.DOWN);
        } else {
            discount = promotion.getFixedAmount() == null ? BigDecimal.ZERO : promotion.getFixedAmount();
        }
        // maxDiscount = 0 do form admin để trống được hiểu là không giới hạn
        if (promotion.getMaxDiscount() != null && promotion.getMaxDiscount().signum() > 0) {
            discount = discount.min(promotion.getMaxDiscount());
        }
        return discount.min(base).max(BigDecimal.ZERO);
    }

    @Override
    @Transactional
    public void consume(String code) {
        if (promotionRepository.consumeUsage(code) != 1) {
            throw BusinessException.conflict("Voucher " + code + " vừa hết lượt sử dụng.");
        }
    }

    @Override
    @Transactional
    public void release(String code) {
        promotionRepository.releaseUsage(code);
    }

    private Promotion findActive(String code) {
        String normalized = code.trim().toUpperCase(Locale.ROOT);
        return promotionRepository.findByCodeAndActiveTrue(normalized)
                .orElseThrow(() -> BusinessException.badRequest(
                        "Mã voucher " + normalized + " không tồn tại hoặc đã ngừng áp dụng."));
    }

    private void checkConditions(Promotion promotion, BigDecimal subtotal) {
        LocalDateTime now = LocalDateTime.now(clock);
        if (now.isBefore(promotion.getStartsAt())) {
            throw BusinessException.badRequest("Mã voucher " + promotion.getCode() + " chưa đến thời gian áp dụng.");
        }
        if (now.isAfter(promotion.getEndsAt())) {
            throw BusinessException.badRequest("Mã voucher " + promotion.getCode() + " đã hết hạn.");
        }
        if (promotion.getUsageLimit() != null && promotion.getUsageCount() >= promotion.getUsageLimit()) {
            throw BusinessException.badRequest("Mã voucher " + promotion.getCode() + " đã hết lượt sử dụng.");
        }
        if (promotion.getMinOrderAmount() != null && subtotal.compareTo(promotion.getMinOrderAmount()) < 0) {
            throw BusinessException.badRequest("Mã voucher " + promotion.getCode() + " chỉ áp dụng cho đơn từ "
                    + String.format(Locale.GERMANY, "%,.0f", promotion.getMinOrderAmount()) + "đ.");
        }
    }
}
