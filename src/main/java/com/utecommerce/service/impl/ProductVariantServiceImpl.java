package com.utecommerce.service.impl;

import com.utecommerce.dto.product.ProductVariantDTO;
import com.utecommerce.dto.product.ProductVariantFormRequest;
import com.utecommerce.dto.product.VariantSnapshotDTO;
import com.utecommerce.entity.Product;
import com.utecommerce.entity.ProductImage;
import com.utecommerce.entity.ProductVariant;
import com.utecommerce.exception.BusinessException;
import com.utecommerce.exception.ResourceNotFoundException;
import com.utecommerce.repository.ProductRepository;
import com.utecommerce.repository.ProductVariantRepository;
import com.utecommerce.service.ProductVariantService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ProductVariantServiceImpl implements ProductVariantService {

    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;

    @Override
    @Transactional(readOnly = true)
    public List<ProductVariantDTO> getVariantsByProductId(Long productId) {
        return variantRepository.findByProductIdOrderBySizeAscColorAscIdAsc(productId).stream()
                .map(this::mapToDTO)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public ProductVariantDTO addVariant(Long productId, ProductVariantFormRequest request) {
        Product product = productRepository.findByIdAndDeletedAtIsNull(productId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy sản phẩm với ID: " + productId));

        validateVariantFields(request);
        String normalizedSku = normalizeSku(request.getSku());

        if (variantRepository.existsBySkuIgnoreCase(normalizedSku)) {
            throw new BusinessException("DUPLICATE_SKU", "Mã SKU đã tồn tại trong hệ thống: " + normalizedSku);
        }

        ProductVariant variant = ProductVariant.builder()
                .product(product)
                .sku(normalizedSku)
                .size(request.getSize().trim().toUpperCase(Locale.ROOT))
                .color(request.getColor().trim())
                .price(request.getPrice())
                .stockQuantity(request.getStockQuantity())
                .active(request.getActive() == null || request.getActive())
                .build();

        ProductVariant saved = variantRepository.save(variant);
        return mapToDTO(saved);
    }

    @Override
    @Transactional
    public ProductVariantDTO updateVariant(Long productId, Long variantId, ProductVariantFormRequest request) {
        ProductVariant variant = variantRepository.findByIdAndProductId(variantId, productId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy biến thể với ID: " + variantId));

        validateVariantFields(request);
        String normalizedSku = normalizeSku(request.getSku());

        if (variantRepository.existsBySkuIgnoreCaseAndIdNot(normalizedSku, variantId)) {
            throw new BusinessException("DUPLICATE_SKU", "Mã SKU đã thuộc về một biến thể khác: " + normalizedSku);
        }

        variant.setSku(normalizedSku);
        variant.setSize(request.getSize().trim().toUpperCase(Locale.ROOT));
        variant.setColor(request.getColor().trim());
        variant.setPrice(request.getPrice());
        variant.setStockQuantity(request.getStockQuantity());
        variant.setActive(request.getActive() == null || request.getActive());

        ProductVariant saved = variantRepository.save(variant);
        return mapToDTO(saved);
    }

    @Override
    @Transactional
    public ProductVariantDTO updateStock(Long variantId, Integer newStockQuantity) {
        if (newStockQuantity == null || newStockQuantity < 0) {
            throw new BusinessException("INVALID_STOCK", "Số lượng tồn kho phải là số nguyên lớn hơn hoặc bằng 0.");
        }
        ProductVariant variant = variantRepository.findById(variantId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy biến thể với ID: " + variantId));

        variant.setStockQuantity(newStockQuantity);
        ProductVariant saved = variantRepository.save(variant);
        return mapToDTO(saved);
    }

    @Override
    @Transactional
    public boolean deleteOrDeactivateVariant(Long productId, Long variantId) {
        ProductVariant variant = variantRepository.findByIdAndProductId(variantId, productId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy biến thể với ID: " + variantId));

        boolean inOrders = variantRepository.isReferencedInOrders(variantId);
        boolean inCarts = variantRepository.isReferencedInCarts(variantId);

        if (inOrders || inCarts) {
            variant.setActive(false);
            variantRepository.save(variant);
            return false;
        }

        variantRepository.delete(variant);
        return true;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ProductVariantDTO> getLowStockVariants(int threshold, Pageable pageable) {
        int safeThreshold = Math.max(0, threshold);
        return variantRepository.findLowStockVariants(safeThreshold, pageable)
                .map(this::mapToDTO);
    }

    @Override
    @Transactional(readOnly = true)
    public long countLowStockVariants(int threshold) {
        return variantRepository.countLowStockVariants(Math.max(0, threshold));
    }

    @Override
    @Transactional(readOnly = true)
    public VariantSnapshotDTO getVariantSnapshot(Long variantId) {
        ProductVariant variant = variantRepository.findById(variantId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy biến thể với ID: " + variantId));
        return toSnapshot(variant);
    }

    @Override
    @Transactional(readOnly = true)
    public List<VariantSnapshotDTO> getVariantSnapshots(Collection<Long> variantIds) {
        if (variantIds == null || variantIds.isEmpty()) {
            return Collections.emptyList();
        }
        return variantRepository.findByIdIn(variantIds).stream()
                .map(this::toSnapshot)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public void decrementStockAtomically(Long variantId, int quantity) {
        if (quantity <= 0) {
            throw new BusinessException("INVALID_QUANTITY", "Số lượng đặt mua phải lớn hơn 0.");
        }
        int updated = variantRepository.decrementStockAtomically(variantId, quantity);
        if (updated != 1) {
            throw new BusinessException("INSUFFICIENT_STOCK",
                    "Biến thể không đủ tồn kho hoặc đã ngừng kinh doanh (variantId=" + variantId + ").");
        }
    }

    @Override
    @Transactional
    public void restoreStockAtomically(Long variantId, int quantity) {
        if (quantity <= 0) {
            throw new BusinessException("INVALID_QUANTITY", "Số lượng hoàn kho phải lớn hơn 0.");
        }
        int updated = variantRepository.restoreStockAtomically(variantId, quantity);
        if (updated != 1) {
            throw new ResourceNotFoundException("Không tìm thấy biến thể để hoàn tồn kho (variantId=" + variantId + ").");
        }
    }

    private void validateVariantFields(ProductVariantFormRequest request) {
        if (request.getSku() == null || request.getSku().isBlank()) {
            throw new BusinessException("INVALID_SKU", "Mã SKU không được để trống.");
        }
        if (request.getSize() == null || request.getSize().isBlank()) {
            throw new BusinessException("INVALID_SIZE", "Kích thước (Size) không được để trống.");
        }
        if (request.getColor() == null || request.getColor().isBlank()) {
            throw new BusinessException("INVALID_COLOR", "Màu sắc không được để trống.");
        }
        if (request.getPrice() == null || request.getPrice().compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException("INVALID_PRICE", "Giá biến thể phải lớn hơn 0.");
        }
        if (request.getStockQuantity() == null || request.getStockQuantity() < 0) {
            throw new BusinessException("INVALID_STOCK", "Số lượng tồn kho không được âm.");
        }
    }

    private String normalizeSku(String sku) {
        return sku.trim().replaceAll("\\s+", "-").toUpperCase(Locale.ROOT);
    }

    private ProductVariantDTO mapToDTO(ProductVariant variant) {
        Product product = variant.getProduct();
        return ProductVariantDTO.builder()
                .id(variant.getId())
                .productId(product != null ? product.getId() : null)
                .productName(product != null ? product.getName() : null)
                .productSlug(product != null ? product.getSlug() : null)
                .sku(variant.getSku())
                .size(variant.getSize())
                .color(variant.getColor())
                .price(variant.getPrice())
                .stockQuantity(variant.getStockQuantity())
                .active(variant.getActive())
                .version(variant.getVersion())
                .build();
    }

    private VariantSnapshotDTO toSnapshot(ProductVariant variant) {
        Product product = variant.getProduct();
        String primaryImageUrl = null;
        if (product != null && product.getImages() != null && !product.getImages().isEmpty()) {
            primaryImageUrl = product.getImages().stream()
                    .filter(img -> Boolean.TRUE.equals(img.getIsPrimary()))
                    .map(ProductImage::getSecureUrl)
                    .findFirst()
                    .orElse(product.getImages().get(0).getSecureUrl());
        }

        return VariantSnapshotDTO.builder()
                .variantId(variant.getId())
                .productId(product != null ? product.getId() : null)
                .sku(variant.getSku())
                .productName(product != null ? product.getName() : null)
                .productSlug(product != null ? product.getSlug() : null)
                .size(variant.getSize())
                .color(variant.getColor())
                .unitPrice(variant.getPrice())
                .active(Boolean.TRUE.equals(variant.getActive()))
                .productActive(product != null && product.isPubliclyVisible())
                .availableQuantity(variant.getStockQuantity() != null ? variant.getStockQuantity() : 0)
                .primaryImageUrl(primaryImageUrl)
                .version(variant.getVersion())
                .build();
    }
}
