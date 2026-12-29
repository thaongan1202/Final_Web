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
import com.utecommerce.entity.Product;
import com.utecommerce.entity.ProductImage;
import com.utecommerce.entity.ProductVariant;
import com.utecommerce.entity.Promotion;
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
import java.time.LocalDateTime;
import java.util.List;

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

            storeRepository.findBySlug("saigon-streetwear-lab")
                    .orElseGet(() -> storeRepository.save(Store.builder()
                            .name("Saigon Streetwear Lab")
                            .slug("saigon-streetwear-lab")
                            .description("Local brand áo thun boxy & hoodie trẻ trung đang chờ duyệt mở shop.")
                            .owner(pendingOwner)
                            .commission(basicComm)
                            .status(StoreStatus.PENDING)
                            .isOpen(true)
                            .build()));

            ensurePlatformPromotions();
            ensureCatalogRichProducts(officialStore, urbanStore);

            Product firstProduct = productRepository.findBySlug("ao-thun-nam-cotton-oversize-ute")
                    .orElseGet(() -> productRepository.findAll().stream().findFirst().orElse(null));
            if (firstProduct == null) {
                return;
            }
            if (firstProduct.getStore() == null || firstProduct.getSoldCount() == null || firstProduct.getSoldCount() < 15) {
                firstProduct.setStore(officialStore);
                firstProduct.setSoldCount(28);
                firstProduct.setRatingAvg(4.8);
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
                }
            }
        } catch (Exception ex) {
            log.warn("M4DemoDataInitializer skipped or partially applied: {}", ex.getMessage());
        }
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
        LocalDateTime now = LocalDateTime.now();
        Promotion utePromo = promotionRepository.findByCodeIgnoreCase("UTE2026").orElse(null);
        if (utePromo == null) {
            promotionRepository.save(Promotion.builder()
                    .code("UTE2026")
                    .title("YEAR-END DEALS · GIẢM 20%")
                    .bannerSubtitle("Ưu đãi lớn nhất cuối năm từ hàng loạt cửa hàng chính hãng trên sàn UTECommerce!")
                    .bannerTheme(Promotion.BannerTheme.RED)
                    .featuredOnHome(true)
                    .scope(Promotion.PromotionScope.PLATFORM)
                    .discountType(Promotion.DiscountType.PERCENTAGE)
                    .percentValue(20)
                    .maxDiscount(new BigDecimal("100000"))
                    .minOrderAmount(new BigDecimal("150000"))
                    .startsAt(now.minusDays(4))
                    .endsAt(now.plusDays(14))
                    .usageLimit(500)
                    .active(true)
                    .build());
        } else if (utePromo.getBannerSubtitle() == null) {
            utePromo.setTitle("YEAR-END DEALS · GIẢM 20%");
            utePromo.setBannerSubtitle("Ưu đãi lớn nhất cuối năm từ hàng loạt cửa hàng chính hãng trên sàn UTECommerce!");
            utePromo.setBannerTheme(Promotion.BannerTheme.RED);
            utePromo.setFeaturedOnHome(true);
            promotionRepository.save(utePromo);
        }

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

        if (!promotionRepository.existsByCodeIgnoreCase("BACK2UTE")) {
            promotionRepository.save(Promotion.builder()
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
                    .build());
        }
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
        return order;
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
        if (baseProduct.getImages() != null) {
            boolean updatedImg = false;
            for (ProductImage img : baseProduct.getImages()) {
                if (img.getSecureUrl() != null && img.getSecureUrl().contains("1521572267360-ee0c2909d518")) {
                    img.setSecureUrl("https://images.unsplash.com/photo-1521572163474-6864f9cf17ab?w=700");
                    updatedImg = true;
                }
            }
            if (baseProduct.getImages().size() < 2) {
                baseProduct.getImages().add(ProductImage.builder()
                        .product(baseProduct)
                        .secureUrl("https://images.unsplash.com/photo-1583743814966-8936f5b7be1a?w=700")
                        .altText(baseProduct.getName() + " - góc khác")
                        .isPrimary(false)
                        .sortOrder(2)
                        .build());
                updatedImg = true;
            }
            if (updatedImg) {
                productRepository.save(baseProduct);
            }
        }
        BigDecimal basePrice = baseProduct.getBasePrice() != null ? baseProduct.getBasePrice() : new BigDecimal("189000");
        List<VariantSeed> extraVariants = List.of(
                new VariantSeed("TSHIRT-UTE-BLK-M", "M", "Đen", basePrice, 24),
                new VariantSeed("TSHIRT-UTE-WHT-L", "L", "Trắng", basePrice, 32),
                new VariantSeed("TSHIRT-UTE-NVY-XL", "XL", "Xanh Navy", new BigDecimal("199000"), 15)
        );
        for (VariantSeed seed : extraVariants) {
            if (!variantRepository.existsBySku(seed.sku())) {
                variantRepository.save(ProductVariant.builder()
                        .product(baseProduct)
                        .sku(seed.sku())
                        .size(seed.size())
                        .color(seed.color())
                        .price(seed.price())
                        .stockQuantity(seed.stock())
                        .active(true)
                        .build());
            }
        }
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
                "Hoodie nỉ bông, bomber chống nắng và cardigan thời trang",
                "https://images.unsplash.com/photo-1556821840-3a63f95609a7?w=400");
        Category catDress = ensureCategory("vay-dam-nu", "Váy Đầm Thời Trang",
                "Đầm midi thanh lịch và chân váy xếp ly nữ tính",
                "https://images.unsplash.com/photo-1595777457583-95e059d581b8?w=400");
        Category catAcc = ensureCategory("phu-kien-tui-xach", "Phụ Kiện & Túi Xách",
                "Balo laptop chống nước, túi tote canvas cho sinh viên",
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

        List<ProductSeed> catalog = List.of(
                new ProductSeed("ao-polo-nam-pique-coolmax", "Áo Polo Nam Cotton Pique Thoáng Khí",
                        "Cổ bẻ đứng form, thấm hút mồ hôi vượt trội khi vận động.",
                        "Áo polo dệt mắt chim Cotton Pique co giãn 4 chiều, đường may tỉ mỉ, phù hợp đi học lẫn đi làm.",
                        new BigDecimal("219000"), new BigDecimal("299000"), catPolo, brandCool, officialStore, true, 95, 4.9,
                        "https://images.unsplash.com/photo-1586363104862-3a5e2ab60d99?w=700",
                        "https://images.unsplash.com/photo-1581655353564-df123a1eb820?w=700",
                        List.of(
                                new VariantSeed("POLO-CM-BLK-M", "M", "Đen", new BigDecimal("219000"), 35),
                                new VariantSeed("POLO-CM-WHT-L", "L", "Trắng", new BigDecimal("219000"), 28),
                                new VariantSeed("POLO-CM-OLV-XL", "XL", "Xanh Rêu", new BigDecimal("229000"), 18))),
                new ProductSeed("ao-thun-nu-baby-tee-minimal", "Áo Thun Nữ Baby Tee Form Ôm Minimal",
                        "Cotton gân mềm mại, tôn dáng trẻ trung dễ phối cùng jeans.",
                        "Thiết kế Baby Tee cổ tròn thanh lịch, chất liệu thun gân cotton 95% thấm hút tốt không xù lông.",
                        new BigDecimal("149000"), new BigDecimal("199000"), catPolo, brandSaigon, urbanStore, true, 134, 4.8,
                        "https://images.unsplash.com/photo-1503342217505-b0a15ec3261c?w=700",
                        "https://images.unsplash.com/photo-1521572163474-6864f9cf17ab?w=700",
                        List.of(
                                new VariantSeed("BABY-SG-WHT-S", "S", "Trắng", new BigDecimal("149000"), 40),
                                new VariantSeed("BABY-SG-BLK-M", "M", "Đen", new BigDecimal("149000"), 30),
                                new VariantSeed("BABY-SG-PNK-L", "L", "Hồng Pastel", new BigDecimal("155000"), 14))),
                new ProductSeed("ao-so-mi-oxford-tay-dai", "Áo Sơ Mi Oxford Dài Tay Công Sở",
                        "Vải Oxford dày dặn ít nhăn, giữ form chuẩn suốt ngày dài.",
                        "Áo sơ mi dài tay cổ nút cài phong cách smart-casual, phù hợp sinh viên thuyết trình và dân văn phòng.",
                        new BigDecimal("289000"), new BigDecimal("360000"), catShirt, brandUrban, officialStore, true, 68, 4.7,
                        "https://images.unsplash.com/photo-1596755094514-f87e34085b2c?w=700",
                        "https://images.unsplash.com/photo-1602810318383-e386cc2a3ccf?w=700",
                        List.of(
                                new VariantSeed("SHIRT-OX-WHT-M", "M", "Trắng", new BigDecimal("289000"), 22),
                                new VariantSeed("SHIRT-OX-BLU-L", "L", "Xanh Dương", new BigDecimal("289000"), 25),
                                new VariantSeed("SHIRT-OX-GRY-XL", "XL", "Xám Khói", new BigDecimal("299000"), 12))),
                new ProductSeed("ao-so-mi-linen-form-rong", "Áo Sơ Mi Linen Đũi Unisex Form Rộng",
                        "Chất đũi lanh tự nhiên siêu nhẹ, thoáng mát cho ngày nắng.",
                        "Sơ mi cổ trụ tay ngắn/dài xắn gấu phong cách Hàn Quốc, mặc khoác ngoài áo thun cực chất.",
                        new BigDecimal("259000"), new BigDecimal("320000"), catShirt, brandSaigon, urbanStore, false, 42, 4.6,
                        "https://images.unsplash.com/photo-1598033129183-c4f50c736f10?w=700",
                        "https://images.unsplash.com/photo-1620012253295-c15cc3e65df4?w=700",
                        List.of(
                                new VariantSeed("LINEN-SG-BGE-M", "M", "Kem Be", new BigDecimal("259000"), 19),
                                new VariantSeed("LINEN-SG-WHT-L", "L", "Trắng", new BigDecimal("259000"), 24),
                                new VariantSeed("LINEN-SG-BRN-XL", "XL", "Nâu Cafe", new BigDecimal("269000"), 9))),
                new ProductSeed("quan-jean-nam-straight-fit", "Quần Jeans Nam Ống Đứng Straight Fit",
                        "Denim 12oz wash màu tự nhiên, che khuyết điểm chân tốt.",
                        "Quần jeans nam form ống đứng vừa vặn không quá ôm, khóa kéo YKK bền bỉ và túi sâu tiện lợi.",
                        new BigDecimal("389000"), new BigDecimal("490000"), catPants, brandUrban, officialStore, true, 112, 4.8,
                        "https://images.unsplash.com/photo-1542272604-787c3835535d?w=700",
                        "https://images.unsplash.com/photo-1541099649105-f69ad21f3246?w=700",
                        List.of(
                                new VariantSeed("JEAN-UR-IND-29", "29", "Xanh Đậm", new BigDecimal("389000"), 16),
                                new VariantSeed("JEAN-UR-BLK-30", "30", "Đen Wash", new BigDecimal("389000"), 27),
                                new VariantSeed("JEAN-UR-LGT-32", "32", "Xanh Nhạt", new BigDecimal("399000"), 14))),
                new ProductSeed("quan-kaki-chino-co-gian", "Quần Kaki Chino Co Giãn 4 Chiều",
                        "Kaki mềm mịn không bám bụi, linh hoạt vận động cả ngày.",
                        "Thiết kế quần tây kaki slim-straight lịch sự, dễ kết hợp sơ mi hoặc áo polo đi học, thực tập.",
                        new BigDecimal("319000"), new BigDecimal("399000"), catPants, brandCool, urbanStore, false, 56, 4.7,
                        "https://images.unsplash.com/photo-1473966968600-fa801b869a1a?w=700",
                        "https://images.unsplash.com/photo-1624378439575-d8705ad7ae80?w=700",
                        List.of(
                                new VariantSeed("KAKI-CM-BGE-30", "30", "Be Sáng", new BigDecimal("319000"), 20),
                                new VariantSeed("KAKI-CM-BLK-31", "31", "Đen", new BigDecimal("319000"), 26),
                                new VariantSeed("KAKI-CM-GRY-32", "32", "Xám Đậm", new BigDecimal("329000"), 11))),
                new ProductSeed("quan-jogger-ni-unisex-streetwear", "Quần Jogger Nỉ Chân Cua Streetwear",
                        "Lưng thun rút dây chắc chắn, bo gấu gọn gàng thể thao.",
                        "Chất nỉ chân cua dày vừa phải, thoáng khí cho khí hậu Sài Gòn, thích hợp mặc đi học hay tập gym.",
                        new BigDecimal("249000"), new BigDecimal("310000"), catPants, brandUte, officialStore, false, 35, 4.5,
                        "https://images.unsplash.com/photo-1552902865-b72c031ac5ea?w=700",
                        "https://images.unsplash.com/photo-1517438476312-10d79c077509?w=700",
                        List.of(
                                new VariantSeed("JOG-UTE-GRY-M", "M", "Xám Tiêu", new BigDecimal("249000"), 22),
                                new VariantSeed("JOG-UTE-BLK-L", "L", "Đen", new BigDecimal("249000"), 31),
                                new VariantSeed("JOG-UTE-NVY-XL", "XL", "Xanh Navy", new BigDecimal("259000"), 8))),
                new ProductSeed("ao-hoodie-zip-boxy-ute", "Áo Hoodie Zip Nỉ Bông Boxy UTE",
                        "Form boxy chuẩn streetwear, nón 2 lớp đứng form cực chất.",
                        "Áo khoác hoodie khóa kéo kim loại 2 chiều phiên bản UTECommerce, giữ ấm tốt khi ngồi phòng máy lạnh.",
                        new BigDecimal("429000"), new BigDecimal("550000"), catOuter, brandUte, officialStore, true, 165, 4.9,
                        "https://images.unsplash.com/photo-1556821840-3a63f95609a7?w=700",
                        "https://images.unsplash.com/photo-1578768079052-aa76e52ff62e?w=700",
                        List.of(
                                new VariantSeed("HOOD-UTE-BLK-M", "M", "Đen", new BigDecimal("429000"), 30),
                                new VariantSeed("HOOD-UTE-GRY-L", "L", "Xám Tiêu", new BigDecimal("429000"), 24),
                                new VariantSeed("HOOD-UTE-CRM-XL", "XL", "Kem", new BigDecimal("439000"), 15))),
                new ProductSeed("ao-khoac-bomber-du-2-lop", "Áo Khoác Bomber Dù Chống Nắng 2 Lớp",
                        "Vải dù trượt nước nhẹ, lót lưới thoáng khí chống tia UV.",
                        "Áo khoác bomber năng động với túi trong tiện đựng điện thoại, bo tay thun co giãn bền màu.",
                        new BigDecimal("399000"), new BigDecimal("480000"), catOuter, brandUrban, urbanStore, true, 84, 4.8,
                        "https://images.unsplash.com/photo-1591047139829-d91aecb6caea?w=700",
                        "https://images.unsplash.com/photo-1544022613-e87ca75a784a?w=700",
                        List.of(
                                new VariantSeed("BOMB-UR-BLK-M", "M", "Đen", new BigDecimal("399000"), 18),
                                new VariantSeed("BOMB-UR-OLV-L", "L", "Xanh Rêu", new BigDecimal("399000"), 25),
                                new VariantSeed("BOMB-UR-NVY-XL", "XL", "Xanh Đen", new BigDecimal("409000"), 12))),
                new ProductSeed("ao-khoac-cardigan-len-han-quoc", "Áo Khoác Cardigan Len Mỏng Phong Cách Hàn",
                        "Chất len dệt kim mịn nhẹ, không gây ngứa khi khoác ngoài.",
                        "Cardigan cài khuy dáng suông nhẹ nhàng, phù hợp khoác ngoài áo sơ mi hoặc đầm nữ tính.",
                        new BigDecimal("299000"), new BigDecimal("379000"), catOuter, brandSaigon, urbanStore, false, 22, 4.6,
                        "https://images.unsplash.com/photo-1434389677669-e08b4cac3105?w=700",
                        "https://images.unsplash.com/photo-1515886657613-9f3515b0c78f?w=700",
                        List.of(
                                new VariantSeed("CARD-SG-CRM-F", "Freesize", "Kem", new BigDecimal("299000"), 20),
                                new VariantSeed("CARD-SG-BLK-F", "Freesize", "Đen", new BigDecimal("299000"), 15))),
                new ProductSeed("dam-midi-xoe-co-vuong", "Đầm Midi Xòe Cổ Vuông Dáng Thanh Lịch",
                        "Eo chiết nhẹ tôn dáng, chất vải lụa tencel mát rượi.",
                        "Váy đầm midi thiết kế cổ vuông tay bồng nhẹ tinh tế, phù hợp đi tiệc nhẹ, chụp kỷ yếu hoặc dạo phố.",
                        new BigDecimal("359000"), new BigDecimal("450000"), catDress, brandSaigon, urbanStore, true, 74, 4.8,
                        "https://images.unsplash.com/photo-1595777457583-95e059d581b8?w=700",
                        "https://images.unsplash.com/photo-1572804013309-59a88b7e92f1?w=700",
                        List.of(
                                new VariantSeed("DRESS-SG-CRM-S", "S", "Trắng Kem", new BigDecimal("359000"), 16),
                                new VariantSeed("DRESS-SG-GRN-M", "M", "Xanh Bơ", new BigDecimal("359000"), 21),
                                new VariantSeed("DRESS-SG-BLK-L", "L", "Đen", new BigDecimal("369000"), 11))),
                new ProductSeed("chan-vay-xep-ly-chu-a", "Chân Váy Xếp Ly Chữ A Kèm Quần Bảo Hộ",
                        "Ly xếp sắc nét giữ nếp sau nhiều lần giặt, có quần lót trong.",
                        "Chân váy chữ A năng động dễ phối cùng baby tee hoặc sơ mi, cạp cao hack dáng tối ưu.",
                        new BigDecimal("219000"), new BigDecimal("279000"), catDress, brandSaigon, urbanStore, false, 48, 4.7,
                        "https://images.unsplash.com/photo-1583496661160-fb5886a0aaaa?w=700",
                        "https://images.unsplash.com/photo-1594633312681-425c7b97ccd1?w=700",
                        List.of(
                                new VariantSeed("SKIRT-SG-BLK-S", "S", "Đen", new BigDecimal("219000"), 25),
                                new VariantSeed("SKIRT-SG-BGE-M", "M", "Be", new BigDecimal("219000"), 19),
                                new VariantSeed("SKIRT-SG-GRY-L", "L", "Xám", new BigDecimal("219000"), 14))),
                new ProductSeed("balo-laptop-ute-waterproof", "Balo Laptop UTE Chống Thấm Nước 15.6 inch",
                        "Ngăn chống sốc dày dặn kèm cổng USB tiện lợi cho sinh viên IT.",
                        "Balo vải Oxford trượt nước cao cấp, quai đeo trợ lực êm vai, đựng vừa laptop 15.6 inch và giáo trình.",
                        new BigDecimal("349000"), new BigDecimal("450000"), catAcc, brandCool, officialStore, true, 121, 4.9,
                        "https://images.unsplash.com/photo-1553062407-98eeb64c6a62?w=700",
                        "https://images.unsplash.com/photo-1581605405669-fcdf81165afa?w=700",
                        List.of(
                                new VariantSeed("BALO-CM-BLK-F", "Freesize", "Đen", new BigDecimal("349000"), 40),
                                new VariantSeed("BALO-CM-GRY-F", "Freesize", "Xám", new BigDecimal("349000"), 22),
                                new VariantSeed("BALO-CM-NVY-F", "Freesize", "Xanh Navy", new BigDecimal("359000"), 18))),
                new ProductSeed("tui-tote-canvas-utecommerce", "Túi Tote Vải Canvas Dày Dặn Có Khóa Kéo",
                        "Canvas 16oz bền đẹp, đựng vừa tập A4 và iPad đi học.",
                        "Túi tote sinh viên có khóa kéo miệng và ngăn nhỏ bên trong, thân thiện môi trường và dễ giặt.",
                        new BigDecimal("119000"), new BigDecimal("159000"), catAcc, brandUte, officialStore, false, 8, 4.4,
                        "https://images.unsplash.com/photo-1544816155-12df9643f363?w=700",
                        "https://images.unsplash.com/photo-1597484661643-2f5fef640dd1?w=700",
                        List.of(
                                new VariantSeed("TOTE-UTE-CRM-F", "Freesize", "Trắng Kem", new BigDecimal("119000"), 55),
                                new VariantSeed("TOTE-UTE-BLK-F", "Freesize", "Đen", new BigDecimal("119000"), 42)))
        );

        for (ProductSeed spec : catalog) {
            seedProductIfMissing(spec);
        }
    }

    private void seedProductIfMissing(ProductSeed spec) {
        if (productRepository.existsBySlug(spec.slug())) {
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
        productRepository.save(product);
    }

    private record VariantSeed(String sku, String size, String color, BigDecimal price, int stock) {}

    private record ProductSeed(
            String slug, String name, String shortDescription, String description,
            BigDecimal basePrice, BigDecimal originalPrice, Category category, Brand brand, Store store,
            boolean featured, int soldCount, double ratingAvg,
            String primaryImage, String secondaryImage, List<VariantSeed> variants) {}
}
