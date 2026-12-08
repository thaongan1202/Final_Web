package com.utecommerce.dto.product;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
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
public class ProductVariantFormRequest {

    private Long id;

    @NotBlank(message = "Mã SKU không được để trống")
    @Size(max = 100, message = "SKU tối đa 100 ký tự")
    private String sku;

    @NotBlank(message = "Kích thước (Size) không được để trống")
    @Size(max = 50, message = "Kích thước tối đa 50 ký tự")
    private String size;

    @NotBlank(message = "Màu sắc không được để trống")
    @Size(max = 50, message = "Màu sắc tối đa 50 ký tự")
    private String color;

    @NotNull(message = "Giá biến thể không được để trống")
    @DecimalMin(value = "0.00", inclusive = false, message = "Giá biến thể phải lớn hơn 0")
    @Digits(integer = 12, fraction = 2, message = "Giá không đúng định dạng tiền tệ")
    private BigDecimal price;

    @NotNull(message = "Số lượng tồn kho không được để trống")
    @Min(value = 0, message = "Số lượng tồn kho không được âm")
    private Integer stockQuantity;

    @Builder.Default
    private Boolean active = true;
}
