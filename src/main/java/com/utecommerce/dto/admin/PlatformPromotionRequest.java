package com.utecommerce.dto.admin;

import com.utecommerce.entity.Promotion;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PlatformPromotionRequest {

    @NotBlank(message = "Mã khuyến mãi không được để trống")
    @Size(max = 50, message = "Mã khuyến mãi tối đa 50 ký tự")
    private String code;

    @NotBlank(message = "Tên chương trình khuyến mãi không được để trống")
    @Size(max = 200, message = "Tên chương trình tối đa 200 ký tự")
    private String title;

    @NotNull(message = "Vui lòng chọn loại ưu đãi")
    private Promotion.DiscountType discountType;

    @Min(value = 1, message = "Phần trăm giảm từ 1% đến 100%")
    @Max(value = 100, message = "Phần trăm giảm từ 1% đến 100%")
    private Integer percentValue;

    @DecimalMin(value = "0", message = "Số tiền giảm không được âm")
    private BigDecimal fixedAmount;

    @DecimalMin(value = "0", message = "Đơn tối thiểu không được âm")
    @Builder.Default
    private BigDecimal minOrderAmount = BigDecimal.ZERO;

    @DecimalMin(value = "0", message = "Mức giảm tối đa không được âm")
    private BigDecimal maxDiscount;

    @NotNull(message = "Vui lòng chọn thời điểm bắt đầu")
    @DateTimeFormat(pattern = "yyyy-MM-dd'T'HH:mm")
    private LocalDateTime startsAt;

    @NotNull(message = "Vui lòng chọn thời điểm kết thúc")
    @DateTimeFormat(pattern = "yyyy-MM-dd'T'HH:mm")
    private LocalDateTime endsAt;

    @Min(value = 1, message = "Giới hạn lượt dùng tối thiểu là 1")
    private Integer usageLimit;

    @Builder.Default
    private Boolean active = true;

    @Builder.Default
    private Boolean featuredOnHome = false;

    @Size(max = 300, message = "Mô tả banner tối đa 300 ký tự")
    private String bannerSubtitle;

    @Builder.Default
    private Promotion.BannerTheme bannerTheme = Promotion.BannerTheme.NEW_YEAR_BLUSH;

    @Builder.Default
    private List<Long> featuredProductIds = new ArrayList<>();
}
