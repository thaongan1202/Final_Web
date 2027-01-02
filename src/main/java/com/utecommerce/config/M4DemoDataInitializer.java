package com.utecommerce.config;

import com.utecommerce.entity.Brand;
import com.utecommerce.entity.Category;
import com.utecommerce.entity.Commission;
import com.utecommerce.entity.Notification;
import com.utecommerce.entity.NotificationAudience;
import com.utecommerce.entity.NotificationType;
import com.utecommerce.entity.Order;
import com.utecommerce.entity.OrderItem;
import com.utecommerce.entity.OrderStatus;
import com.utecommerce.entity.OrderStatusHistory;
import com.utecommerce.entity.Product;
import com.utecommerce.entity.ProductImage;
import com.utecommerce.entity.ProductVariant;
import com.utecommerce.entity.Promotion;
import com.utecommerce.entity.ReviewStatus;
import com.utecommerce.entity.Role;
import com.utecommerce.entity.ShippingCarrier;
import com.utecommerce.entity.Store;
import com.utecommerce.entity.StoreStatus;
import com.utecommerce.entity.User;
import com.utecommerce.repository.BrandRepository;
import com.utecommerce.repository.CategoryRepository;
import com.utecommerce.repository.CommissionRepository;
import com.utecommerce.repository.NotificationRepository;
import com.utecommerce.repository.OrderRepository;
import com.utecommerce.repository.ProductRepository;
import com.utecommerce.repository.ProductVariantRepository;
import com.utecommerce.repository.PromotionRepository;
import com.utecommerce.repository.ReviewRepository;
import com.utecommerce.repository.ShippingCarrierRepository;
import com.utecommerce.repository.StoreRepository;
import com.utecommerce.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Seeds sample multi-vendor marketplace data (Manager/Vendor/Shipper accounts, Commissions,
 * Shipping Carriers, Active & Pending Stores, Platform Promotions, and sample Orders) on a local
 * database so all M4 & Marketplace features can be demonstrated immediately. Disabled in 'test' profile.
 */
@Component
@Profile("!test")
@RequiredArgsConstructor
@Slf4j
public class M4DemoDataInitializer {

    private static final Set<String> SAMPLE_ORDER_CODES =
            Set.of("UTE-2026-0001", "UTE-2026-0002", "UTE-2026-0003", "UTE-2026-0004");

    private final UserRepository userRepository;
    private final CommissionRepository commissionRepository;
    private final ShippingCarrierRepository carrierRepository;
    private final StoreRepository storeRepository;
    private final PromotionRepository promotionRepository;
    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;
    private final OrderRepository orderRepository;
    private final CategoryRepository categoryRepository;
    private final BrandRepository brandRepository;
    private final NotificationRepository notificationRepository;
    private final PasswordEncoder passwordEncoder;
    private final ReviewRepository reviewRepository;
    private final Clock clock;

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void seedDemoData() {
        try {
            ensureRoleUser("admin@utecommerce.com", "admin123", "Quản trị viên UTE", Role.ROLE_ADMIN);
            ensureRoleUser("user@utecommerce.com", "user123", "Nguyễn Văn Sinh Viên", Role.ROLE_USER);
            User manager = ensureRoleUser("manager@utecommerce.com", "manager123", "Quản lý Sàn UTE", Role.ROLE_MANAGER);
            User vendor = ensureRoleUser("vendor@utecommerce.com", "vendor123", "Chủ Shop UTE Official", Role.ROLE_VENDOR);
            User pendingOwner = ensureRoleUser("seller2@utecommerce.com", "seller123", "Nguyễn Thời Trang Trẻ", Role.ROLE_USER);
            User shipper = ensureRoleUser("shipper@utecommerce.com", "shipper123", "Tài Xế Giao Nhanh UTE", Role.ROLE_SHIPPER);
            log.debug("Ensured marketplace demo accounts (manager={}, shipper={})", manager.getEmail(), shipper.getEmail());

            Commission basicComm = ensureCommission("Gói Tiêu Chuẩn (5%)", new BigDecimal("5.00"),
                    "Chiết khấu cơ bản 5% cho cửa hàng thông thường");
            Commission mallComm = ensureCommission("Gói UTE Mall (8%)", new BigDecimal("8.00"),
                    "Chiết khấu 8% dành cho gian hàng chính hãng UTE Mall");

            ShippingCarrier ghn = ensureCarrier("Giao Hàng Nhanh (GHN)", new BigDecimal("25000"), 2,
                    "Giao hỏa tốc nội thành TP.HCM & toàn quốc");
            ensureCarrier("Giao Hàng Tiết Kiệm (GHTK)", new BigDecimal("18000"), 4,
                    "Tiết kiệm chi phí vận chuyển cho sinh viên");
            ensureCarrier("Viettel Post", new BigDecimal("22000"), 3,
                    "Mạng lưới bưu cục phủ sóng 63 tỉnh thành");

            Store officialStore = storeRepository.findBySlug("ute-official-store")
                    .orElseGet(() -> storeRepository.save(Store.builder()
                            .name("UTE Official Store")
                            .slug("ute-official-store")
                            .description("Gian hàng đồng phục & thời trang sinh viên HCMUTE chính hãng.")
                            .owner(vendor)
                            .commission(mallComm)
                            .status(StoreStatus.ACTIVE)
                            .isOpen(true)
                            .ratingAvg(4.9)
                            .build()));
            enrichStoreLocation(officialStore,
                    "TP. Hồ Chí Minh",
                    "Số 1 Võ Văn Ngân, P. Linh Chiểu, TP. Thủ Đức, TP. Hồ Chí Minh",
                    "028 3896 8641",
                    "08:00 – 21:30 hằng ngày",
                    Store.StoreType.UTE_MALL,
                    10.850632, 106.771913,
                    true, true, true, true);

            Store urbanStore = storeRepository.findBySlug("urban-minimal-studio")
                    .orElseGet(() -> storeRepository.save(Store.builder()
                            .name("Urban Minimal Studio")
                            .slug("urban-minimal-studio")
                            .description("Thời trang tối giản, năng động và phụ kiện trẻ trung dành cho giới trẻ.")
                            .owner(ensureRoleUser("vendor2@utecommerce.com", "vendor123", "Minh Quân Urban Studio", Role.ROLE_VENDOR))
                            .commission(basicComm)
                            .status(StoreStatus.ACTIVE)
                            .isOpen(true)
                            .ratingAvg(4.8)
                            .build()));
            enrichStoreLocation(urbanStore,
                    "TP. Hồ Chí Minh",
                    "Tầng 2, Saigon Centre, 67 Lê Lợi, Quận 1, TP. Hồ Chí Minh",
                    "028 3861 4613",
                    "09:30 – 22:00 hằng ngày",
                    Store.StoreType.FLAGSHIP,
                    10.773108, 106.700806,
                    true, true, false, true);

            Store hanoiStore = storeRepository.findBySlug("hanoi-minimal-flagship")
                    .orElseGet(() -> storeRepository.save(Store.builder()
                            .name("Hanoi Minimal Flagship")
                            .slug("hanoi-minimal-flagship")
                            .description("Không gian thời trang LifeWear & áo len thu đông tối giản tại trung tâm Hà Nội.")
                            .owner(ensureRoleUser("vendor3@utecommerce.com", "vendor123", "Hoàng Anh Hanoi Flagship", Role.ROLE_VENDOR))
                            .commission(mallComm)
                            .status(StoreStatus.ACTIVE)
                            .isOpen(true)
                            .ratingAvg(4.9)
                            .build()));
            enrichStoreLocation(hanoiStore,
                    "Hà Nội",
                    "191 Bà Triệu, P. Lê Đại Hành, Q. Hai Bà Trưng, Hà Nội",
                    "024 3974 8899",
                    "09:00 – 22:00 hằng ngày",
                    Store.StoreType.FLAGSHIP,
                    21.011442, 105.849514,
                    true, true, true, true);

            Store danangStore = storeRepository.findBySlug("danang-coastal-studio")
                    .orElseGet(() -> storeRepository.save(Store.builder()
                            .name("Danang Coastal Studio")
                            .slug("danang-coastal-studio")
                            .description("Thời trang linen thoáng mát, áo khoác chống nắng UV & phụ kiện du lịch miền Trung.")
                            .owner(ensureRoleUser("vendor4@utecommerce.com", "vendor123", "Khánh Linh Danang Studio", Role.ROLE_VENDOR))
                            .commission(basicComm)
                            .status(StoreStatus.ACTIVE)
                            .isOpen(true)
                            .ratingAvg(4.7)
                            .build()));
            enrichStoreLocation(danangStore,
                    "Đà Nẵng",
                    "74 Bạch Đằng, P. Hải Châu 1, Q. Hải Châu, Đà Nẵng",
                    "0236 388 9922",
                    "08:30 – 21:30 hằng ngày",
                    Store.StoreType.LOCAL_BRAND,
                    16.067780, 108.224430,
                    true, false, false, true);

            storeRepository.findBySlug("saigon-streetwear-lab")
                    .orElseGet(() -> storeRepository.save(Store.builder()
                            .name("Saigon Streetwear Lab")
                            .slug("saigon-streetwear-lab")
                            .description("Local brand áo thun boxy & hoodie trẻ trung đang chờ duyệt mở shop.")
                            .owner(pendingOwner)
                            .commission(basicComm)
                            .status(StoreStatus.PENDING)
                            .isOpen(true)
                            .city("TP. Hồ Chí Minh")
                            .address("245 Nguyễn Trãi, Quận 1, TP. Hồ Chí Minh")
                            .latitude(10.7689)
                            .longitude(106.6881)
                            .build()));

            ensureCatalogRichProducts(officialStore, urbanStore);
            ensurePlatformPromotions();
            syncRatingsWithReviews();

            Product firstProduct = productRepository.findBySlug("ao-thun-nam-cotton-oversize-ute")
                    .orElseGet(() -> productRepository.findAll().stream().findFirst().orElse(null));
            if (firstProduct == null) {
                return;
            }
            if (firstProduct.getStore() == null || firstProduct.getSoldCount() == null || firstProduct.getSoldCount() < 15) {
                firstProduct.setStore(officialStore);
                firstProduct.setSoldCount(28);
                firstProduct.setApproved(true);
                productRepository.save(firstProduct);
            }
            ensureExtraVariantsForBaseProduct(firstProduct);

            List<ProductVariant> variants = variantRepository.findByProductIdAndActiveTrue(firstProduct.getId());
            if (variants.isEmpty()) {
                return;
            }
            ProductVariant variant = variants.get(0);

            if (!variantRepository.existsBySku("TSHIRT-UTE-WHT-M")) {
                variantRepository.save(ProductVariant.builder()
                        .product(firstProduct)
                        .sku("TSHIRT-UTE-WHT-M")
                        .size("M")
                        .color("Trắng")
                        .price(variant.getPrice())
                        .stockQuantity(4)
                        .active(true)
                        .build());
            }

            User customer = userRepository.findByEmail("user@utecommerce.com").orElse(null);
            if (customer == null) {
                return;
            }

            if (orderRepository.count() == 0) {
                Order delivered1 = buildSampleOrder(
                        "UTE-2026-0001", customer, officialStore, ghn, shipper, variant, 2, OrderStatus.DELIVERED, "PAID");
                Order delivered2 = buildSampleOrder(
                        "UTE-2026-0002", customer, officialStore, ghn, shipper, variant, 1, OrderStatus.DELIVERED, "PAID");
                Order pendingOrder = buildSampleOrder(
                        "UTE-2026-0003", customer, officialStore, ghn, null, variant, 1, OrderStatus.PENDING_CONFIRMATION, "UNPAID");
                Order shippedOrder = buildSampleOrder(
                        "UTE-2026-0004", customer, officialStore, ghn, shipper, variant, 3, OrderStatus.SHIPPED, "UNPAID");

                orderRepository.saveAll(List.of(delivered1, delivered2, pendingOrder, shippedOrder));

                if (notificationRepository.count() == 0) {
                    notificationRepository.saveAll(List.of(
                            Notification.builder()
                                    .user(customer)
                                    .audience(NotificationAudience.USER)
                                    .type(NotificationType.ORDER_STATUS_CHANGED)
                                    .referenceId(delivered1.getId())
                                    .referenceUrl("/account/reviews")
                                    .title("Đơn hàng #UTE-2026-0001 đã giao thành công")
                                    .message("Hãy đánh giá sản phẩm (≥ 50 ký tự, kèm ảnh/video) để chia sẻ trải nghiệm!")
                                    .build(),
                            Notification.builder()
                                    .user(null)
                                    .audience(NotificationAudience.ADMIN)
                                    .type(NotificationType.NEW_ORDER)
                                    .referenceId(pendingOrder.getId())
                                    .referenceUrl("/admin/stores")
                                    .title("Shop mới Saigon Streetwear Lab chờ duyệt")
                                    .message("Có yêu cầu đăng ký mở cửa hàng mới đang chờ Manager/Admin phê duyệt.")
                                    .build()
                    ));
                }
            } else {
                // Backfill store & commission onto existing sample orders created in Phase 1
                List<Order> existingOrders = orderRepository.findAll();
                for (Order ord : existingOrders) {
                    if (ord.getStore() == null) {
                        ord.setStore(officialStore);
                        ord.setShippingCarrier(ghn);
                        BigDecimal rate = mallComm.getRatePercent();
                        BigDecimal commAmt = ord.getSubtotal().multiply(rate)
                                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
                        ord.setCommissionAmount(commAmt);
                        ord.setStoreNetAmount(ord.getSubtotal().subtract(commAmt));
                        orderRepository.save(ord);
                    }
                    backfillSampleHistory(ord);
                }
            }
        } catch (Exception ex) {
            log.warn("M4DemoDataInitializer skipped or partially applied: {}", ex.getMessage());
        }
    }

    private void enrichStoreLocation(
            Store store, String city, String address, String phone, String openingHours,
            Store.StoreType storeType, double lat, double lng,
            boolean clickCollect, boolean parking, boolean alteration, boolean exchange) {
        if (store.getAddress() != null && !store.getAddress().isBlank() && store.getLatitude() != null) {
            return;
        }
        store.setCity(city);
        store.setAddress(address);
        store.setPhone(phone);
        store.setOpeningHours(openingHours);
        store.setStoreType(storeType);
        store.setLatitude(lat);
        store.setLongitude(lng);
        store.setSupportClickCollect(clickCollect);
        store.setHasParking(parking);
        store.setSupportAlteration(alteration);
        store.setSupportInStoreExchange(exchange);
        storeRepository.save(store);
    }

    private User ensureRoleUser(String email, String rawPass, String fullName, Role role) {
        return userRepository.findByEmail(email).map(existing -> {
            if (!Boolean.TRUE.equals(existing.getEmailVerified()) || !Boolean.TRUE.equals(existing.getActive())) {
                existing.setEmailVerified(true);
                existing.setActive(true);
                return userRepository.save(existing);
            }
            return existing;
        }).orElseGet(() -> userRepository.save(User.builder()
                .email(email)
                .password(passwordEncoder.encode(rawPass))
                .fullName(fullName)
                .phone("0909123456")
                .role(role)
                .active(true)
                .emailVerified(true)
                .build()));
    }

    private Commission ensureCommission(String name, BigDecimal rate, String desc) {
        return commissionRepository.findByNameIgnoreCase(name)
                .orElseGet(() -> commissionRepository.save(Commission.builder()
                        .name(name)
                        .ratePercent(rate)
                        .description(desc)
                        .active(true)
                        .build()));
    }

    private ShippingCarrier ensureCarrier(String name, BigDecimal fee, int days, String desc) {
        return carrierRepository.findByNameIgnoreCase(name)
                .orElseGet(() -> carrierRepository.save(ShippingCarrier.builder()
                        .name(name)
                        .baseFee(fee)
                        .estimatedDays(days)
                        .description(desc)
                        .active(true)
                        .build()));
    }

    private void ensurePlatformPromotions() {
        LocalDateTime now = LocalDateTime.now(clock);

        // 1. Flagship UNIQLO-style New Year Celebration Campaign (Blush-Pink Cover + Admin-Selected Product Spotlights!)
        Promotion newYearPromo = promotionRepository.findByCodeIgnoreCase("NEWYEAR27").orElse(null);
        List<String> newYearSlugs = List.of(
                "ao-ni-co-keo-half-zip-pullover",
                "ao-khoac-du-chong-nang-uv-parka",
                "ao-hoodie-zip-boxy-ute",
                "dam-midi-xoe-co-vuong"
        );
        if (newYearPromo == null) {
            Promotion created = Promotion.builder()
                    .code("NEWYEAR27")
                    .title("NEW YEAR CELEBRATION")
                    .bannerSubtitle("NEW YEAR, NEW STYLES · GIẢM 20% CÁC MẪU BÁN CHẠY NHẤT")
                    .bannerTheme(Promotion.BannerTheme.NEW_YEAR_BLUSH)
                    .featuredOnHome(true)
                    .scope(Promotion.PromotionScope.PLATFORM)
                    .discountType(Promotion.DiscountType.PERCENTAGE)
                    .percentValue(20)
                    .maxDiscount(new BigDecimal("150000"))
                    .minOrderAmount(new BigDecimal("100000"))
                    .startsAt(now.withDayOfMonth(1).withHour(0).withMinute(0).withSecond(0).withNano(0))
                    .endsAt(now.plusDays(14))
                    .usageLimit(800)
                    .active(true)
                    .build();
            attachFeaturedProducts(created, newYearSlugs);
            promotionRepository.save(created);
        } else if (newYearPromo.getFeaturedProducts() == null
                || newYearPromo.getFeaturedProducts().isEmpty()
                || (newYearPromo.getFeaturedProducts().size() == 2
                    && newYearPromo.getFeaturedProducts().stream().noneMatch(p -> "ao-ni-co-keo-half-zip-pullover".equals(p.getSlug())))) {
            attachFeaturedProducts(newYearPromo, newYearSlugs);
            promotionRepository.saveAndFlush(newYearPromo);
        }

        // 2. Year-End Deals Campaign (kept ready for Admin to switch/pin anytime)
        Promotion utePromo = promotionRepository.findByCodeIgnoreCase("UTE2026").orElse(null);
        List<String> yearEndSlugs = List.of(
                "ao-len-co-lo-cashmere-blend",
                "ao-khoac-denim-trucker-jacket",
                "balo-laptop-ute-waterproof"
        );
        if (utePromo == null) {
            Promotion created = Promotion.builder()
                    .code("UTE2026")
                    .title("YEAR-END DEALS · GIẢM 20%")
                    .bannerSubtitle("Ưu đãi lớn nhất cuối năm từ hàng loạt cửa hàng chính hãng trên sàn UTECommerce!")
                    .bannerTheme(Promotion.BannerTheme.RED)
                    .featuredOnHome(false)
                    .scope(Promotion.PromotionScope.PLATFORM)
                    .discountType(Promotion.DiscountType.PERCENTAGE)
                    .percentValue(20)
                    .maxDiscount(new BigDecimal("100000"))
                    .minOrderAmount(new BigDecimal("150000"))
                    .startsAt(now.minusDays(4))
                    .endsAt(now.plusDays(14))
                    .usageLimit(500)
                    .active(true)
                    .build();
            attachFeaturedProducts(created, yearEndSlugs);
            promotionRepository.save(created);
        } else {
            boolean dirty = false;
            if (utePromo.getBannerSubtitle() == null) {
                utePromo.setTitle("YEAR-END DEALS · GIẢM 20%");
                utePromo.setBannerSubtitle("Ưu đãi lớn nhất cuối năm từ hàng loạt cửa hàng chính hãng trên sàn UTECommerce!");
                utePromo.setBannerTheme(Promotion.BannerTheme.RED);
                dirty = true;
            }
            if (utePromo.getFeaturedProducts() == null || utePromo.getFeaturedProducts().isEmpty()) {
                attachFeaturedProducts(utePromo, yearEndSlugs);
                // On first migration to NEWYEAR27 flagship, unpin UTE2026 so New Year Celebration leads Slide 1
                if (newYearPromo == null) {
                    utePromo.setFeaturedOnHome(false);
                }
                dirty = true;
            }
            if (dirty) {
                promotionRepository.save(utePromo);
            }
        }

        // 3. Freeship Campaign
        Promotion freeshipPromo = promotionRepository.findByCodeIgnoreCase("FREESHIPUTE").orElse(null);
        if (freeshipPromo == null) {
            promotionRepository.save(Promotion.builder()
                    .code("FREESHIPUTE")
                    .title("SIÊU HỘI FREESHIP 25K TOÀN SÀN")
                    .bannerSubtitle("Miễn giảm ngay 25.000đ phí vận chuyển cho mọi đơn từ 100.000đ trên toàn hệ thống Shop UTE.")
                    .bannerTheme(Promotion.BannerTheme.EMERALD)
                    .featuredOnHome(false)
                    .scope(Promotion.PromotionScope.PLATFORM)
                    .discountType(Promotion.DiscountType.SHIPPING_DISCOUNT)
                    .fixedAmount(new BigDecimal("25000"))
                    .minOrderAmount(new BigDecimal("100000"))
                    .startsAt(now.minusDays(5))
                    .endsAt(now.plusMonths(3))
                    .usageLimit(1000)
                    .active(true)
                    .build());
        } else if (freeshipPromo.getBannerSubtitle() == null) {
            freeshipPromo.setBannerSubtitle("Miễn giảm ngay 25.000đ phí vận chuyển cho mọi đơn từ 100.000đ trên toàn hệ thống Shop UTE.");
            freeshipPromo.setBannerTheme(Promotion.BannerTheme.EMERALD);
            promotionRepository.save(freeshipPromo);
        }

        // 4. Back to Campus Campaign
        if (!promotionRepository.existsByCodeIgnoreCase("BACK2UTE")) {
            Promotion back2Ute = Promotion.builder()
                    .code("BACK2UTE")
                    .title("BACK TO CAMPUS · GIẢM 15%")
                    .bannerSubtitle("Chiến dịch chào học kỳ mới cho sinh viên HCMUTE — bật ghim ở Admin để đổi banner bất cứ lúc nào!")
                    .bannerTheme(Promotion.BannerTheme.NAVY)
                    .featuredOnHome(false)
                    .scope(Promotion.PromotionScope.PLATFORM)
                    .discountType(Promotion.DiscountType.PERCENTAGE)
                    .percentValue(15)
                    .maxDiscount(new BigDecimal("80000"))
                    .minOrderAmount(new BigDecimal("120000"))
                    .startsAt(now.minusDays(1))
                    .endsAt(now.plusMonths(2))
                    .usageLimit(400)
                    .active(true)
                    .build();
            attachFeaturedProducts(back2Ute, List.of("ao-so-mi-oxford-tay-dai", "quan-ong-rong-pleated-wide-pants", "tui-deo-cheo-mini-round-bag"));
            promotionRepository.save(back2Ute);
        }
    }

    private void attachFeaturedProducts(Promotion promo, List<String> slugs) {
        Set<Product> products = new LinkedHashSet<>();
        for (String slug : slugs) {
            productRepository.findBySlug(slug).ifPresent(products::add);
        }
        promo.setFeaturedProducts(products);
    }

    private Order buildSampleOrder(
            String code, User customer, Store store, ShippingCarrier carrier, User shipper,
            ProductVariant variant, int qty, OrderStatus status, String paymentStatus) {
        BigDecimal unitPrice = variant.getPrice();
        BigDecimal subtotal = unitPrice.multiply(BigDecimal.valueOf(qty));
        BigDecimal shipFee = carrier != null ? carrier.getBaseFee() : BigDecimal.ZERO;
        BigDecimal rate = (store != null && store.getCommission() != null)
                ? store.getCommission().getRatePercent() : new BigDecimal("5.00");
        BigDecimal commAmt = subtotal.multiply(rate).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        BigDecimal storeNet = subtotal.subtract(commAmt);

        Order order = Order.builder()
                .orderCode(code)
                .orderGroupCode("GRP-" + code)
                .user(customer)
                .store(store)
                .shippingCarrier(carrier)
                .shipper(shipper)
                .status(status)
                .paymentMethod("COD")
                .paymentStatus(paymentStatus)
                .subtotal(subtotal)
                .discountAmount(BigDecimal.ZERO)
                .shippingFee(shipFee)
                .shippingDiscount(BigDecimal.ZERO)
                .commissionAmount(commAmt)
                .storeNetAmount(storeNet)
                .totalAmount(subtotal.add(shipFee))
                .recipientName(customer.getFullName())
                .recipientPhone(customer.getPhone() != null ? customer.getPhone() : "0912345678")
                .shippingAddress("Số 1 Võ Văn Ngân, TP. Thủ Đức, TP.HCM")
                .orderNote("Đơn hàng mẫu Sàn UTECommerce")
                .build();

        OrderItem item = OrderItem.builder()
                .order(order)
                .variant(variant)
                .skuSnapshot(variant.getSku())
                .productNameSnapshot(variant.getProduct().getName())
                .sizeSnapshot(variant.getSize())
                .colorSnapshot(variant.getColor())
                .quantity(qty)
                .unitPrice(unitPrice)
                .lineTotal(subtotal)
                .build();

        order.getItems().add(item);
        addSampleHistory(order);
        return order;
    }

    /** Đơn mẫu tạo thẳng ở trạng thái cuối nên phải tự ghi các bước đã qua, như khi đi qua OrderService. */
    private void addSampleHistory(Order order) {
        List<OrderStatus> flow = List.of(OrderStatus.PENDING_CONFIRMATION, OrderStatus.CONFIRMED,
                OrderStatus.READY_FOR_PICKUP, OrderStatus.PICKED_UP, OrderStatus.SHIPPED, OrderStatus.DELIVERED);
        int last = flow.indexOf(order.getStatus());
        User owner = order.getStore() != null ? order.getStore().getOwner() : null;
        for (int i = 0; i <= last; i++) {
            order.getStatusHistory().add(OrderStatusHistory.builder()
                    .order(order)
                    .fromStatus(i == 0 ? null : flow.get(i - 1))
                    .toStatus(flow.get(i))
                    .actor(i == 0 ? order.getUser() : i <= 2 ? owner : order.getShipper())
                    .note(i == 0 ? "Khách đặt hàng" : null)
                    .build());
        }
    }

    /** Bổ sung lịch sử cho đơn mẫu đã có sẵn trong database; đơn thật và đơn đã có lịch sử thì giữ nguyên. */
    private void backfillSampleHistory(Order order) {
        if (!SAMPLE_ORDER_CODES.contains(order.getOrderCode()) || !order.getStatusHistory().isEmpty()) {
            return;
        }
        addSampleHistory(order);
        orderRepository.saveAndFlush(order);
        orderRepository.alignHistoryTimeWithOrder(order.getId(), order.getCreatedAt());
    }

    /** Điểm sao luôn lấy từ đánh giá thật, để trang chủ không hiện 4.9 khi trang chi tiết có 0 đánh giá. */
    private void syncRatingsWithReviews() {
        Map<Long, Double> byProduct = toRatingMap(reviewRepository.averageRatingByProduct(ReviewStatus.VISIBLE));
        for (Product product : productRepository.findAll()) {
            product.setRatingAvg(byProduct.getOrDefault(product.getId(), 0.0));
        }
        Map<Long, Double> byStore = toRatingMap(reviewRepository.averageRatingByStore(ReviewStatus.VISIBLE));
        for (Store store : storeRepository.findAll()) {
            store.setRatingAvg(byStore.getOrDefault(store.getId(), 0.0));
        }
    }

    private Map<Long, Double> toRatingMap(List<Object[]> rows) {
        Map<Long, Double> ratings = new HashMap<>();
        for (Object[] row : rows) {
            ratings.put((Long) row[0], Math.round(((Number) row[1]).doubleValue() * 10.0) / 10.0);
        }
        return ratings;
    }

    private Category ensureCategory(String slug, String name, String desc, String imageUrl) {
        return categoryRepository.findBySlug(slug).map(existing -> {
            if (existing.getImageUrl() == null || existing.getImageUrl().contains("1521572267360-ee0c2909d518")) {
                existing.setImageUrl(imageUrl);
                return categoryRepository.save(existing);
            }
            return existing;
        }).orElseGet(() -> categoryRepository.save(Category.builder()
                .name(name)
                .slug(slug)
                .description(desc)
                .imageUrl(imageUrl)
                .active(true)
                .build()));
    }

    private Brand ensureBrand(String slug, String name, String desc, String logoUrl) {
        return brandRepository.findBySlug(slug).orElseGet(() -> brandRepository.save(Brand.builder()
                .name(name)
                .slug(slug)
                .description(desc)
                .logoUrl(logoUrl)
                .active(true)
                .build()));
    }

    private void ensureExtraVariantsForBaseProduct(Product baseProduct) {
        final String imgBlackTee = "https://images.unsplash.com/photo-1618354691373-d851c5c3a990?w=800&q=85";
        final String imgWhiteTee = "https://images.unsplash.com/photo-1521572163474-6864f9cf17ab?w=800&q=85";
        final String imgNavyTee = "https://images.unsplash.com/photo-1583743814966-8936f5b7be1a?w=800&q=85";

        if (baseProduct.getImages() != null) {
            boolean updatedImg = false;
            for (ProductImage img : baseProduct.getImages()) {
                if (img.getSecureUrl() != null && img.getSecureUrl().contains("1521572267360-ee0c2909d518")) {
                    img.setSecureUrl(imgWhiteTee);
                    updatedImg = true;
                }
            }
            if (updatedImg) {
                productRepository.save(baseProduct);
            }
        }
        BigDecimal basePrice = baseProduct.getBasePrice() != null ? baseProduct.getBasePrice() : new BigDecimal("189000");
        List<VariantSeed> desired = expandColorMatrix("TSHIRT-UTE", basePrice, List.of(
                new ColorSpec("Đen", "BLK", imgBlackTee, List.of("S", "M", "L", "XL"), List.of(), BigDecimal.ZERO),
                new ColorSpec("Trắng", "WHT", imgWhiteTee, List.of("S", "M", "L", "XL"), List.of(), BigDecimal.ZERO),
                new ColorSpec("Xanh Navy", "NVY", imgNavyTee, List.of("M", "L", "XL"), List.of("S"), new BigDecimal("10000"))
        ));
        syncVariantsForProduct(baseProduct, desired);
    }

    private void ensureCatalogRichProducts(Store officialStore, Store urbanStore) {
        Category catPolo = ensureCategory("ao-thun-polo", "Áo Thun & Polo",
                "Áo thun unisex, baby tee và áo polo piqué thoáng mát",
                "https://images.unsplash.com/photo-1521572163474-6864f9cf17ab?w=400");
        Category catShirt = ensureCategory("ao-so-mi", "Áo Sơ Mi",
                "Sơ mi oxford, sơ mi linen đi học và công sở thanh lịch",
                "https://images.unsplash.com/photo-1596755094514-f87e34085b2c?w=400");
        Category catPants = ensureCategory("quan-jeans-kaki", "Quần Jeans & Kaki",
                "Quần jeans, kaki chino và jogger trẻ trung dễ phối đồ",
                "https://images.unsplash.com/photo-1542272604-787c3835535d?w=400");
        Category catOuter = ensureCategory("ao-khoac-hoodie", "Áo Khoác & Hoodie",
                "Hoodie nỉ bông, parka chống nắng UV, áo len & cardigan thời trang",
                "https://images.unsplash.com/photo-1556821840-3a63f95609a7?w=400");
        Category catDress = ensureCategory("vay-dam-nu", "Váy Đầm Thời Trang",
                "Đầm midi thanh lịch, đầm len thu đông và chân váy xếp ly nữ tính",
                "https://images.unsplash.com/photo-1595777457583-95e059d581b8?w=400");
        Category catAcc = ensureCategory("phu-kien-tui-xach", "Phụ Kiện & Túi Xách",
                "Balo laptop chống nước, túi đeo chéo, mũ lưỡi trai & túi tote canvas",
                "https://images.unsplash.com/photo-1553062407-98eeb64c6a62?w=400");

        Brand brandUte = ensureBrand("ute-casual", "UTE Casual",
                "Thương hiệu đồng phục và thời trang sinh viên UTE.",
                "https://images.unsplash.com/photo-1523381210434-271e8be1f52b?w=300");
        Brand brandSaigon = ensureBrand("saigon-minimal", "Saigon Minimal",
                "Phong cách tối giản thanh lịch cho giới trẻ Sài Gòn.",
                "https://images.unsplash.com/photo-1489987707025-afc232f7ea0f?w=300");
        Brand brandUrban = ensureBrand("urban-studio", "Urban Studio",
                "Denim và menswear năng động hàng ngày.",
                "https://images.unsplash.com/photo-1441986300917-64674bd600d8?w=300");
        Brand brandCool = ensureBrand("coolmate-vn", "CoolMate VN",
                "Chất liệu công nghệ cao thoáng khí và bền đẹp.",
                "https://images.unsplash.com/photo-1562157873-818bc0726f68?w=300");

        List<String> allTopSizes = List.of("S", "M", "L", "XL");
        List<String> allPantSizes = List.of("29", "30", "31", "32");
        List<String> freeSize = List.of("Freesize");

        List<ProductSeed> catalog = List.of(
                // === 14 EXISTING RICH PRODUCTS — FULL REALISTIC SIZE × COLOR MATRIX ===
                new ProductSeed("ao-polo-nam-pique-coolmax", "Áo Polo Nam Cotton Pique Thoáng Khí",
                        "Cổ bẻ đứng form, thấm hút mồ hôi vượt trội khi vận động.",
                        "Áo polo dệt mắt chim Cotton Pique co giãn 4 chiều, đường may tỉ mỉ, phù hợp đi học lẫn đi làm.",
                        new BigDecimal("219000"), new BigDecimal("299000"), catPolo, brandCool, officialStore, true, 95, 4.9,
                        "https://images.unsplash.com/photo-1586363104862-3a5e2ab60d99?w=800&q=85",
                        "https://images.unsplash.com/photo-1581655353564-df123a1eb820?w=800&q=85",
                        expandColorMatrix("POLO-CM", new BigDecimal("219000"), List.of(
                                new ColorSpec("Đen", "BLK", "https://images.unsplash.com/photo-1586363104862-3a5e2ab60d99?w=800&q=85", allTopSizes, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Trắng", "WHT", "https://images.unsplash.com/photo-1581655353564-df123a1eb820?w=800&q=85", allTopSizes, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Xanh Rêu", "OLV", "https://images.unsplash.com/photo-1562157873-818bc0726f68?w=800&q=85", List.of("M", "L", "XL"), List.of("S"), new BigDecimal("10000"))))),

                new ProductSeed("ao-thun-nu-baby-tee-minimal", "Áo Thun Nữ Baby Tee Form Ôm Minimal",
                        "Cotton gân mềm mại, tôn dáng trẻ trung dễ phối cùng jeans.",
                        "Thiết kế Baby Tee cổ tròn thanh lịch, chất liệu thun gân cotton 95% thấm hút tốt không xù lông.",
                        new BigDecimal("149000"), new BigDecimal("199000"), catPolo, brandSaigon, urbanStore, true, 134, 4.8,
                        "https://images.unsplash.com/photo-1503342217505-b0a15ec3261c?w=800&q=85",
                        "https://images.unsplash.com/photo-1521572163474-6864f9cf17ab?w=800&q=85",
                        expandColorMatrix("BABY-SG", new BigDecimal("149000"), List.of(
                                new ColorSpec("Đen", "BLK", "https://images.unsplash.com/photo-1503342217505-b0a15ec3261c?w=800&q=85", List.of("S", "M", "L"), List.of(), BigDecimal.ZERO),
                                new ColorSpec("Trắng", "WHT", "https://images.unsplash.com/photo-1521572163474-6864f9cf17ab?w=800&q=85", List.of("S", "M", "L"), List.of(), BigDecimal.ZERO),
                                new ColorSpec("Hồng Pastel", "PNK", "https://images.unsplash.com/photo-1576871337622-98d48d1cf531?w=800&q=85", List.of("S", "M"), List.of("L"), new BigDecimal("6000"))))),

                new ProductSeed("ao-so-mi-oxford-tay-dai", "Áo Sơ Mi Oxford Dài Tay Công Sở",
                        "Vải Oxford dày dặn ít nhăn, giữ form chuẩn suốt ngày dài.",
                        "Áo sơ mi dài tay cổ nút cài phong cách smart-casual, phù hợp sinh viên thuyết trình và dân văn phòng.",
                        new BigDecimal("289000"), new BigDecimal("360000"), catShirt, brandUrban, officialStore, true, 68, 4.7,
                        "https://images.unsplash.com/photo-1596755094514-f87e34085b2c?w=800&q=85",
                        "https://images.unsplash.com/photo-1602810318383-e386cc2a3ccf?w=800&q=85",
                        expandColorMatrix("SHIRT-OX", new BigDecimal("289000"), List.of(
                                new ColorSpec("Xanh Dương", "BLU", "https://images.unsplash.com/photo-1596755094514-f87e34085b2c?w=800&q=85", allTopSizes, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Trắng", "WHT", "https://images.unsplash.com/photo-1602810318383-e386cc2a3ccf?w=800&q=85", allTopSizes, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Xám Khói", "GRY", "https://images.unsplash.com/photo-1598033129183-c4f50c736f10?w=800&q=85", List.of("M", "L", "XL"), List.of("S"), new BigDecimal("10000"))))),

                new ProductSeed("ao-so-mi-linen-form-rong", "Áo Sơ Mi Linen Đũi Unisex Form Rộng",
                        "Chất đũi lanh tự nhiên siêu nhẹ, thoáng mát cho ngày nắng.",
                        "Sơ mi cổ trụ tay ngắn/dài xắn gấu phong cách Hàn Quốc, mặc khoác ngoài áo thun cực chất.",
                        new BigDecimal("259000"), new BigDecimal("320000"), catShirt, brandSaigon, urbanStore, false, 42, 4.6,
                        "https://images.unsplash.com/photo-1598033129183-c4f50c736f10?w=800&q=85",
                        "https://images.unsplash.com/photo-1620012253295-c15cc3e65df4?w=800&q=85",
                        expandColorMatrix("LINEN-SG", new BigDecimal("259000"), List.of(
                                new ColorSpec("Kem Be", "BGE", "https://images.unsplash.com/photo-1598033129183-c4f50c736f10?w=800&q=85", allTopSizes, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Trắng", "WHT", "https://images.unsplash.com/photo-1602810318383-e386cc2a3ccf?w=800&q=85", allTopSizes, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Nâu Cafe", "BRN", "https://images.unsplash.com/photo-1620012253295-c15cc3e65df4?w=800&q=85", List.of("M", "L"), List.of("S", "XL"), new BigDecimal("10000"))))),

                new ProductSeed("quan-jean-nam-straight-fit", "Quần Jeans Nam Ống Đứng Straight Fit",
                        "Denim 12oz wash màu tự nhiên, che khuyết điểm chân tốt.",
                        "Quần jeans nam form ống đứng vừa vặn không quá ôm, khóa kéo YKK bền bỉ và túi sâu tiện lợi.",
                        new BigDecimal("389000"), new BigDecimal("490000"), catPants, brandUrban, officialStore, true, 112, 4.8,
                        "https://images.unsplash.com/photo-1542272604-787c3835535d?w=800&q=85",
                        "https://images.unsplash.com/photo-1541099649105-f69ad21f3246?w=800&q=85",
                        expandColorMatrix("JEAN-UR", new BigDecimal("389000"), List.of(
                                new ColorSpec("Xanh Đậm", "IND", "https://images.unsplash.com/photo-1542272604-787c3835535d?w=800&q=85", allPantSizes, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Đen Wash", "BLK", "https://images.unsplash.com/photo-1604176354204-9268737828e4?w=800&q=85", allPantSizes, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Xanh Nhạt", "LGT", "https://images.unsplash.com/photo-1541099649105-f69ad21f3246?w=800&q=85", List.of("29", "30", "32"), List.of("31"), new BigDecimal("10000"))))),

                new ProductSeed("quan-kaki-chino-co-gian", "Quần Kaki Chino Co Giãn 4 Chiều",
                        "Kaki mềm mịn không bám bụi, linh hoạt vận động cả ngày.",
                        "Thiết kế quần tây kaki slim-straight lịch sự, dễ kết hợp sơ mi hoặc áo polo đi học, thực tập.",
                        new BigDecimal("319000"), new BigDecimal("399000"), catPants, brandCool, urbanStore, false, 56, 4.7,
                        "https://images.unsplash.com/photo-1473966968600-fa801b869a1a?w=800&q=85",
                        "https://images.unsplash.com/photo-1624378439575-d8705ad7ae80?w=800&q=85",
                        expandColorMatrix("KAKI-CM", new BigDecimal("319000"), List.of(
                                new ColorSpec("Be Sáng", "BGE", "https://images.unsplash.com/photo-1473966968600-fa801b869a1a?w=800&q=85", allPantSizes, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Đen", "BLK", "https://images.unsplash.com/photo-1624378439575-d8705ad7ae80?w=800&q=85", allPantSizes, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Xám Đậm", "GRY", "https://images.unsplash.com/photo-1594633312681-425c7b97ccd1?w=800&q=85", List.of("30", "31", "32"), List.of("29"), new BigDecimal("10000"))))),

                new ProductSeed("quan-jogger-ni-unisex-streetwear", "Quần Jogger Nỉ Chân Cua Streetwear",
                        "Lưng thun rút dây chắc chắn, bo gấu gọn gàng thể thao.",
                        "Chất nỉ chân cua dày vừa phải, thoáng khí cho khí hậu Sài Gòn, thích hợp mặc đi học hay tập gym.",
                        new BigDecimal("249000"), new BigDecimal("310000"), catPants, brandUte, officialStore, false, 35, 4.5,
                        "https://images.unsplash.com/photo-1552902865-b72c031ac5ea?w=800&q=85",
                        "https://images.unsplash.com/photo-1517438476312-10d79c077509?w=800&q=85",
                        expandColorMatrix("JOG-UTE", new BigDecimal("249000"), List.of(
                                new ColorSpec("Xám Tiêu", "GRY", "https://images.unsplash.com/photo-1552902865-b72c031ac5ea?w=800&q=85", allTopSizes, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Đen", "BLK", "https://images.unsplash.com/photo-1517438476312-10d79c077509?w=800&q=85", allTopSizes, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Xanh Navy", "NVY", "https://images.unsplash.com/photo-1624378439575-d8705ad7ae80?w=800&q=85", List.of("M", "L", "XL"), List.of("S"), new BigDecimal("10000"))))),

                new ProductSeed("ao-hoodie-zip-boxy-ute", "Áo Hoodie Zip Nỉ Bông Boxy UTE",
                        "Form boxy chuẩn streetwear, nón 2 lớp đứng form cực chất.",
                        "Áo khoác hoodie khóa kéo kim loại 2 chiều phiên bản UTECommerce, giữ ấm tốt khi ngồi phòng máy lạnh.",
                        new BigDecimal("429000"), new BigDecimal("550000"), catOuter, brandUte, officialStore, true, 165, 4.9,
                        "https://images.unsplash.com/photo-1556821840-3a63f95609a7?w=800&q=85",
                        "https://images.unsplash.com/photo-1578768079052-aa76e52ff62e?w=800&q=85",
                        expandColorMatrix("HOOD-UTE", new BigDecimal("429000"), List.of(
                                new ColorSpec("Xám Tiêu", "GRY", "https://images.unsplash.com/photo-1556821840-3a63f95609a7?w=800&q=85", allTopSizes, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Đen", "BLK", "https://images.unsplash.com/photo-1618354691373-d851c5c3a990?w=800&q=85", allTopSizes, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Nâu Đất", "BRN", "https://images.unsplash.com/photo-1578768079052-aa76e52ff62e?w=800&q=85", List.of("M", "L", "XL"), List.of("S"), BigDecimal.ZERO),
                                new ColorSpec("Kem", "CRM", "https://images.unsplash.com/photo-1620799140408-edc6dcb6d633?w=800&q=85", List.of("M", "L"), List.of("S", "XL"), new BigDecimal("10000"))))),

                new ProductSeed("ao-khoac-bomber-du-2-lop", "Áo Khoác Bomber Dù Chống Nắng 2 Lớp",
                        "Vải dù trượt nước nhẹ, lót lưới thoáng khí chống tia UV.",
                        "Áo khoác bomber năng động với túi trong tiện đựng điện thoại, bo tay thun co giãn bền màu.",
                        new BigDecimal("399000"), new BigDecimal("480000"), catOuter, brandUrban, urbanStore, true, 84, 4.8,
                        "https://images.unsplash.com/photo-1591047139829-d91aecb6caea?w=800&q=85",
                        "https://images.unsplash.com/photo-1544022613-e87ca75a784a?w=800&q=85",
                        expandColorMatrix("BOMB-UR", new BigDecimal("399000"), List.of(
                                new ColorSpec("Xanh Rêu", "OLV", "https://images.unsplash.com/photo-1591047139829-d91aecb6caea?w=800&q=85", allTopSizes, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Đen", "BLK", "https://images.unsplash.com/photo-1551028719-00167b16eac5?w=800&q=85", allTopSizes, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Xanh Đen", "NVY", "https://images.unsplash.com/photo-1544022613-e87ca75a784a?w=800&q=85", List.of("L", "XL"), List.of("S", "M"), new BigDecimal("10000"))))),

                new ProductSeed("ao-khoac-cardigan-len-han-quoc", "Áo Khoác Cardigan Len Mỏng Phong Cách Hàn",
                        "Chất len dệt kim mịn nhẹ, không gây ngứa khi khoác ngoài.",
                        "Cardigan cài khuy dáng suông nhẹ nhàng, phù hợp khoác ngoài áo sơ mi hoặc đầm nữ tính.",
                        new BigDecimal("299000"), new BigDecimal("379000"), catOuter, brandSaigon, urbanStore, false, 22, 4.6,
                        "https://images.unsplash.com/photo-1434389677669-e08b4cac3105?w=800&q=85",
                        "https://images.unsplash.com/photo-1515886657613-9f3515b0c78f?w=800&q=85",
                        expandColorMatrix("CARD-SG", new BigDecimal("299000"), List.of(
                                new ColorSpec("Kem", "CRM", "https://images.unsplash.com/photo-1434389677669-e08b4cac3105?w=800&q=85", freeSize, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Đen", "BLK", "https://images.unsplash.com/photo-1539008835657-9e8e9680c956?w=800&q=85", freeSize, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Nâu Cafe", "BRN", "https://images.unsplash.com/photo-1539533018447-63fcce2678e3?w=800&q=85", freeSize, List.of(), BigDecimal.ZERO)))),

                new ProductSeed("dam-midi-xoe-co-vuong", "Đầm Midi Xòe Cổ Vuông Dáng Thanh Lịch",
                        "Eo chiết nhẹ tôn dáng, chất vải lụa tencel mát rượi.",
                        "Váy đầm midi thiết kế cổ vuông tay bồng nhẹ tinh tế, phù hợp đi tiệc nhẹ, chụp kỷ yếu hoặc dạo phố.",
                        new BigDecimal("359000"), new BigDecimal("450000"), catDress, brandSaigon, urbanStore, true, 74, 4.8,
                        "https://images.unsplash.com/photo-1595777457583-95e059d581b8?w=800&q=85",
                        "https://images.unsplash.com/photo-1572804013309-59a88b7e92f1?w=800&q=85",
                        expandColorMatrix("DRESS-SG", new BigDecimal("359000"), List.of(
                                new ColorSpec("Đỏ", "RED", "https://images.unsplash.com/photo-1595777457583-95e059d581b8?w=800&q=85", List.of("S", "M", "L"), List.of(), BigDecimal.ZERO),
                                new ColorSpec("Trắng Kem", "CRM", "https://images.unsplash.com/photo-1572804013309-59a88b7e92f1?w=800&q=85", List.of("S", "M", "L"), List.of(), BigDecimal.ZERO),
                                new ColorSpec("Xanh Bơ", "GRN", "https://images.unsplash.com/photo-1469334031218-e382a71b716b?w=800&q=85", List.of("S", "M"), List.of("L"), BigDecimal.ZERO),
                                new ColorSpec("Đen", "BLK", "https://images.unsplash.com/photo-1539008835657-9e8e9680c956?w=800&q=85", List.of("S", "M", "L"), List.of(), new BigDecimal("10000"))))),

                new ProductSeed("chan-vay-xep-ly-chu-a", "Chân Váy Xếp Ly Chữ A Kèm Quần Bảo Hộ",
                        "Ly xếp sắc nét giữ nếp sau nhiều lần giặt, có quần lót trong.",
                        "Chân váy chữ A năng động dễ phối cùng baby tee hoặc sơ mi, cạp cao hack dáng tối ưu.",
                        new BigDecimal("219000"), new BigDecimal("279000"), catDress, brandSaigon, urbanStore, false, 48, 4.7,
                        "https://images.unsplash.com/photo-1583496661160-fb5886a0aaaa?w=800&q=85",
                        "https://images.unsplash.com/photo-1594633312681-425c7b97ccd1?w=800&q=85",
                        expandColorMatrix("SKIRT-SG", new BigDecimal("219000"), List.of(
                                new ColorSpec("Đen", "BLK", "https://images.unsplash.com/photo-1583496661160-fb5886a0aaaa?w=800&q=85", List.of("S", "M", "L"), List.of(), BigDecimal.ZERO),
                                new ColorSpec("Be", "BGE", "https://images.unsplash.com/photo-1572804013309-59a88b7e92f1?w=800&q=85", List.of("S", "M", "L"), List.of(), BigDecimal.ZERO),
                                new ColorSpec("Xám", "GRY", "https://images.unsplash.com/photo-1594633312681-425c7b97ccd1?w=800&q=85", List.of("M", "L"), List.of("S"), BigDecimal.ZERO)))),

                new ProductSeed("balo-laptop-ute-waterproof", "Balo Laptop UTE Chống Thấm Nước 15.6 inch",
                        "Ngăn chống sốc dày dặn kèm cổng USB tiện lợi cho sinh viên IT.",
                        "Balo vải Oxford trượt nước cao cấp, quai đeo trợ lực êm vai, đựng vừa laptop 15.6 inch và giáo trình.",
                        new BigDecimal("349000"), new BigDecimal("450000"), catAcc, brandCool, officialStore, true, 121, 4.9,
                        "https://images.unsplash.com/photo-1553062407-98eeb64c6a62?w=800&q=85",
                        "https://images.unsplash.com/photo-1581605405669-fcdf81165afa?w=800&q=85",
                        expandColorMatrix("BALO-CM", new BigDecimal("349000"), List.of(
                                new ColorSpec("Đen", "BLK", "https://images.unsplash.com/photo-1553062407-98eeb64c6a62?w=800&q=85", freeSize, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Xám", "GRY", "https://images.unsplash.com/photo-1581605405669-fcdf81165afa?w=800&q=85", freeSize, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Xanh Navy", "NVY", "https://images.unsplash.com/photo-1597484661643-2f5fef640dd1?w=800&q=85", freeSize, List.of(), new BigDecimal("10000"))))),

                new ProductSeed("tui-tote-canvas-utecommerce", "Túi Tote Vải Canvas Dày Dặn Có Khóa Kéo",
                        "Canvas 16oz bền đẹp, đựng vừa tập A4 và iPad đi học.",
                        "Túi tote sinh viên có khóa kéo miệng và ngăn nhỏ bên trong, thân thiện môi trường và dễ giặt.",
                        new BigDecimal("119000"), new BigDecimal("159000"), catAcc, brandUte, officialStore, false, 18, 4.6,
                        "https://images.unsplash.com/photo-1544816155-12df9643f363?w=800&q=85",
                        "https://images.unsplash.com/photo-1597484661643-2f5fef640dd1?w=800&q=85",
                        expandColorMatrix("TOTE-UTE", new BigDecimal("119000"), List.of(
                                new ColorSpec("Trắng Kem", "CRM", "https://images.unsplash.com/photo-1544816155-12df9643f363?w=800&q=85", freeSize, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Đen", "BLK", "https://images.unsplash.com/photo-1597484661643-2f5fef640dd1?w=800&q=85", freeSize, List.of(), BigDecimal.ZERO)))),

                // === 10 BRAND-NEW DIVERSE LIFEWEAR & EDITORIAL PRODUCTS (FULL SIZE × COLOR MATRIX) ===
                new ProductSeed("ao-ni-co-keo-half-zip-pullover", "Sweat Half-Zip Pullover — Áo Nỉ Cổ Kéo Unisex",
                        "Form relaxed tối giản chuẩn UNIQLO : C, chất nỉ mềm mịn thoáng nhẹ phối đa phong cách.",
                        "Áo nỉ cổ kéo nửa khóa kim loại cao cấp, cổ bẻ đứng form đẹp mắt khi mặc đơn hoặc layer cùng sơ mi trắng bên trong.",
                        new BigDecimal("499000"), new BigDecimal("699000"), catOuter, brandSaigon, urbanStore, true, 182, 4.9,
                        "https://images.unsplash.com/photo-1556905055-8f358a7a47b2?w=800&q=85",
                        "https://images.unsplash.com/photo-1620799140408-edc6dcb6d633?w=800&q=85",
                        expandColorMatrix("HZP-SG", new BigDecimal("499000"), List.of(
                                new ColorSpec("Hồng Pastel", "PNK", "https://images.unsplash.com/photo-1556905055-8f358a7a47b2?w=800&q=85", List.of("S", "M", "L"), List.of("XL"), BigDecimal.ZERO),
                                new ColorSpec("Kem", "CRM", "https://images.unsplash.com/photo-1620799140408-edc6dcb6d633?w=800&q=85", allTopSizes, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Xám Tiêu", "GRY", "https://images.unsplash.com/photo-1576566588028-4147f3842f27?w=800&q=85", allTopSizes, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Đen", "BLK", "https://images.unsplash.com/photo-1618354691373-d851c5c3a990?w=800&q=85", allTopSizes, List.of(), BigDecimal.ZERO)))),

                new ProductSeed("ao-khoac-du-chong-nang-uv-parka", "Pocketable UV Protection Parka — Áo Khoác Dù NANO",
                        "Chống tia UV UPF50+ và trượt mưa nhẹ, siêu gọn kèm túi đựng bỏ balo cực tiện lợi.",
                        "Áo khoác dù siêu nhẹ công nghệ NANO chống bám nước, kháng gió và chống nắng hiệu quả cho mọi chuyến đi học, dã ngoại.",
                        new BigDecimal("549000"), new BigDecimal("749000"), catOuter, brandCool, officialStore, true, 148, 4.9,
                        "https://images.unsplash.com/photo-1614975059251-992f11792b9f?w=800&q=85",
                        "https://images.unsplash.com/photo-1551488831-00ddcb6c6bd3?w=800&q=85",
                        expandColorMatrix("UVP-CM", new BigDecimal("549000"), List.of(
                                new ColorSpec("Đỏ San Hô", "COR", "https://images.unsplash.com/photo-1614975059251-992f11792b9f?w=800&q=85", List.of("S", "M", "L"), List.of("XL"), BigDecimal.ZERO),
                                new ColorSpec("Xanh Rêu", "OLV", "https://images.unsplash.com/photo-1551488831-00ddcb6c6bd3?w=800&q=85", allTopSizes, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Xanh Navy", "NVY", "https://images.unsplash.com/photo-1544022613-e87ca75a784a?w=800&q=85", allTopSizes, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Đen", "BLK", "https://images.unsplash.com/photo-1551028719-00167b16eac5?w=800&q=85", allTopSizes, List.of(), BigDecimal.ZERO)))),

                new ProductSeed("ao-len-co-lo-cashmere-blend", "Áo Len Cổ Lọ Cashmere Blend Mềm Mịn",
                        "Dệt len lông cừu pha Cashmere nhẹ ấm, không xù lông và tôn dáng tối giản.",
                        "Chiếc áo len cổ lọ thanh lịch thích hợp cho những ngày se lạnh hoặc du lịch Đà Lạt, dễ phối cùng áo khoác dạ và jeans.",
                        new BigDecimal("459000"), new BigDecimal("590000"), catOuter, brandSaigon, urbanStore, true, 92, 4.8,
                        "https://images.unsplash.com/photo-1578932750294-f5075e85f44a?w=800&q=85",
                        "https://images.unsplash.com/photo-1576566588028-4147f3842f27?w=800&q=85",
                        expandColorMatrix("CASH-SG", new BigDecimal("459000"), List.of(
                                new ColorSpec("Kem Be", "CRM", "https://images.unsplash.com/photo-1578932750294-f5075e85f44a?w=800&q=85", allTopSizes, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Xám Tiêu", "GRY", "https://images.unsplash.com/photo-1576566588028-4147f3842f27?w=800&q=85", allTopSizes, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Nâu Cafe", "BRN", "https://images.unsplash.com/photo-1539533018447-63fcce2678e3?w=800&q=85", List.of("M", "L"), List.of("S", "XL"), BigDecimal.ZERO),
                                new ColorSpec("Đen", "BLK", "https://images.unsplash.com/photo-1618354691373-d851c5c3a990?w=800&q=85", allTopSizes, List.of(), BigDecimal.ZERO)))),

                new ProductSeed("ao-khoac-denim-trucker-jacket", "Áo Khoác Denim Trucker Jacket Cổ Điển",
                        "Vải jean 13oz dày dặn bền bỉ, wash màu retro chuẩn phong cách Mỹ.",
                        "Denim Trucker Jacket đường chỉ nổi sắc nét, 4 túi tiện dụng và nút đồng chống gỉ — item kinh điển không bao giờ lỗi mốt.",
                        new BigDecimal("529000"), new BigDecimal("680000"), catOuter, brandUrban, officialStore, true, 108, 4.9,
                        "https://images.unsplash.com/photo-1576995853123-5a10305d93c0?w=800&q=85",
                        "https://images.unsplash.com/photo-1551028719-00167b16eac5?w=800&q=85",
                        expandColorMatrix("DENIM-UR", new BigDecimal("529000"), List.of(
                                new ColorSpec("Xanh Đậm", "BLU", "https://images.unsplash.com/photo-1576995853123-5a10305d93c0?w=800&q=85", allTopSizes, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Xanh Nhạt", "LGT", "https://images.unsplash.com/photo-1541099649105-f69ad21f3246?w=800&q=85", allTopSizes, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Đen Wash", "BLK", "https://images.unsplash.com/photo-1551028719-00167b16eac5?w=800&q=85", List.of("M", "L", "XL"), List.of("S"), new BigDecimal("10000"))))),

                new ProductSeed("quan-ong-rong-pleated-wide-pants", "Quần Tây Ống Rộng Pleated Wide Pants",
                        "Xếp ly đôi trước chuẩn dáng LifeWear, vải rủ nhẹ chống nhăn hack chiều cao.",
                        "Quần ống suông rộng thanh lịch có cạp chun giấu tinh tế phía sau, phù hợp cả đi học, đi làm và dạo phố cuối tuần.",
                        new BigDecimal("369000"), new BigDecimal("479000"), catPants, brandSaigon, urbanStore, true, 87, 4.8,
                        "https://images.unsplash.com/photo-1594633312681-425c7b97ccd1?w=800&q=85",
                        "https://images.unsplash.com/photo-1473966968600-fa801b869a1a?w=800&q=85",
                        expandColorMatrix("WIDE-SG", new BigDecimal("369000"), List.of(
                                new ColorSpec("Xám Đậm", "GRY", "https://images.unsplash.com/photo-1594633312681-425c7b97ccd1?w=800&q=85", allTopSizes, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Kem Be", "BGE", "https://images.unsplash.com/photo-1473966968600-fa801b869a1a?w=800&q=85", allTopSizes, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Đen", "BLK", "https://images.unsplash.com/photo-1624378439575-d8705ad7ae80?w=800&q=85", allTopSizes, List.of(), BigDecimal.ZERO)))),

                new ProductSeed("ao-so-mi-flannel-ke-caro", "Áo Sơ Mi Flannel Kẻ Caro Cotton Mềm",
                        "Cotton chải bông 2 mặt ấm mịn, phối khoác ngoài áo thun cực năng động.",
                        "Sơ mi Flannel kẻ caro cổ điển dày vừa phải, thấm hút tốt và giữ màu bền sau nhiều lần giặt máy.",
                        new BigDecimal("299000"), new BigDecimal("390000"), catShirt, brandUrban, officialStore, false, 64, 4.7,
                        "https://images.unsplash.com/photo-1603252109303-2751441dd157?w=800&q=85",
                        "https://images.unsplash.com/photo-1596755094514-f87e34085b2c?w=800&q=85",
                        expandColorMatrix("FLAN-UR", new BigDecimal("299000"), List.of(
                                new ColorSpec("Đỏ Đen", "RED", "https://images.unsplash.com/photo-1603252109303-2751441dd157?w=800&q=85", allTopSizes, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Xanh Navy", "NVY", "https://images.unsplash.com/photo-1596755094514-f87e34085b2c?w=800&q=85", allTopSizes, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Nâu Cafe", "BRN", "https://images.unsplash.com/photo-1620012253295-c15cc3e65df4?w=800&q=85", List.of("M", "L"), List.of("S", "XL"), BigDecimal.ZERO)))),

                new ProductSeed("ao-thun-dai-tay-waffle-thermal", "Áo Thun Dài Tay Dệt Tổ Ong Waffle Crew",
                        "Bề mặt dệt waffle tổ ong thoáng khí, bo tay tinh tế mặc đơn hay layer đều đẹp.",
                        "Áo thun dài tay cổ tròn thiết kế tối giản phong cách Nhật Bản, co giãn nhẹ tự nhiên và mềm mịn trên da.",
                        new BigDecimal("229000"), new BigDecimal("299000"), catPolo, brandUte, officialStore, false, 77, 4.8,
                        "https://images.unsplash.com/photo-1620799140408-edc6dcb6d633?w=800&q=85",
                        "https://images.unsplash.com/photo-1576566588028-4147f3842f27?w=800&q=85",
                        expandColorMatrix("WAF-UTE", new BigDecimal("229000"), List.of(
                                new ColorSpec("Trắng Kem", "CRM", "https://images.unsplash.com/photo-1620799140408-edc6dcb6d633?w=800&q=85", allTopSizes, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Xám Tiêu", "GRY", "https://images.unsplash.com/photo-1576566588028-4147f3842f27?w=800&q=85", allTopSizes, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Đen", "BLK", "https://images.unsplash.com/photo-1618354691373-d851c5c3a990?w=800&q=85", allTopSizes, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Xanh Rêu", "OLV", "https://images.unsplash.com/photo-1562157873-818bc0726f68?w=800&q=85", List.of("M", "L", "XL"), List.of("S"), new BigDecimal("10000"))))),

                new ProductSeed("dam-len-bodycon-thu-dong", "Đầm Len Dệt Kim Dáng Dài Thanh Lịch",
                        "Len gân co giãn ôm dáng tinh tế, sang trọng cho buổi tiệc cuối năm và du xuân.",
                        "Đầm len dáng dài chất liệu mềm nhẹ không gây cộm, đường dệt gân dọc giúp tôn vóc dáng thanh thoát.",
                        new BigDecimal("419000"), new BigDecimal("540000"), catDress, brandSaigon, urbanStore, true, 59, 4.9,
                        "https://images.unsplash.com/photo-1539008835657-9e8e9680c956?w=800&q=85",
                        "https://images.unsplash.com/photo-1485968579580-b6d095142e6e?w=800&q=85",
                        expandColorMatrix("KNITDR-SG", new BigDecimal("419000"), List.of(
                                new ColorSpec("Đen", "BLK", "https://images.unsplash.com/photo-1539008835657-9e8e9680c956?w=800&q=85", List.of("S", "M", "L"), List.of(), BigDecimal.ZERO),
                                new ColorSpec("Kem", "CRM", "https://images.unsplash.com/photo-1485968579580-b6d095142e6e?w=800&q=85", List.of("S", "M", "L"), List.of(), BigDecimal.ZERO),
                                new ColorSpec("Đỏ Rượu", "RED", "https://images.unsplash.com/photo-1595777457583-95e059d581b8?w=800&q=85", List.of("S", "M"), List.of("L"), new BigDecimal("10000"))))),

                new ProductSeed("tui-deo-cheo-mini-round-bag", "Túi Đeo Chéo Mini Round Shoulder Bag",
                        "Phom bán nguyệt hot trend siêu nhẹ, trượt nước nhẹ và chứa vừa điện thoại + ví + bình nước nhỏ.",
                        "Túi đeo chéo nylon nhăn phong cách tối giản Nhật Bản, dây đeo bản rộng điều chỉnh linh hoạt cho cả nam và nữ.",
                        new BigDecimal("199000"), new BigDecimal("269000"), catAcc, brandSaigon, urbanStore, true, 156, 4.9,
                        "https://images.unsplash.com/photo-1548036328-c9fa89d128fa?w=800&q=85",
                        "https://images.unsplash.com/photo-1590874103328-eac38a683ce7?w=800&q=85",
                        expandColorMatrix("ROUND-SG", new BigDecimal("199000"), List.of(
                                new ColorSpec("Đen", "BLK", "https://images.unsplash.com/photo-1548036328-c9fa89d128fa?w=800&q=85", freeSize, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Kem Be", "CRM", "https://images.unsplash.com/photo-1590874103328-eac38a683ce7?w=800&q=85", freeSize, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Xanh Rêu", "OLV", "https://images.unsplash.com/photo-1544816155-12df9643f363?w=800&q=85", freeSize, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Đỏ", "RED", "https://images.unsplash.com/photo-1597484661643-2f5fef640dd1?w=800&q=85", freeSize, List.of(), new BigDecimal("10000"))))),

                new ProductSeed("mu-luoi-trai-cotton-twill-ute", "Mũ Lưỡi Trai Cotton Twill UTE Minimal",
                        "Vải cotton chéo thoáng khí, khóa kim loại điều chỉnh vừa vặn mọi vòng đầu.",
                        "Nón lưỡi trai form mềm ôm đầu tự nhiên, vành cong chống nắng hiệu quả — phụ kiện hoàn thiện outfit đi học hằng ngày.",
                        new BigDecimal("139000"), new BigDecimal("189000"), catAcc, brandUte, officialStore, false, 94, 4.8,
                        "https://images.unsplash.com/photo-1588850561407-ed78c282e89b?w=800&q=85",
                        "https://images.unsplash.com/photo-1521369909029-2afed882baee?w=800&q=85",
                        expandColorMatrix("CAP-UTE", new BigDecimal("139000"), List.of(
                                new ColorSpec("Đen", "BLK", "https://images.unsplash.com/photo-1588850561407-ed78c282e89b?w=800&q=85", freeSize, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Be Sáng", "BGE", "https://images.unsplash.com/photo-1521369909029-2afed882baee?w=800&q=85", freeSize, List.of(), BigDecimal.ZERO),
                                new ColorSpec("Xanh Navy", "NVY", "https://images.unsplash.com/photo-1544022613-e87ca75a784a?w=800&q=85", freeSize, List.of(), BigDecimal.ZERO))))
        );

        for (ProductSeed spec : catalog) {
            seedProductIfMissing(spec);
        }
    }

    private List<VariantSeed> expandColorMatrix(String skuPrefix, BigDecimal basePrice, List<ColorSpec> colorSpecs) {
        List<VariantSeed> list = new java.util.ArrayList<>();
        int idx = 0;
        for (ColorSpec c : colorSpecs) {
            BigDecimal price = basePrice.add(c.priceDelta() != null ? c.priceDelta() : BigDecimal.ZERO);
            for (String sz : c.inStockSizes()) {
                String szCode = "Freesize".equalsIgnoreCase(sz) ? "F" : sz.toUpperCase();
                int stock = 12 + ((idx * 7 + sz.hashCode()) & 0x1F) % 24;
                list.add(new VariantSeed(skuPrefix + "-" + c.code() + "-" + szCode, sz, c.color(), price, stock, c.imageUrl()));
                idx++;
            }
            // Only keep genuine stock=0 rows on 3 flagship hot items so Admin's low-stock view stays crisp & realistic;
            // on other limited-size colors, omitting unavailable sizes still dims/crosses them out cleanly on the product page.
            if (List.of("HOOD-UTE", "HZP-SG", "UVP-CM").contains(skuPrefix)) {
                for (String sz : c.soldOutSizes()) {
                    String szCode = "Freesize".equalsIgnoreCase(sz) ? "F" : sz.toUpperCase();
                    list.add(new VariantSeed(skuPrefix + "-" + c.code() + "-" + szCode, sz, c.color(), price, 0, c.imageUrl()));
                    idx++;
                }
            }
        }
        return list;
    }

    private void syncVariantsForProduct(Product product, List<VariantSeed> desiredVariants) {
        Map<String, String> colorImgMap = new LinkedHashMap<>();
        for (VariantSeed v : desiredVariants) {
            if (v.color() != null && v.imageUrl() != null) {
                colorImgMap.putIfAbsent(v.color(), v.imageUrl());
            }
        }
        List<ProductVariant> existingList = variantRepository.findByProductIdAndActiveTrue(product.getId());
        Set<String> existingPairs = new LinkedHashSet<>();
        for (ProductVariant ev : existingList) {
            String pairKey = (ev.getSize() + "|" + ev.getColor()).toLowerCase();
            existingPairs.add(pairKey);
            if (ev.getColor() != null) {
                String mapped = colorImgMap.get(ev.getColor());
                if (mapped != null && !mapped.equals(ev.getImageUrl())) {
                    ev.setImageUrl(mapped);
                    variantRepository.save(ev);
                }
            }
        }
        for (VariantSeed v : desiredVariants) {
            String pairKey = (v.size() + "|" + v.color()).toLowerCase();
            if (!existingPairs.contains(pairKey) && !variantRepository.existsBySku(v.sku())) {
                variantRepository.save(ProductVariant.builder()
                        .product(product)
                        .sku(v.sku())
                        .size(v.size())
                        .color(v.color())
                        .imageUrl(v.imageUrl())
                        .price(v.price())
                        .stockQuantity(v.stock())
                        .active(true)
                        .build());
                existingPairs.add(pairKey);
            }
        }
    }

    private void seedProductIfMissing(ProductSeed spec) {
        Product existing = productRepository.findBySlug(spec.slug()).orElse(null);
        if (existing != null) {
            if (existing.getImages() != null) {
                boolean imgDirty = false;
                for (ProductImage img : existing.getImages()) {
                    if (img.getSecureUrl() != null && img.getSecureUrl().contains("1523205771623")) {
                        img.setSecureUrl(spec.primaryImage());
                        imgDirty = true;
                    }
                }
                if (imgDirty) {
                    productRepository.save(existing);
                }
            }
            syncVariantsForProduct(existing, spec.variants());
            return;
        }

        Product product = Product.builder()
                .name(spec.name())
                .slug(spec.slug())
                .shortDescription(spec.shortDescription())
                .description(spec.description())
                .basePrice(spec.basePrice())
                .originalPrice(spec.originalPrice())
                .category(spec.category())
                .brand(spec.brand())
                .store(spec.store())
                .status(Product.ProductStatus.ACTIVE)
                .isFeatured(spec.featured())
                .soldCount(spec.soldCount())
                .ratingAvg(spec.ratingAvg())
                .approved(true)
                .build();

        for (VariantSeed v : spec.variants()) {
            if (!variantRepository.existsBySku(v.sku())) {
                product.getVariants().add(ProductVariant.builder()
                        .product(product)
                        .sku(v.sku())
                        .size(v.size())
                        .color(v.color())
                        .imageUrl(v.imageUrl())
                        .price(v.price())
                        .stockQuantity(v.stock())
                        .active(true)
                        .build());
            }
        }
        product.getImages().add(ProductImage.builder()
                .product(product)
                .secureUrl(spec.primaryImage())
                .altText(spec.name())
                .isPrimary(true)
                .sortOrder(1)
                .build());
        if (spec.secondaryImage() != null) {
            product.getImages().add(ProductImage.builder()
                    .product(product)
                    .secureUrl(spec.secondaryImage())
                    .altText(spec.name() + " - góc khác")
                    .isPrimary(false)
                    .sortOrder(2)
                    .build());
        }
        productRepository.saveAndFlush(product);
    }

    private record ColorSpec(String color, String code, String imageUrl, List<String> inStockSizes, List<String> soldOutSizes, BigDecimal priceDelta) {}

    private record VariantSeed(String sku, String size, String color, BigDecimal price, int stock, String imageUrl) {}

    private record ProductSeed(
            String slug, String name, String shortDescription, String description,
            BigDecimal basePrice, BigDecimal originalPrice, Category category, Brand brand, Store store,
            boolean featured, int soldCount, double ratingAvg,
            String primaryImage, String secondaryImage, List<VariantSeed> variants) {}
}
