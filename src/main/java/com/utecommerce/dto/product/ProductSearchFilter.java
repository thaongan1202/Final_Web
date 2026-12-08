package com.utecommerce.dto.product;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductSearchFilter {
    private String keyword;
    private Long categoryId;
    private Long brandId;
    private BigDecimal minPrice;
    private BigDecimal maxPrice;
    private String size;
    private String color;
    private Boolean inStockOnly;
    private String sort;

    public boolean hasActiveFilters() {
        return (keyword != null && !keyword.isBlank())
                || categoryId != null
                || brandId != null
                || minPrice != null
                || maxPrice != null
                || (size != null && !size.isBlank())
                || (color != null && !color.isBlank())
                || Boolean.TRUE.equals(inStockOnly);
    }
}
