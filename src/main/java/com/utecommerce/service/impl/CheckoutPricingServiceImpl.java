package com.utecommerce.service.impl;

import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.dto.cart.CartDTO;
import com.utecommerce.dto.cart.CartItemDTO;
import com.utecommerce.dto.cart.CartStoreGroupDTO;
import com.utecommerce.dto.order.CheckoutQuoteDTO;
import com.utecommerce.dto.order.CheckoutQuoteDTO.StoreQuote;
import com.utecommerce.dto.order.CheckoutRequest;
import com.utecommerce.entity.Promotion;
import com.utecommerce.entity.ShippingCarrier;
import com.utecommerce.entity.Store;
import com.utecommerce.repository.ShippingCarrierRepository;
import com.utecommerce.repository.StoreRepository;
import com.utecommerce.service.CartService;
import com.utecommerce.service.CheckoutPricingService;
import com.utecommerce.service.PromotionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Tính tiền checkout: mỗi Shop thành một đơn, mỗi đơn chịu một lần phí ship.
 * Thứ tự: voucher Shop giảm trước, voucher sàn giảm trên phần còn lại rồi chia theo tỷ lệ cho từng đơn.
 */
@Service
@RequiredArgsConstructor
public class CheckoutPricingServiceImpl implements CheckoutPricingService {

    private final CartService cartService;
    private final PromotionService promotionService;
    private final ShippingCarrierRepository carrierRepository;
    private final StoreRepository storeRepository;

    @Override
    @Transactional(readOnly = true)
    public CheckoutQuoteDTO preview(Long userId, CheckoutRequest request) {
        return calculate(userId, request, false);
    }

    @Override
    @Transactional(readOnly = true)
    public CheckoutQuoteDTO quoteForOrder(Long userId, CheckoutRequest request) {
        return calculate(userId, request, true);
    }

    private CheckoutQuoteDTO calculate(Long userId, CheckoutRequest request, boolean strict) {
        CartDTO cart = cartService.getCartByUserId(userId);
        if (cart.isEmpty()) {
            throw BusinessException.badRequest("Giỏ hàng của bạn đang trống.");
        }
        for (CartItemDTO item : cart.getItems()) {
            if (item.getProblem() != null) {
                throw BusinessException.badRequest(item.getProductName() + ": " + item.getProblem());
            }
        }

        CheckoutQuoteDTO quote = new CheckoutQuoteDTO();
        boolean pickupAtStore = Boolean.TRUE.equals(request.getPickupAtStore());
        BigDecimal shippingFee;
        if (pickupAtStore) {
            boolean allSupportPickup = cart.getGroups().stream().allMatch(g -> {
                if (g.getStoreId() == null) return false;
                Store s = storeRepository.findById(g.getStoreId()).orElse(null);
                return s != null && Boolean.TRUE.equals(s.getSupportClickCollect());
            });
            if (!allSupportPickup) {
                if (strict) {
                    throw BusinessException.badRequest("Một số cửa hàng trong giỏ chưa hỗ trợ dịch vụ Nhận hàng tại cửa hàng (Click & Collect).");
                }
                pickupAtStore = false;
                shippingFee = resolveShippingFee(quote, request.getCarrierId(), false);
            } else {
                quote.setPickupAtStore(true);
                quote.setCarrierId(request.getCarrierId());
                shippingFee = BigDecimal.ZERO;
            }
        } else {
            shippingFee = resolveShippingFee(quote, request.getCarrierId(), strict);
        }

        for (CartStoreGroupDTO group : cart.getGroups()) {
            StoreQuote store = new StoreQuote();
            store.setStoreId(group.getStoreId());
            store.setStoreName(group.getStoreName());
            store.setItems(group.getItems());
            store.setSubtotal(group.getSubtotal());
            store.setShippingFee(shippingFee);
            applyShopVoucher(store, request, strict);
            quote.getStores().add(store);
        }
        applyPlatformVoucher(quote, request.getVoucherCode(), strict);

        quote.setSubtotal(sum(quote, StoreQuote::getSubtotal));
        quote.setDiscount(sum(quote, StoreQuote::getDiscount));
        quote.setShippingFee(sum(quote, StoreQuote::getShippingFee));
        quote.setShippingDiscount(sum(quote, StoreQuote::getShippingDiscount));
        quote.setTotal(sum(quote, StoreQuote::getTotal));
        return quote;
    }

    private BigDecimal resolveShippingFee(CheckoutQuoteDTO quote, Long carrierId, boolean strict) {
        ShippingCarrier carrier = carrierId == null ? null : carrierRepository.findById(carrierId)
                .filter(c -> Boolean.TRUE.equals(c.getActive()))
                .orElse(null);
        if (carrier == null) {
            if (strict) {
                throw BusinessException.badRequest("Nhà vận chuyển đã chọn không còn hoạt động, vui lòng chọn lại.");
            }
            return BigDecimal.ZERO;
        }
        quote.setCarrierId(carrier.getId());
        return carrier.getBaseFee();
    }

    private void applyShopVoucher(StoreQuote store, CheckoutRequest request, boolean strict) {
        String code = request.getShopVoucherCodes() == null || store.getStoreId() == null
                ? null : request.getShopVoucherCodes().get(store.getStoreId());
        if (code == null || code.isBlank()) {
            return;
        }
        try {
            Promotion promotion = promotionService.requireShopVoucher(code, store.getStoreId(), store.getSubtotal());
            if (promotion.getDiscountType() == Promotion.DiscountType.SHIPPING_DISCOUNT) {
                store.setShippingDiscount(promotionService.calculateDiscount(promotion, store.getShippingFee()));
            } else {
                store.setShopDiscount(promotionService.calculateDiscount(promotion, store.getSubtotal()));
            }
            store.setShopVoucherCode(promotion.getCode());
        } catch (BusinessException ex) {
            if (strict) {
                throw ex;
            }
            store.setShopVoucherError(ex.getMessage());
        }
    }

    private void applyPlatformVoucher(CheckoutQuoteDTO quote, String code, boolean strict) {
        if (code == null || code.isBlank()) {
            return;
        }
        List<StoreQuote> stores = quote.getStores();
        try {
            Promotion promotion = promotionService.requirePlatformVoucher(code, sum(quote, StoreQuote::getSubtotal));
            if (promotion.getDiscountType() == Promotion.DiscountType.SHIPPING_DISCOUNT) {
                List<BigDecimal> fees = stores.stream()
                        .map(s -> s.getShippingFee().subtract(s.getShippingDiscount())).toList();
                List<BigDecimal> shares = allocate(
                        promotionService.calculateDiscount(promotion, sum(fees)), fees);
                for (int i = 0; i < stores.size(); i++) {
                    stores.get(i).setShippingDiscount(stores.get(i).getShippingDiscount().add(shares.get(i)));
                }
            } else {
                List<BigDecimal> bases = stores.stream()
                        .map(s -> s.getSubtotal().subtract(s.getShopDiscount())).toList();
                List<BigDecimal> shares = allocate(
                        promotionService.calculateDiscount(promotion, sum(bases)), bases);
                for (int i = 0; i < stores.size(); i++) {
                    stores.get(i).setPlatformDiscount(shares.get(i));
                }
            }
            quote.setPlatformVoucherCode(promotion.getCode());
        } catch (BusinessException ex) {
            if (strict) {
                throw ex;
            }
            quote.setPlatformVoucherError(ex.getMessage());
        }
    }

    /** Chia amount theo tỷ lệ bases, làm tròn xuống đồng; phần lẻ dồn vào đơn còn chỗ nên tổng luôn khớp. */
    static List<BigDecimal> allocate(BigDecimal amount, List<BigDecimal> bases) {
        BigDecimal totalBase = sum(bases);
        List<BigDecimal> shares = new ArrayList<>();
        BigDecimal remaining = amount;
        for (BigDecimal base : bases) {
            BigDecimal share = totalBase.signum() == 0 ? BigDecimal.ZERO
                    : amount.multiply(base).divide(totalBase, 0, RoundingMode.DOWN);
            shares.add(share);
            remaining = remaining.subtract(share);
        }
        for (int i = 0; i < shares.size() && remaining.signum() > 0; i++) {
            BigDecimal extra = remaining.min(bases.get(i).subtract(shares.get(i)));
            shares.set(i, shares.get(i).add(extra));
            remaining = remaining.subtract(extra);
        }
        return shares;
    }

    private static BigDecimal sum(List<BigDecimal> values) {
        return values.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal sum(CheckoutQuoteDTO quote, Function<StoreQuote, BigDecimal> getter) {
        return sum(quote.getStores().stream().map(getter).toList());
    }
}
