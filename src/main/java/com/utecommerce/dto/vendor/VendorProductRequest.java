package com.utecommerce.dto.vendor;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VendorProductRequest {

    @NotBlank(message = "Tên sản phẩm không được để trống")
    @Size(max = 200, message = "Tên sản phẩm tối đa 200 ký tự")
    private String name;

    @NotNull(message = "Giá bán không được để trống")
    @DecimalMin(value = "1000", message = "Giá bán tối thiểu 1.000đ")
    private BigDecimal basePrice;

    private Long categoryId;

    @Size(max = 500, message = "Mô tả ngắn tối đa 500 ký tự")
    private String shortDescription;

    private String description;

    @Size(max = 30)
    @Builder.Default
    private String defaultSize = "M";

    @Size(max = 50)
    @Builder.Default
    private String defaultColor = "Đen";

    @Min(value = 0, message = "Tồn kho không được âm")
    @Builder.Default
    private Integer initialStock = 20;
}
