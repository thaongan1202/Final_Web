package com.utecommerce.service;

import com.utecommerce.dto.product.ProductVariantDTO;
import com.utecommerce.dto.product.ProductVariantFormRequest;
import com.utecommerce.dto.product.VariantSnapshotDTO;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Collection;
import java.util.List;

public interface ProductVariantService {

    List<ProductVariantDTO> getVariantsByProductId(Long productId);

    ProductVariantDTO addVariant(Long productId, ProductVariantFormRequest request);

    ProductVariantDTO updateVariant(Long productId, Long variantId, ProductVariantFormRequest request);

    ProductVariantDTO updateStock(Long variantId, Integer newStockQuantity);

    /**
     * Xóa biến thể nếu chưa phát sinh đơn hàng/giỏ hàng; ngược lại chuyển active = false để bảo toàn snapshot đơn hàng.
     * @return true nếu đã xóa hẳn, false nếu chuyển sang ngừng bán (deactivated).
     */
    boolean deleteOrDeactivateVariant(Long productId, Long variantId);

    Page<ProductVariantDTO> getLowStockVariants(int threshold, Pageable pageable);

    long countLowStockVariants(int threshold);

    // Cart / Checkout / Order
    VariantSnapshotDTO getVariantSnapshot(Long variantId);

    List<VariantSnapshotDTO> getVariantSnapshots(Collection<Long> variantIds);

    void decrementStockAtomically(Long variantId, int quantity);

    void restoreStockAtomically(Long variantId, int quantity);
}
