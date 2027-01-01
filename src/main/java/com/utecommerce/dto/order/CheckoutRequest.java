package com.utecommerce.dto.order;

import com.utecommerce.entity.PaymentMethod;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CheckoutRequest {

    @NotBlank(message = "Vui lòng nhập tên người nhận")
    @Size(max = 100, message = "Tên người nhận tối đa 100 ký tự")
    private String recipientName;

    @NotBlank(message = "Vui lòng nhập số điện thoại người nhận")
    @Pattern(regexp = "^$|^(0|\\+84)\\d{9}$", message = "Số điện thoại không hợp lệ (VD: 0912345678)")
    private String recipientPhone;

    @NotBlank(message = "Vui lòng nhập địa chỉ giao hàng")
    @Size(max = 500, message = "Địa chỉ giao hàng tối đa 500 ký tự")
    private String shippingAddress;

    private Long carrierId;

    /** Nhận trực tiếp tại cửa hàng (Click & Collect — miễn phí ship 0đ nếu Shop hỗ trợ). */
    @Builder.Default
    private Boolean pickupAtStore = false;

    @NotNull(message = "Vui lòng chọn phương thức thanh toán")
    @Builder.Default
    private PaymentMethod paymentMethod = PaymentMethod.COD;

    /** Voucher toàn sàn (giảm sản phẩm hoặc freeship), tối đa 1 mã. */
    private String voucherCode;

    /** Voucher của từng Shop: storeId -> mã, tối đa 1 mã mỗi Shop. */
    @Builder.Default
    private Map<Long, String> shopVoucherCodes = new HashMap<>();

    @Size(max = 500, message = "Ghi chú tối đa 500 ký tự")
    private String note;

    /**
     * Tổng tiền khách nhìn thấy khi bấm Đặt hàng. Server luôn tự tính lại giá;
     * giá trị này chỉ để phát hiện giá/voucher đã thay đổi so với lúc xem.
     */
    private BigDecimal expectedTotal;
}
