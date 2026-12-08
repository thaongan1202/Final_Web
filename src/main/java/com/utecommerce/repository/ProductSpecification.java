package com.utecommerce.repository;

import com.utecommerce.dto.product.ProductSearchFilter;
import com.utecommerce.entity.Product;
import com.utecommerce.entity.ProductVariant;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

/**
 * Dynamic JPA Criteria Specifications cho Discovery (public) và Catalog (admin).
 * Dùng EXISTS subquery cho điều kiện biến thể để giữ phân trang chính xác (không trùng dòng).
 */
public final class ProductSpecification {

    private ProductSpecification() {
    }

    public static Specification<Product> publicDiscovery(ProductSearchFilter filter) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            // Chỉ hiển thị sản phẩm ACTIVE và chưa soft-delete
            predicates.add(cb.equal(root.get("status"), Product.ProductStatus.ACTIVE));
            predicates.add(cb.isNull(root.get("deletedAt")));

            if (filter == null) {
                return cb.and(predicates.toArray(new Predicate[0]));
            }

            if (filter.getKeyword() != null && !filter.getKeyword().isBlank()) {
                String pattern = "%" + filter.getKeyword().trim().toLowerCase() + "%";
                Subquery<Long> skuSubquery = query.subquery(Long.class);
                Root<ProductVariant> skuVariant = skuSubquery.from(ProductVariant.class);
                skuSubquery.select(skuVariant.get("id")).where(
                        cb.equal(skuVariant.get("product"), root),
                        cb.isTrue(skuVariant.get("active")),
                        cb.like(cb.lower(skuVariant.get("sku")), pattern)
                );

                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("shortDescription"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("description"), "")), pattern),
                        cb.exists(skuSubquery)
                ));
            }

            if (filter.getCategoryId() != null) {
                predicates.add(cb.equal(root.get("category").get("id"), filter.getCategoryId()));
            }

            if (filter.getBrandId() != null) {
                predicates.add(cb.equal(root.get("brand").get("id"), filter.getBrandId()));
            }

            if (filter.getMinPrice() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("basePrice"), filter.getMinPrice()));
            }

            if (filter.getMaxPrice() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("basePrice"), filter.getMaxPrice()));
            }

            boolean hasSize = filter.getSize() != null && !filter.getSize().isBlank();
            boolean hasColor = filter.getColor() != null && !filter.getColor().isBlank();
            boolean inStockOnly = Boolean.TRUE.equals(filter.getInStockOnly());

            if (hasSize || hasColor || inStockOnly) {
                Subquery<Long> variantSubquery = query.subquery(Long.class);
                Root<ProductVariant> variant = variantSubquery.from(ProductVariant.class);

                List<Predicate> variantPredicates = new ArrayList<>();
                variantPredicates.add(cb.equal(variant.get("product"), root));
                variantPredicates.add(cb.isTrue(variant.get("active")));

                if (hasSize) {
                    variantPredicates.add(cb.equal(cb.lower(variant.get("size")), filter.getSize().trim().toLowerCase()));
                }
                if (hasColor) {
                    variantPredicates.add(cb.equal(cb.lower(variant.get("color")), filter.getColor().trim().toLowerCase()));
                }
                if (inStockOnly) {
                    variantPredicates.add(cb.greaterThan(variant.get("stockQuantity"), 0));
                }

                variantSubquery.select(variant.get("id"))
                        .where(cb.and(variantPredicates.toArray(new Predicate[0])));
                predicates.add(cb.exists(variantSubquery));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    public static Specification<Product> adminFilter(
            String keyword,
            Long categoryId,
            Long brandId,
            Product.ProductStatus status
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isNull(root.get("deletedAt")));

            if (keyword != null && !keyword.isBlank()) {
                String pattern = "%" + keyword.trim().toLowerCase() + "%";
                Subquery<Long> skuSubquery = query.subquery(Long.class);
                Root<ProductVariant> skuVariant = skuSubquery.from(ProductVariant.class);
                skuSubquery.select(skuVariant.get("id")).where(
                        cb.equal(skuVariant.get("product"), root),
                        cb.like(cb.lower(skuVariant.get("sku")), pattern)
                );

                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pattern),
                        cb.like(cb.lower(root.get("slug")), pattern),
                        cb.exists(skuSubquery)
                ));
            }

            if (categoryId != null) {
                predicates.add(cb.equal(root.get("category").get("id"), categoryId));
            }

            if (brandId != null) {
                predicates.add(cb.equal(root.get("brand").get("id"), brandId));
            }

            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
