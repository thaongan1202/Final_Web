package com.utecommerce.dto.order;

import com.utecommerce.dto.cart.CartItemDTO;
import lombok.Data;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Bảng tính tiền checkout do server tính, đã tách theo từng Shop. */
@Data
public class CheckoutQuoteDTO {

    private Long carrierId;
    private boolean pickupAtStore;
    private List<StoreQuote> stores = new ArrayList<>();
    private String platformVoucherCode;
    private String platformVoucherError;

    private BigDecimal subtotal = BigDecimal.ZERO;
    private BigDecimal discount = BigDecimal.ZERO;
    private BigDecimal shippingFee = BigDecimal.ZERO;
    private BigDecimal shippingDiscount = BigDecimal.ZERO;
    private BigDecimal total = BigDecimal.ZERO;

    @Data
    public static class StoreQuote {
        private Long storeId;
        private String storeName;
        private List<CartItemDTO> items = new ArrayList<>();

        private String shopVoucherCode;
        private String shopVoucherError;

        private BigDecimal subtotal = BigDecimal.ZERO;
        private BigDecimal shopDiscount = BigDecimal.ZERO;
        private BigDecimal platformDiscount = BigDecimal.ZERO;
        private BigDecimal shippingFee = BigDecimal.ZERO;
        private BigDecimal shippingDiscount = BigDecimal.ZERO;

        public BigDecimal getDiscount() {
            return shopDiscount.add(platformDiscount);
        }

        public BigDecimal getTotal() {
            return subtotal.subtract(getDiscount()).add(shippingFee).subtract(shippingDiscount);
        }
    }
}
