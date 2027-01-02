package com.utecommerce.service.impl;

import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.dto.admin.PlatformPromotionRequest;
import com.utecommerce.dto.vendor.StoreRegisterRequest;
import com.utecommerce.dto.vendor.VendorProductRequest;
import com.utecommerce.dto.vendor.VendorRevenueSummaryDTO;
import com.utecommerce.entity.Category;
import com.utecommerce.entity.NotificationType;
import com.utecommerce.entity.Order;
import com.utecommerce.entity.OrderStatus;
import com.utecommerce.entity.Product;
import com.utecommerce.entity.ProductImage;
import com.utecommerce.entity.ProductVariant;
import com.utecommerce.entity.Promotion;
import com.utecommerce.entity.Store;
import com.utecommerce.entity.StoreStatus;
import com.utecommerce.entity.User;
import com.utecommerce.repository.CategoryRepository;
import com.utecommerce.repository.OrderRepository;
import com.utecommerce.repository.ProductRepository;
import com.utecommerce.repository.PromotionRepository;
import com.utecommerce.repository.StoreFollowRepository;
import com.utecommerce.repository.StoreRepository;
import com.utecommerce.repository.UserRepository;
import com.utecommerce.service.CloudinaryService;
import com.utecommerce.service.NotificationService;
import com.utecommerce.service.OrderService;
import com.utecommerce.service.VendorService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class VendorServiceImpl implements VendorService {

    private final StoreRepository storeRepository;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final OrderRepository orderRepository;
    private final PromotionRepository promotionRepository;
    private final StoreFollowRepository storeFollowRepository;
    private final OrderService orderService;
    private final CloudinaryService cloudinaryService;
    private final NotificationService notificationService;

    @Override
    @Transactional
    public Store registerStore(Long userId, StoreRegisterRequest request) {
        User owner = userRepository.findById(userId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy tài khoản người dùng."));

        List<Store> existing = storeRepository.findByOwnerId(userId);
        if (!existing.isEmpty()) {
            throw BusinessException.conflict("Tài khoản của bạn đã đăng ký cửa hàng \"" + existing.get(0).getName() + "\".");
        }

        String name = request.getName().trim();
        if (storeRepository.existsByNameIgnoreCase(name)) {
            throw BusinessException.conflict("Tên cửa hàng \"" + name + "\" đã được sử dụng.");
        }

        String baseSlug = toSlug(name);
        String slug = storeRepository.existsBySlug(baseSlug)
                ? baseSlug + "-" + UUID.randomUUID().toString().substring(0, 6)
                : baseSlug;

        Store store = storeRepository.save(Store.builder()
                .name(name)
                .slug(slug)
                .description(request.getDescription())
                .avatarUrl(blankToNull(request.getAvatarUrl()))
                .coverUrl(blankToNull(request.getCoverUrl()))
                .owner(owner)
                .status(StoreStatus.PENDING)
                .isOpen(true)
                .build());

        notificationService.notifyAdmins(
                NotificationType.SYSTEM,
                store.getId(),
                "/admin/stores?status=PENDING",
                "Hồ sơ mở Shop mới: " + store.getName(),
                "Người dùng " + owner.getFullName() + " (" + owner.getEmail() + ") vừa gửi yêu cầu mở cửa hàng."
        );

        log.info("User {} submitted new store registration id={} name={}", userId, store.getId(), store.getName());
        return store;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Store> findStoreByOwner(Long userId) {
        return storeRepository.findByOwnerId(userId).stream().findFirst();
    }

    @Override
    @Transactional(readOnly = true)
    public Store requireOwnedStore(Long userId) {
        return findStoreByOwner(userId)
                .orElseThrow(() -> BusinessException.notFound("Bạn chưa sở hữu cửa hàng nào. Vui lòng đăng ký mở Shop trước."));
    }

    @Override
    @Transactional
    public Store updateMyStore(Long userId, StoreRegisterRequest request, Boolean isOpen) {
        Store store = requireOwnedStore(userId);
        String newName = request.getName().trim();
        if (!store.getName().equalsIgnoreCase(newName) && storeRepository.existsByNameIgnoreCase(newName)) {
            throw BusinessException.conflict("Tên cửa hàng \"" + newName + "\" đã tồn tại.");
        }
        store.setName(newName);
        store.setDescription(request.getDescription());
        store.setAvatarUrl(blankToNull(request.getAvatarUrl()));
        store.setCoverUrl(blankToNull(request.getCoverUrl()));
        if (request.getCity() != null && !request.getCity().isBlank()) {
            store.setCity(request.getCity().trim());
        }
        if (request.getAddress() != null) {
            store.setAddress(blankToNull(request.getAddress()));
        }
        if (request.getPhone() != null) {
            store.setPhone(blankToNull(request.getPhone()));
        }
        if (request.getOpeningHours() != null && !request.getOpeningHours().isBlank()) {
            store.setOpeningHours(request.getOpeningHours().trim());
        }
        if (request.getStoreType() != null) {
            store.setStoreType(request.getStoreType());
        }
        if (request.getLatitude() != null && request.getLongitude() != null) {
            store.setLatitude(request.getLatitude());
            store.setLongitude(request.getLongitude());
        }
        if (request.getSupportClickCollect() != null) {
            store.setSupportClickCollect(request.getSupportClickCollect());
        }
        if (request.getHasParking() != null) {
            store.setHasParking(request.getHasParking());
        }
        if (request.getSupportAlteration() != null) {
            store.setSupportAlteration(request.getSupportAlteration());
        }
        if (request.getSupportInStoreExchange() != null) {
            store.setSupportInStoreExchange(request.getSupportInStoreExchange());
        }
        if (isOpen != null) {
            store.setIsOpen(isOpen);
        }
        return storeRepository.save(store);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<Store> getPublicActiveStores(String keyword, Pageable pageable) {
        return storeRepository.searchAdminStores(StoreStatus.ACTIVE, blankToNull(keyword), pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public Store getPublicStoreBySlug(String slug) {
        Store store = storeRepository.findBySlug(slug)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy cửa hàng."));
        if (store.getStatus() != StoreStatus.ACTIVE) {
            throw BusinessException.notFound("Cửa hàng hiện chưa hoạt động.");
        }
        return store;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Product> getPublicStoreProducts(Long storeId) {
        return productRepository.findByStoreIdAndStatusAndApprovedTrueAndDeletedAtIsNullOrderBySoldCountDesc(
                storeId, Product.ProductStatus.ACTIVE);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<Product> getMyStoreProducts(Long userId, Pageable pageable) {
        Store store = requireOwnedStore(userId);
        return productRepository.findByStoreIdAndDeletedAtIsNullOrderByCreatedAtDesc(store.getId(), pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public Product getMyStoreProductById(Long userId, Long productId) {
        Store store = requireOwnedStore(userId);
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy sản phẩm."));
        if (product.getStore() == null || !product.getStore().getId().equals(store.getId())) {
            throw BusinessException.forbidden("Bạn không có quyền xem hoặc chỉnh sửa sản phẩm của Shop khác.");
        }
        return product;
    }

    @Override
    @Transactional
    public Product saveMyProduct(Long userId, Long productId, VendorProductRequest request, MultipartFile imageFile) {
        Store store = requireOwnedStore(userId);
        if (store.getStatus() != StoreStatus.ACTIVE) {
            throw BusinessException.badRequest("Cửa hàng của bạn chưa được duyệt ACTIVE nên chưa thể đăng sản phẩm.");
        }

        Category category = request.getCategoryId() == null
                ? null
                : categoryRepository.findById(request.getCategoryId()).orElse(null);

        Product product;
        if (productId == null) {
            String baseSlug = toSlug(request.getName());
            String slug = baseSlug + "-" + UUID.randomUUID().toString().substring(0, 6);
            product = Product.builder()
                    .name(request.getName().trim())
                    .slug(slug)
                    .basePrice(request.getBasePrice())
                    .category(category)
                    .store(store)
                    .shortDescription(request.getShortDescription())
                    .description(request.getDescription())
                    .status(Product.ProductStatus.ACTIVE)
                    .approved(true)
                    .build();

            ProductVariant defaultVariant = ProductVariant.builder()
                    .product(product)
                    .sku("SHOP" + store.getId() + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase())
                    .size(request.getDefaultSize() != null && !request.getDefaultSize().isBlank() ? request.getDefaultSize().trim() : "M")
                    .color(request.getDefaultColor() != null && !request.getDefaultColor().isBlank() ? request.getDefaultColor().trim() : "Đen")
                    .price(request.getBasePrice())
                    .stockQuantity(request.getInitialStock() != null ? request.getInitialStock() : 20)
                    .active(true)
                    .build();
            product.getVariants().add(defaultVariant);
        } else {
            product = productRepository.findById(productId)
                    .orElseThrow(() -> BusinessException.notFound("Không tìm thấy sản phẩm."));
            if (product.getStore() == null || !product.getStore().getId().equals(store.getId())) {
                throw BusinessException.forbidden("Bạn không có quyền chỉnh sửa sản phẩm của Shop khác.");
            }
            product.setName(request.getName().trim());
            product.setBasePrice(request.getBasePrice());
            product.setCategory(category);
            product.setShortDescription(request.getShortDescription());
            product.setDescription(request.getDescription());
            if (product.getVariants() != null && !product.getVariants().isEmpty()) {
                ProductVariant primary = product.getVariants().get(0);
                if (request.getDefaultSize() != null && !request.getDefaultSize().isBlank()) {
                    primary.setSize(request.getDefaultSize().trim());
                }
                if (request.getDefaultColor() != null && !request.getDefaultColor().isBlank()) {
                    primary.setColor(request.getDefaultColor().trim());
                }
                if (request.getInitialStock() != null && request.getInitialStock() >= 0) {
                    primary.setStockQuantity(request.getInitialStock());
                }
                primary.setPrice(request.getBasePrice());
            }
        }

        if (imageFile != null && !imageFile.isEmpty()) {
            try {
                var uploaded = cloudinaryService.uploadMedia(imageFile, "utecommerce/products");
                product.getImages().add(ProductImage.builder()
                        .product(product)
                        .cloudinaryPublicId(uploaded.getPublicId())
                        .secureUrl(uploaded.getSecureUrl())
                        .isPrimary(product.getImages().isEmpty())
                        .sortOrder(product.getImages().size())
                        .build());
            } catch (RuntimeException ex) {
                log.warn("Could not upload vendor product image: {}", ex.getMessage());
            }
        }

        return productRepository.save(product);
    }

    @Override
    @Transactional
    public Product toggleMyProductStatus(Long userId, Long productId) {
        Store store = requireOwnedStore(userId);
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy sản phẩm."));
        if (product.getStore() == null || !product.getStore().getId().equals(store.getId())) {
            throw BusinessException.forbidden("Bạn không có quyền thao tác sản phẩm của Shop khác.");
        }
        product.setStatus(product.getStatus() == Product.ProductStatus.ACTIVE
                ? Product.ProductStatus.INACTIVE
                : Product.ProductStatus.ACTIVE);
        return productRepository.save(product);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<Order> getMyStoreOrders(Long userId, OrderStatus status, Pageable pageable) {
        Store store = requireOwnedStore(userId);
        return orderRepository.findVendorOrders(store.getId(), status, pageable);
    }

    @Override
    @Transactional
    public Order updateMyStoreOrderStatus(Long userId, Long orderId, OrderStatus newStatus, String note) {
        Store store = requireOwnedStore(userId);
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy đơn hàng."));
        if (order.getStore() == null || !order.getStore().getId().equals(store.getId())) {
            throw BusinessException.forbidden("Bạn chỉ được xử lý đơn hàng thuộc Shop của mình.");
        }
        return orderService.updateOrderStatus(orderId, newStatus, userId, note);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<Promotion> getMyStorePromotions(Long userId, Pageable pageable) {
        Store store = requireOwnedStore(userId);
        return promotionRepository.findByStoreIdOrderByCreatedAtDesc(store.getId(), pageable);
    }

    @Override
    @Transactional
    public Promotion createMyStorePromotion(Long userId, PlatformPromotionRequest request) {
        Store store = requireOwnedStore(userId);
        String code = request.getCode().trim().toUpperCase(Locale.ROOT);
        if (promotionRepository.existsByCodeIgnoreCase(code)) {
            throw BusinessException.conflict("Mã khuyến mãi \"" + code + "\" đã tồn tại.");
        }
        if (request.getEndsAt().isBefore(request.getStartsAt())) {
            throw BusinessException.badRequest("Thời điểm kết thúc phải sau thời điểm bắt đầu.");
        }
        Promotion promo = Promotion.builder()
                .code(code)
                .title(request.getTitle().trim())
                .scope(Promotion.PromotionScope.SHOP)
                .store(store)
                .discountType(request.getDiscountType())
                .percentValue(request.getPercentValue())
                .fixedAmount(request.getFixedAmount())
                .minOrderAmount(request.getMinOrderAmount() != null ? request.getMinOrderAmount() : BigDecimal.ZERO)
                .maxDiscount(request.getMaxDiscount())
                .startsAt(request.getStartsAt())
                .endsAt(request.getEndsAt())
                .usageLimit(request.getUsageLimit())
                .active(request.getActive() == null || request.getActive())
                .build();
        return promotionRepository.save(promo);
    }

    @Override
    @Transactional
    public Promotion toggleMyStorePromotion(Long userId, Long promotionId) {
        Store store = requireOwnedStore(userId);
        Promotion promo = promotionRepository.findById(promotionId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy mã khuyến mãi."));
        if (promo.getStore() == null || !promo.getStore().getId().equals(store.getId())) {
            throw BusinessException.forbidden("Bạn không có quyền thao tác khuyến mãi của Shop khác.");
        }
        promo.setActive(!Boolean.TRUE.equals(promo.getActive()));
        return promotionRepository.save(promo);
    }

    @Override
    @Transactional(readOnly = true)
    public VendorRevenueSummaryDTO getMyStoreRevenueSummary(Long userId) {
        Store store = requireOwnedStore(userId);
        Long storeId = store.getId();
        Object[] row = orderRepository.sumVendorDeliveredFinancials(storeId);
        if (row != null && row.length == 1 && row[0] instanceof Object[] nested) {
            row = nested;
        }
        BigDecimal gross = row != null && row.length > 0 && row[0] instanceof BigDecimal b ? b : BigDecimal.ZERO;
        BigDecimal comm = row != null && row.length > 1 && row[1] instanceof BigDecimal b ? b : BigDecimal.ZERO;
        BigDecimal net = row != null && row.length > 2 && row[2] instanceof BigDecimal b ? b : BigDecimal.ZERO;

        long shippingCount = orderRepository.countByStoreIdAndStatus(storeId, OrderStatus.READY_FOR_PICKUP)
                + orderRepository.countByStoreIdAndStatus(storeId, OrderStatus.PICKED_UP)
                + orderRepository.countByStoreIdAndStatus(storeId, OrderStatus.SHIPPED);

        return VendorRevenueSummaryDTO.builder()
                .totalOrders(orderRepository.countByStoreId(storeId))
                .pendingOrders(orderRepository.countByStoreIdAndStatus(storeId, OrderStatus.PENDING_CONFIRMATION))
                .confirmedOrders(orderRepository.countByStoreIdAndStatus(storeId, OrderStatus.CONFIRMED))
                .shippingOrders(shippingCount)
                .deliveredOrders(orderRepository.countByStoreIdAndStatus(storeId, OrderStatus.DELIVERED))
                .cancelledOrders(orderRepository.countByStoreIdAndStatus(storeId, OrderStatus.CANCELLED))
                .returnedOrders(orderRepository.countByStoreIdAndStatus(storeId, OrderStatus.RETURNED)
                        + orderRepository.countByStoreIdAndStatus(storeId, OrderStatus.RETURN_REQUESTED))
                .grossRevenue(gross)
                .appCommissionDeducted(comm)
                .netRevenue(net)
                .walletBalance(store.getWalletBalance() != null ? store.getWalletBalance() : BigDecimal.ZERO)
                .commissionRatePercent(store.getCommission() != null ? store.getCommission().getRatePercent() : BigDecimal.ZERO)
                .followerCount(storeFollowRepository.countByStoreId(storeId))
                .productCount(productRepository.findByStoreIdAndDeletedAtIsNullOrderByCreatedAtDesc(
                        storeId, Pageable.ofSize(1)).getTotalElements())
                .build();
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private String toSlug(String input) {
        String normalized = Normalizer.normalize(input == null ? "shop" : input, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replace('đ', 'd')
                .replace('Đ', 'd')
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        return normalized.isBlank() ? "shop-" + System.currentTimeMillis() : normalized;
    }
}
