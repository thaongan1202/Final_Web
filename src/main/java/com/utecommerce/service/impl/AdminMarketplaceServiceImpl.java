package com.utecommerce.service.impl;

import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.dto.admin.CategoryFormRequest;
import com.utecommerce.dto.admin.CommissionRequest;
import com.utecommerce.dto.admin.PlatformPromotionRequest;
import com.utecommerce.dto.admin.ShippingCarrierRequest;
import com.utecommerce.entity.Category;
import com.utecommerce.entity.Commission;
import com.utecommerce.entity.NotificationType;
import com.utecommerce.entity.Product;
import com.utecommerce.entity.Promotion;
import com.utecommerce.entity.Role;
import com.utecommerce.entity.ShippingCarrier;
import com.utecommerce.entity.Store;
import com.utecommerce.entity.StoreStatus;
import com.utecommerce.entity.User;
import com.utecommerce.repository.CategoryRepository;
import com.utecommerce.repository.CommissionRepository;
import com.utecommerce.repository.ProductRepository;
import com.utecommerce.repository.PromotionRepository;
import com.utecommerce.repository.ShippingCarrierRepository;
import com.utecommerce.repository.StoreRepository;
import com.utecommerce.repository.UserRepository;
import com.utecommerce.service.AdminMarketplaceService;
import com.utecommerce.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Slf4j
public class AdminMarketplaceServiceImpl implements AdminMarketplaceService {

    private final UserRepository userRepository;
    private final StoreRepository storeRepository;
    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final CommissionRepository commissionRepository;
    private final ShippingCarrierRepository carrierRepository;
    private final PromotionRepository promotionRepository;
    private final NotificationService notificationService;

    @Override
    @Transactional(readOnly = true)
    public Page<User> searchUsers(String keyword, Role role, Boolean active, Pageable pageable) {
        String cleanKw = (keyword != null && !keyword.isBlank()) ? keyword.trim() : null;
        return userRepository.searchAdminUsers(cleanKw, role, active, pageable);
    }

    @Override
    @Transactional
    public User toggleUserActive(Long targetUserId, Long actorUserId) {
        if (targetUserId.equals(actorUserId)) {
            throw BusinessException.badRequest("Không thể tự khóa tài khoản của chính bạn.");
        }
        User user = userRepository.findById(targetUserId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy người dùng."));
        user.setActive(!Boolean.TRUE.equals(user.getActive()));
        return userRepository.saveAndFlush(user);
    }

    @Override
    @Transactional
    public User changeUserRole(Long targetUserId, Role newRole, Long actorUserId) {
        if (newRole == null) {
            throw BusinessException.badRequest("Vai trò không hợp lệ.");
        }
        if (targetUserId.equals(actorUserId) && newRole != Role.ROLE_ADMIN) {
            throw BusinessException.badRequest("Không thể tự hạ quyền Admin của chính bạn.");
        }
        User user = userRepository.findById(targetUserId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy người dùng."));
        user.setRole(newRole);
        return userRepository.saveAndFlush(user);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<Store> searchStores(StoreStatus status, String keyword, Pageable pageable) {
        String cleanKw = (keyword != null && !keyword.isBlank()) ? keyword.trim() : null;
        return storeRepository.searchAdminStores(status, cleanKw, pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Store> getAllStores() {
        return storeRepository.findAll();
    }

    @Override
    @Transactional
    public Store approveStore(Long storeId, Long commissionId, String adminNote) {
        Store store = storeRepository.findByIdWithDetails(storeId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy cửa hàng."));

        Commission commission = null;
        if (commissionId != null) {
            commission = commissionRepository.findById(commissionId)
                    .orElseThrow(() -> BusinessException.notFound("Không tìm thấy gói chiết khấu."));
        } else if (store.getCommission() == null) {
            commission = commissionRepository.findByActiveTrueOrderByRatePercentAsc()
                    .stream().findFirst().orElse(null);
        }

        if (commission != null) {
            store.setCommission(commission);
        }
        store.setStatus(StoreStatus.ACTIVE);
        if (adminNote != null && !adminNote.isBlank()) {
            store.setAdminNote(adminNote.trim());
        }

        User owner = store.getOwner();
        if (owner.getRole() == Role.ROLE_USER) {
            owner.setRole(Role.ROLE_VENDOR);
            userRepository.save(owner);
        }

        Store saved = storeRepository.saveAndFlush(store);
        notificationService.notifyUser(
                owner.getId(),
                NotificationType.STORE_APPROVED,
                saved.getId(),
                "/vendor/store",
                "Cửa hàng \"" + saved.getName() + "\" đã được duyệt!",
                "Chúc mừng! Shop của bạn đã được cấp phép hoạt động trên sàn UTECommerce."
        );
        log.info("Approved store id={} owner={}", saved.getId(), owner.getEmail());
        return saved;
    }

    @Override
    @Transactional
    public Store updateStoreStatus(Long storeId, StoreStatus newStatus, String adminNote) {
        if (newStatus == null) {
            throw BusinessException.badRequest("Trạng thái cửa hàng không hợp lệ.");
        }
        if (newStatus == StoreStatus.ACTIVE) {
            return approveStore(storeId, null, adminNote);
        }
        if ((newStatus == StoreStatus.SUSPENDED || newStatus == StoreStatus.REJECTED)
                && (adminNote == null || adminNote.isBlank())) {
            throw BusinessException.badRequest("Vui lòng nhập lý do khi tạm khóa hoặc từ chối cửa hàng.");
        }

        Store store = storeRepository.findByIdWithDetails(storeId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy cửa hàng."));
        store.setStatus(newStatus);
        if (adminNote != null && !adminNote.isBlank()) {
            store.setAdminNote(adminNote.trim());
        }
        Store saved = storeRepository.saveAndFlush(store);

        notificationService.notifyUser(
                store.getOwner().getId(),
                NotificationType.STORE_SUSPENDED,
                saved.getId(),
                "/account/notifications",
                "Cập nhật trạng thái Shop \"" + saved.getName() + "\"",
                "Trạng thái cửa hàng đã chuyển sang " + newStatus + ". Ghi chú: " + saved.getAdminNote()
        );
        return saved;
    }

    @Override
    @Transactional
    public Store assignStoreCommission(Long storeId, Long commissionId) {
        Store store = storeRepository.findByIdWithDetails(storeId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy cửa hàng."));
        Commission commission = commissionRepository.findById(commissionId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy gói chiết khấu."));
        store.setCommission(commission);
        return storeRepository.saveAndFlush(store);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<Product> searchProducts(
            Long storeId, Long categoryId, Boolean approved, String keyword, Pageable pageable) {
        String cleanKw = (keyword != null && !keyword.isBlank()) ? keyword.trim() : null;
        return productRepository.searchAdminProducts(storeId, categoryId, approved, cleanKw, pageable);
    }

    @Override
    @Transactional
    public Product updateProductApproval(Long productId, boolean approved) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy sản phẩm."));
        product.setApproved(approved);
        if (!approved) {
            product.setStatus(Product.ProductStatus.INACTIVE);
        } else if (product.getStatus() == Product.ProductStatus.INACTIVE) {
            product.setStatus(Product.ProductStatus.ACTIVE);
        }
        Product saved = productRepository.saveAndFlush(product);

        if (saved.getStore() != null && saved.getStore().getOwner() != null) {
            notificationService.notifyUser(
                    saved.getStore().getOwner().getId(),
                    NotificationType.SYSTEM,
                    saved.getId(),
                    "/vendor/products",
                    approved ? "Sản phẩm đã được duyệt mở bán" : "Sản phẩm bị tạm khóa kiểm duyệt",
                    "Sản phẩm \"" + saved.getName() + "\" đã được quản trị viên "
                            + (approved ? "cấp phép hiển thị." : "tạm khóa do vi phạm chính sách sàn.")
            );
        }
        return saved;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Category> getAllCategories() {
        return categoryRepository.findAllByOrderByNameAsc();
    }

    @Override
    @Transactional
    public Category saveCategory(Long categoryId, CategoryFormRequest request) {
        String slug = (request.getSlug() != null && !request.getSlug().isBlank())
                ? slugify(request.getSlug())
                : slugify(request.getName());

        Category category;
        if (categoryId != null) {
            category = categoryRepository.findById(categoryId)
                    .orElseThrow(() -> BusinessException.notFound("Không tìm thấy danh mục."));
            categoryRepository.findBySlug(slug).ifPresent(existing -> {
                if (!existing.getId().equals(categoryId)) {
                    throw BusinessException.conflict("Slug danh mục đã tồn tại: " + slug);
                }
            });
        } else {
            if (categoryRepository.existsBySlug(slug)) {
                throw BusinessException.conflict("Slug danh mục đã tồn tại: " + slug);
            }
            category = new Category();
        }

        Category parent = null;
        if (request.getParentId() != null) {
            if (categoryId != null && categoryId.equals(request.getParentId())) {
                throw BusinessException.badRequest("Danh mục không thể chọn chính nó làm danh mục cha.");
            }
            parent = categoryRepository.findById(request.getParentId())
                    .orElseThrow(() -> BusinessException.notFound("Không tìm thấy danh mục cha."));
        }

        category.setName(request.getName().trim());
        category.setSlug(slug);
        category.setParent(parent);
        category.setDescription(request.getDescription() != null ? request.getDescription().trim() : null);
        category.setImageUrl(request.getImageUrl() != null && !request.getImageUrl().isBlank()
                ? request.getImageUrl().trim() : null);
        category.setActive(request.getActive() == null || request.getActive());
        return categoryRepository.saveAndFlush(category);
    }

    @Override
    @Transactional
    public Category toggleCategory(Long categoryId) {
        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy danh mục."));
        category.setActive(!Boolean.TRUE.equals(category.getActive()));
        return categoryRepository.saveAndFlush(category);
    }

    @Override
    @Transactional
    public void deleteCategory(Long categoryId) {
        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy danh mục."));
        if (productRepository.countByCategoryId(categoryId) > 0) {
            throw BusinessException.conflict("Không thể xóa danh mục đang có sản phẩm. Vui lòng ẩn danh mục thay vì xóa cứng.");
        }
        if (category.getSubCategories() != null && !category.getSubCategories().isEmpty()) {
            throw BusinessException.conflict("Không thể xóa danh mục đang có danh mục con.");
        }
        categoryRepository.delete(category);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Commission> getAllCommissions() {
        return commissionRepository.findAllByOrderByRatePercentAsc();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Commission> getActiveCommissions() {
        return commissionRepository.findByActiveTrueOrderByRatePercentAsc();
    }

    @Override
    @Transactional
    public Commission saveCommission(Long commissionId, CommissionRequest request) {
        Commission commission;
        if (commissionId != null) {
            commission = commissionRepository.findById(commissionId)
                    .orElseThrow(() -> BusinessException.notFound("Không tìm thấy gói chiết khấu."));
            commissionRepository.findByNameIgnoreCase(request.getName().trim()).ifPresent(existing -> {
                if (!existing.getId().equals(commissionId)) {
                    throw BusinessException.conflict("Tên gói chiết khấu đã tồn tại.");
                }
            });
        } else {
            if (commissionRepository.existsByNameIgnoreCase(request.getName().trim())) {
                throw BusinessException.conflict("Tên gói chiết khấu đã tồn tại.");
            }
            commission = new Commission();
        }

        commission.setName(request.getName().trim());
        commission.setRatePercent(request.getRatePercent());
        commission.setDescription(request.getDescription() != null ? request.getDescription().trim() : null);
        commission.setActive(request.getActive() == null || request.getActive());
        return commissionRepository.saveAndFlush(commission);
    }

    @Override
    @Transactional
    public Commission toggleCommission(Long commissionId) {
        Commission commission = commissionRepository.findById(commissionId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy gói chiết khấu."));
        commission.setActive(!Boolean.TRUE.equals(commission.getActive()));
        return commissionRepository.saveAndFlush(commission);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ShippingCarrier> getAllCarriers() {
        return carrierRepository.findAllByOrderByBaseFeeAsc();
    }

    @Override
    @Transactional
    public ShippingCarrier saveCarrier(Long carrierId, ShippingCarrierRequest request) {
        ShippingCarrier carrier;
        if (carrierId != null) {
            carrier = carrierRepository.findById(carrierId)
                    .orElseThrow(() -> BusinessException.notFound("Không tìm thấy nhà vận chuyển."));
            carrierRepository.findByNameIgnoreCase(request.getName().trim()).ifPresent(existing -> {
                if (!existing.getId().equals(carrierId)) {
                    throw BusinessException.conflict("Tên nhà vận chuyển đã tồn tại.");
                }
            });
        } else {
            if (carrierRepository.existsByNameIgnoreCase(request.getName().trim())) {
                throw BusinessException.conflict("Tên nhà vận chuyển đã tồn tại.");
            }
            carrier = new ShippingCarrier();
        }

        carrier.setName(request.getName().trim());
        carrier.setBaseFee(request.getBaseFee());
        carrier.setEstimatedDays(request.getEstimatedDays());
        carrier.setDescription(request.getDescription() != null ? request.getDescription().trim() : null);
        carrier.setActive(request.getActive() == null || request.getActive());
        return carrierRepository.saveAndFlush(carrier);
    }

    @Override
    @Transactional
    public ShippingCarrier toggleCarrier(Long carrierId) {
        ShippingCarrier carrier = carrierRepository.findById(carrierId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy nhà vận chuyển."));
        carrier.setActive(!Boolean.TRUE.equals(carrier.getActive()));
        return carrierRepository.saveAndFlush(carrier);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<Promotion> getPlatformPromotions(Pageable pageable) {
        Page<Promotion> page = promotionRepository.findByScopeOrderByCreatedAtDesc(Promotion.PromotionScope.PLATFORM, pageable);
        page.getContent().forEach(p -> {
            if (p.getFeaturedProducts() != null) {
                p.getFeaturedProducts().size();
            }
        });
        return page;
    }

    @Override
    @Transactional(readOnly = true)
    public Promotion getPlatformPromotionById(Long promotionId) {
        Promotion promotion = promotionRepository.findById(promotionId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy chương trình khuyến mãi."));
        if (promotion.getScope() != Promotion.PromotionScope.PLATFORM) {
            throw BusinessException.badRequest("Chỉ được chỉnh sửa khuyến mãi toàn sàn tại đây.");
        }
        if (promotion.getFeaturedProducts() != null) {
            promotion.getFeaturedProducts().size();
        }
        return promotion;
    }

    @Override
    @Transactional
    public Promotion savePlatformPromotion(Long promotionId, PlatformPromotionRequest request) {
        if (!request.getEndsAt().isAfter(request.getStartsAt())) {
            throw BusinessException.badRequest("Thời điểm kết thúc phải sau thời điểm bắt đầu.");
        }

        String normalizedCode = request.getCode().trim().toUpperCase(Locale.ROOT);
        if (request.getDiscountType() == Promotion.DiscountType.PERCENTAGE) {
            if (request.getPercentValue() == null || request.getPercentValue() < 1 || request.getPercentValue() > 100) {
                throw BusinessException.badRequest("Khuyến mãi theo % bắt buộc nhập giá trị từ 1 đến 100%.");
            }
        } else {
            if (request.getFixedAmount() == null || request.getFixedAmount().compareTo(BigDecimal.ZERO) <= 0) {
                throw BusinessException.badRequest("Vui lòng nhập số tiền giảm lớn hơn 0.");
            }
        }

        Promotion promotion;
        if (promotionId != null) {
            promotion = promotionRepository.findById(promotionId)
                    .orElseThrow(() -> BusinessException.notFound("Không tìm thấy chương trình khuyến mãi."));
            if (!promotion.getCode().equalsIgnoreCase(normalizedCode)
                    && promotionRepository.existsByCodeIgnoreCase(normalizedCode)) {
                throw BusinessException.conflict("Mã khuyến mãi đã tồn tại: " + normalizedCode);
            }
        } else {
            if (promotionRepository.existsByCodeIgnoreCase(normalizedCode)) {
                throw BusinessException.conflict("Mã khuyến mãi đã tồn tại: " + normalizedCode);
            }
            promotion = new Promotion();
            promotion.setUsageCount(0);
        }

        promotion.setCode(normalizedCode);
        promotion.setTitle(request.getTitle().trim());
        promotion.setScope(Promotion.PromotionScope.PLATFORM);
        promotion.setStore(null);
        promotion.setDiscountType(request.getDiscountType());
        promotion.setPercentValue(request.getDiscountType() == Promotion.DiscountType.PERCENTAGE
                ? request.getPercentValue() : null);
        promotion.setFixedAmount(request.getDiscountType() != Promotion.DiscountType.PERCENTAGE
                ? request.getFixedAmount() : null);
        promotion.setMinOrderAmount(request.getMinOrderAmount() != null ? request.getMinOrderAmount() : BigDecimal.ZERO);
        promotion.setMaxDiscount(request.getMaxDiscount());
        promotion.setStartsAt(request.getStartsAt());
        promotion.setEndsAt(request.getEndsAt());
        promotion.setUsageLimit(request.getUsageLimit());
        promotion.setActive(request.getActive() == null || request.getActive());
        promotion.setFeaturedOnHome(Boolean.TRUE.equals(request.getFeaturedOnHome()));
        promotion.setBannerSubtitle(request.getBannerSubtitle() != null && !request.getBannerSubtitle().isBlank()
                ? request.getBannerSubtitle().trim() : null);
        promotion.setBannerTheme(request.getBannerTheme() != null
                ? request.getBannerTheme() : Promotion.BannerTheme.NEW_YEAR_BLUSH);
        Set<Product> selectedProducts = new LinkedHashSet<>();
        if (request.getFeaturedProductIds() != null && !request.getFeaturedProductIds().isEmpty()) {
            List<Product> found = productRepository.findAllById(request.getFeaturedProductIds());
            for (Long pid : request.getFeaturedProductIds()) {
                found.stream()
                        .filter(prod -> prod.getId().equals(pid) && prod.isPubliclyVisible())
                        .findFirst()
                        .ifPresent(selectedProducts::add);
            }
        }
        promotion.getFeaturedProducts().clear();
        promotion.getFeaturedProducts().addAll(selectedProducts);
        return promotionRepository.saveAndFlush(promotion);
    }

    @Override
    @Transactional
    public Promotion togglePlatformPromotion(Long promotionId) {
        Promotion promotion = promotionRepository.findById(promotionId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy chương trình khuyến mãi."));
        promotion.setActive(!Boolean.TRUE.equals(promotion.getActive()));
        return promotionRepository.saveAndFlush(promotion);
    }

    @Override
    @Transactional
    public Promotion togglePromotionHomeBanner(Long promotionId) {
        Promotion promotion = promotionRepository.findById(promotionId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy chương trình khuyến mãi."));
        if (promotion.getScope() != Promotion.PromotionScope.PLATFORM) {
            throw BusinessException.badRequest("Chỉ khuyến mãi toàn sàn mới được ghim lên Banner Trang chủ.");
        }
        promotion.setFeaturedOnHome(!Boolean.TRUE.equals(promotion.getFeaturedOnHome()));
        if (promotion.getBannerTheme() == null) {
            promotion.setBannerTheme(Promotion.BannerTheme.RED);
        }
        return promotionRepository.saveAndFlush(promotion);
    }

    private String slugify(String input) {
        String normalized = Normalizer.normalize(input.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
                .replace('đ', 'd')
                .replace('Đ', 'd')
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-|-$)", "");
        return normalized.isBlank() ? "danh-muc-" + System.currentTimeMillis() : normalized;
    }
}
