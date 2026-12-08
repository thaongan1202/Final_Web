package com.utecommerce.dto.product;

import com.utecommerce.entity.Product;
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
public class ProductFormRequest {

    private Long id;

    @NotBlank(message = "Tên sản phẩm không được để trống")
    @Size(max = 200, message = "Tên sản phẩm tối đa 200 ký tự")
    private String name;

    @Size(max = 200, message = "Slug tối đa 200 ký tự")
    private String slug;

    @Size(max = 500, message = "Mô tả ngắn tối đa 500 ký tự")
    private String shortDescription;

    private String description;

    @NotNull(message = "Giá bán không được để trống")
    @DecimalMin(value = "0.00", inclusive = false, message = "Giá bán phải lớn hơn 0")
    @Digits(integer = 12, fraction = 2, message = "Giá bán không đúng định dạng tiền tệ")
    private BigDecimal basePrice;

    @DecimalMin(value = "0.00", inclusive = false, message = "Giá gốc phải lớn hơn 0")
    @Digits(integer = 12, fraction = 2, message = "Giá gốc không đúng định dạng tiền tệ")
    private BigDecimal originalPrice;

    @NotNull(message = "Vui lòng chọn danh mục")
    private Long categoryId;

    private Long brandId;

    @NotNull(message = "Trạng thái không được để trống")
    @Builder.Default
    private Product.ProductStatus status = Product.ProductStatus.ACTIVE;

    @Builder.Default
    private Boolean isFeatured = false;

    // Tùy chọn tạo nhanh 1 biến thể đầu tiên ngay khi tạo mới sản phẩm
    @Size(max = 100, message = "SKU tối đa 100 ký tự")
    private String initialSku;

    @Size(max = 50, message = "Kích thước tối đa 50 ký tự")
    private String initialSize;

    @Size(max = 50, message = "Màu sắc tối đa 50 ký tự")
    private String initialColor;

    @Min(value = 0, message = "Tồn kho ban đầu không được âm")
    private Integer initialStock;
}
