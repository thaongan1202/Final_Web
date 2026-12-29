package com.utecommerce.service;

import com.utecommerce.dto.admin.CategoryFormRequest;
import com.utecommerce.dto.admin.CommissionRequest;
import com.utecommerce.dto.admin.PlatformPromotionRequest;
import com.utecommerce.dto.admin.ShippingCarrierRequest;
import com.utecommerce.entity.Category;
import com.utecommerce.entity.Commission;
import com.utecommerce.entity.Product;
import com.utecommerce.entity.Promotion;
import com.utecommerce.entity.Role;
import com.utecommerce.entity.ShippingCarrier;
import com.utecommerce.entity.Store;
import com.utecommerce.entity.StoreStatus;
import com.utecommerce.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface AdminMarketplaceService {

    // Users
    Page<User> searchUsers(String keyword, Role role, Boolean active, Pageable pageable);
    User toggleUserActive(Long targetUserId, Long actorUserId);
    User changeUserRole(Long targetUserId, Role newRole, Long actorUserId);

    // Stores
    Page<Store> searchStores(StoreStatus status, String keyword, Pageable pageable);
    List<Store> getAllStores();
    Store approveStore(Long storeId, Long commissionId, String adminNote);
    Store updateStoreStatus(Long storeId, StoreStatus newStatus, String adminNote);
    Store assignStoreCommission(Long storeId, Long commissionId);

    // Products moderation per Store
    Page<Product> searchProducts(Long storeId, Long categoryId, Boolean approved, String keyword, Pageable pageable);
    Product updateProductApproval(Long productId, boolean approved);

    // Categories
    List<Category> getAllCategories();
    Category saveCategory(Long categoryId, CategoryFormRequest request);
    Category toggleCategory(Long categoryId);
    void deleteCategory(Long categoryId);

    // App Commissions
    List<Commission> getAllCommissions();
    List<Commission> getActiveCommissions();
    Commission saveCommission(Long commissionId, CommissionRequest request);
    Commission toggleCommission(Long commissionId);

    // Shipping Carriers
    List<ShippingCarrier> getAllCarriers();
    ShippingCarrier saveCarrier(Long carrierId, ShippingCarrierRequest request);
    ShippingCarrier toggleCarrier(Long carrierId);

    // Platform Promotions (% product discount, fixed amount, shipping discount)
    Page<Promotion> getPlatformPromotions(Pageable pageable);
    Promotion getPlatformPromotionById(Long promotionId);
    Promotion savePlatformPromotion(Long promotionId, PlatformPromotionRequest request);
    Promotion togglePlatformPromotion(Long promotionId);
    Promotion togglePromotionHomeBanner(Long promotionId);
}
