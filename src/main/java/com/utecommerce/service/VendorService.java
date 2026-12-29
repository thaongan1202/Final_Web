package com.utecommerce.service;

import com.utecommerce.dto.admin.PlatformPromotionRequest;
import com.utecommerce.dto.vendor.StoreRegisterRequest;
import com.utecommerce.dto.vendor.VendorProductRequest;
import com.utecommerce.dto.vendor.VendorRevenueSummaryDTO;
import com.utecommerce.entity.Order;
import com.utecommerce.entity.OrderStatus;
import com.utecommerce.entity.Product;
import com.utecommerce.entity.Promotion;
import com.utecommerce.entity.Store;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Optional;

public interface VendorService {

    Store registerStore(Long userId, StoreRegisterRequest request);

    Optional<Store> findStoreByOwner(Long userId);

    Store requireOwnedStore(Long userId);

    Store updateMyStore(Long userId, StoreRegisterRequest request, Boolean isOpen);

    Page<Store> getPublicActiveStores(String keyword, Pageable pageable);

    Store getPublicStoreBySlug(String slug);

    List<Product> getPublicStoreProducts(Long storeId);

    Page<Product> getMyStoreProducts(Long userId, Pageable pageable);

    Product getMyStoreProductById(Long userId, Long productId);

    Product saveMyProduct(Long userId, Long productId, VendorProductRequest request, MultipartFile imageFile);

    Product toggleMyProductStatus(Long userId, Long productId);

    Page<Order> getMyStoreOrders(Long userId, OrderStatus status, Pageable pageable);

    Order updateMyStoreOrderStatus(Long userId, Long orderId, OrderStatus newStatus, String note);

    Page<Promotion> getMyStorePromotions(Long userId, Pageable pageable);

    Promotion createMyStorePromotion(Long userId, PlatformPromotionRequest request);

    Promotion toggleMyStorePromotion(Long userId, Long promotionId);

    VendorRevenueSummaryDTO getMyStoreRevenueSummary(Long userId);
}
