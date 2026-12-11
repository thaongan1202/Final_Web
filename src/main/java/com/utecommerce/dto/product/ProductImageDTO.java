package com.utecommerce.dto.product;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductImageDTO {
    private Long id;
    private Long productId;
    private String productName;
    private String productSlug;
    private String cloudinaryPublicId;
    private String secureUrl;
    private String altText;
    private Integer sortOrder;
    private Boolean isPrimary;
}
