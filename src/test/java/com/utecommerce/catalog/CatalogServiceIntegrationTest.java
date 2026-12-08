package com.utecommerce.catalog;

import com.utecommerce.dto.product.BrandDTO;
import com.utecommerce.dto.product.BrandFormRequest;
import com.utecommerce.dto.product.CategoryDTO;
import com.utecommerce.dto.product.CategoryFormRequest;
import com.utecommerce.dto.product.ProductDTO;
import com.utecommerce.dto.product.ProductFormRequest;
import com.utecommerce.dto.product.ProductSearchFilter;
import com.utecommerce.dto.product.ProductVariantDTO;
import com.utecommerce.dto.product.ProductVariantFormRequest;
import com.utecommerce.dto.product.VariantSnapshotDTO;
import com.utecommerce.entity.Order;
import com.utecommerce.entity.OrderItem;
import com.utecommerce.entity.OrderStatus;
import com.utecommerce.entity.Product;
import com.utecommerce.entity.ProductVariant;
import com.utecommerce.entity.Role;
import com.utecommerce.entity.User;
import com.utecommerce.exception.BusinessException;
import com.utecommerce.repository.OrderItemRepository;
import com.utecommerce.repository.OrderRepository;
import com.utecommerce.repository.ProductVariantRepository;
import com.utecommerce.repository.UserRepository;
import com.utecommerce.service.BrandService;
import com.utecommerce.service.CategoryService;
import com.utecommerce.service.ProductService;
import com.utecommerce.service.ProductVariantService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class CatalogServiceIntegrationTest {

    @Autowired
    private CategoryService categoryService;

    @Autowired
    private BrandService brandService;

    @Autowired
    private ProductService productService;

    @Autowired
    private ProductVariantService variantService;

    @Autowired
    private ProductVariantRepository variantRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private OrderItemRepository orderItemRepository;

    @Test
    @DisplayName("M2-T01 & M2-T04: Tạo category, brand, product và nhiều variant size-color độc lập")
    void createCatalogAndIndependentVariantsSuccessfully() {
        String suffix = uniqueSuffix();

        CategoryDTO category = categoryService.createCategory(
                CategoryFormRequest.builder().name("Áo Khoác " + suffix).active(true).build(), null);
        BrandDTO brand = brandService.createBrand(
                BrandFormRequest.builder().name("UTE Street " + suffix).active(true).build(), null);

        ProductDTO product = productService.createProduct(ProductFormRequest.builder()
                .name("Áo Khoác Bomber " + suffix)
                .basePrice(new BigDecimal("450000"))
                .originalPrice(new BigDecimal("550000"))
                .categoryId(category.getId())
                .brandId(brand.getId())
                .status(Product.ProductStatus.ACTIVE)
                .isFeatured(true)
                .build());

        ProductVariantDTO vBlackM = variantService.addVariant(product.getId(), ProductVariantFormRequest.builder()
                .sku("BM-" + suffix + "-BLK-M")
                .size("M")
                .color("Đen")
                .price(new BigDecimal("450000"))
                .stockQuantity(12)
                .active(true)
                .build());

        ProductVariantDTO vWhiteL = variantService.addVariant(product.getId(), ProductVariantFormRequest.builder()
                .sku("BM-" + suffix + "-WHT-L")
                .size("L")
                .color("Trắng")
                .price(new BigDecimal("470000"))
                .stockQuantity(3)
                .active(true)
                .build());

        assertThat(vBlackM.getStockQuantity()).isEqualTo(12);
        assertThat(vWhiteL.getStockQuantity()).isEqualTo(3);

        // Cập nhật tồn kho variant M không ảnh hưởng variant L
        variantService.updateStock(vBlackM.getId(), 5);
        List<ProductVariantDTO> variants = variantService.getVariantsByProductId(product.getId());
        assertThat(variants).hasSize(2);
        assertThat(variants.stream().filter(v -> v.getId().equals(vBlackM.getId())).findFirst().orElseThrow().getStockQuantity())
                .isEqualTo(5);
        assertThat(variants.stream().filter(v -> v.getId().equals(vWhiteL.getId())).findFirst().orElseThrow().getStockQuantity())
                .isEqualTo(3);
    }

    @Test
    @DisplayName("M2-T02: Chặn tạo trùng slug sản phẩm và trùng SKU biến thể")
    void rejectDuplicateSlugAndDuplicateSku() {
        String suffix = uniqueSuffix();
        CategoryDTO category = categoryService.createCategory(
                CategoryFormRequest.builder().name("Quần Jean " + suffix).active(true).build(), null);

        ProductDTO product = productService.createProduct(ProductFormRequest.builder()
                .name("Quần Jean Nam " + suffix)
                .slug("quan-jean-" + suffix)
                .basePrice(new BigDecimal("350000"))
                .categoryId(category.getId())
                .status(Product.ProductStatus.ACTIVE)
                .build());

        // Trùng slug sản phẩm -> bị chặn
        assertThatThrownBy(() -> productService.createProduct(ProductFormRequest.builder()
                .name("Quần Jean Khác")
                .slug("quan-jean-" + suffix)
                .basePrice(new BigDecimal("390000"))
                .categoryId(category.getId())
                .status(Product.ProductStatus.ACTIVE)
                .build()))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo("DUPLICATE_SLUG");

        String sku = "JN-" + suffix + "-30";
        variantService.addVariant(product.getId(), ProductVariantFormRequest.builder()
                .sku(sku)
                .size("30")
                .color("Xanh")
                .price(new BigDecimal("350000"))
                .stockQuantity(10)
                .build());

        // Trùng SKU (kể cả khác chữ hoa/thường) -> bị chặn
        assertThatThrownBy(() -> variantService.addVariant(product.getId(), ProductVariantFormRequest.builder()
                .sku(sku.toLowerCase())
                .size("31")
                .color("Đen")
                .price(new BigDecimal("360000"))
                .stockQuantity(8)
                .build()))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo("DUPLICATE_SKU");
    }

    @Test
    @DisplayName("M2-T03: Chặn giá <= 0 và số lượng tồn kho âm")
    void rejectNegativePriceAndNegativeStock() {
        String suffix = uniqueSuffix();
        CategoryDTO category = categoryService.createCategory(
                CategoryFormRequest.builder().name("Sơ Mi " + suffix).active(true).build(), null);

        assertThatThrownBy(() -> productService.createProduct(ProductFormRequest.builder()
                .name("Áo Sơ Mi Lỗi Giá")
                .basePrice(new BigDecimal("-50000"))
                .categoryId(category.getId())
                .build()))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo("INVALID_PRICE");

        ProductDTO product = productService.createProduct(ProductFormRequest.builder()
                .name("Áo Sơ Mi Hợp Lệ " + suffix)
                .basePrice(new BigDecimal("290000"))
                .categoryId(category.getId())
                .build());

        assertThatThrownBy(() -> variantService.addVariant(product.getId(), ProductVariantFormRequest.builder()
                .sku("SM-" + suffix + "-NEG")
                .size("M")
                .color("Trắng")
                .price(new BigDecimal("290000"))
                .stockQuantity(-5)
                .build()))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo("INVALID_STOCK");
    }

    @Test
    @DisplayName("M2-T05 & M2-T06: Lọc public nhiều tiêu chí và ẩn hoàn toàn sản phẩm INACTIVE hoặc đã soft-delete")
    void publicDiscoveryFiltersAndExcludesInactiveOrDeletedProducts() {
        String suffix = uniqueSuffix();
        CategoryDTO category = categoryService.createCategory(
                CategoryFormRequest.builder().name("Hoodie " + suffix).active(true).build(), null);
        BrandDTO brand = brandService.createBrand(
                BrandFormRequest.builder().name("LocalBrand " + suffix).active(true).build(), null);

        ProductDTO activeProduct = productService.createProduct(ProductFormRequest.builder()
                .name("Hoodie Nỉ " + suffix)
                .basePrice(new BigDecimal("390000"))
                .categoryId(category.getId())
                .brandId(brand.getId())
                .status(Product.ProductStatus.ACTIVE)
                .build());
        variantService.addVariant(activeProduct.getId(), ProductVariantFormRequest.builder()
                .sku("HD-" + suffix + "-XL")
                .size("XL")
                .color("Xám")
                .price(new BigDecimal("390000"))
                .stockQuantity(7)
                .build());

        ProductDTO inactiveProduct = productService.createProduct(ProductFormRequest.builder()
                .name("Hoodie Ẩn " + suffix)
                .basePrice(new BigDecimal("390000"))
                .categoryId(category.getId())
                .brandId(brand.getId())
                .status(Product.ProductStatus.INACTIVE)
                .build());

        ProductDTO deletedProduct = productService.createProduct(ProductFormRequest.builder()
                .name("Hoodie Đã Xóa " + suffix)
                .basePrice(new BigDecimal("390000"))
                .categoryId(category.getId())
                .brandId(brand.getId())
                .status(Product.ProductStatus.ACTIVE)
                .build());
        productService.softDeleteProduct(deletedProduct.getId());

        ProductSearchFilter filter = ProductSearchFilter.builder()
                .keyword(suffix)
                .categoryId(category.getId())
                .brandId(brand.getId())
                .minPrice(new BigDecimal("300000"))
                .maxPrice(new BigDecimal("450000"))
                .size("XL")
                .color("Xám")
                .inStockOnly(true)
                .build();

        Page<ProductDTO> results = productService.discoverProducts(filter, PageRequest.of(0, 10));
        assertThat(results.getTotalElements()).isEqualTo(1);
        assertThat(results.getContent().get(0).getId()).isEqualTo(activeProduct.getId());

        // Kiểm tra detail public ẩn hoàn toàn sản phẩm INACTIVE và soft-delete
        assertThat(productService.getPublicProductBySlug(activeProduct.getSlug())).isPresent();
        assertThat(productService.getPublicProductBySlug(inactiveProduct.getSlug())).isEmpty();
        assertThat(productService.getPublicProductBySlug(deletedProduct.getSlug())).isEmpty();
    }

    @Test
    @DisplayName("M2-T08 & M2->M3 Contract: Low-stock theo variant và trừ/hoàn tồn kho atomic chống oversell")
    void lowStockViewAndAtomicStockContract() {
        String suffix = uniqueSuffix();
        CategoryDTO category = categoryService.createCategory(
                CategoryFormRequest.builder().name("Polo " + suffix).active(true).build(), null);
        ProductDTO product = productService.createProduct(ProductFormRequest.builder()
                .name("Áo Polo UTE " + suffix)
                .basePrice(new BigDecimal("220000"))
                .categoryId(category.getId())
                .status(Product.ProductStatus.ACTIVE)
                .build());

        ProductVariantDTO lowVariant = variantService.addVariant(product.getId(), ProductVariantFormRequest.builder()
                .sku("PL-" + suffix + "-S")
                .size("S")
                .color("Xanh Navy")
                .price(new BigDecimal("220000"))
                .stockQuantity(2)
                .build());

        Page<ProductVariantDTO> lowStockPage = variantService.getLowStockVariants(5, PageRequest.of(0, 20));
        assertThat(lowStockPage.getContent()).anyMatch(v -> v.getId().equals(lowVariant.getId()));

        // Kiểm tra VariantSnapshotDTO cho M3
        VariantSnapshotDTO snapshot = variantService.getVariantSnapshot(lowVariant.getId());
        assertThat(snapshot.getSku()).isEqualTo(lowVariant.getSku());
        assertThat(snapshot.isAvailableForQuantity(2)).isTrue();
        assertThat(snapshot.isAvailableForQuantity(3)).isFalse();

        // Trừ 2 sản phẩm thành công -> tồn còn 0
        variantService.decrementStockAtomically(lowVariant.getId(), 2);
        assertThat(variantService.getVariantSnapshot(lowVariant.getId()).getAvailableQuantity()).isZero();

        // Trừ thêm 1 sản phẩm khi tồn = 0 -> bị chặn chống oversell
        assertThatThrownBy(() -> variantService.decrementStockAtomically(lowVariant.getId(), 1))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo("INSUFFICIENT_STOCK");

        // Hoàn tồn kho atomic khi hủy đơn
        variantService.restoreStockAtomically(lowVariant.getId(), 2);
        assertThat(variantService.getVariantSnapshot(lowVariant.getId()).getAvailableQuantity()).isEqualTo(2);
    }

    @Test
    @DisplayName("M2-T11: Cập nhật tên/giá hoặc xóa mềm Product KHÔNG làm thay đổi snapshot OrderItem đã tạo")
    void updatingOrDeletingProductDoesNotAlterOrderItemSnapshot() {
        String suffix = uniqueSuffix();
        CategoryDTO category = categoryService.createCategory(
                CategoryFormRequest.builder().name("Váy " + suffix).active(true).build(), null);
        ProductDTO product = productService.createProduct(ProductFormRequest.builder()
                .name("Váy Chữ A Cổ Điển " + suffix)
                .basePrice(new BigDecimal("320000"))
                .categoryId(category.getId())
                .status(Product.ProductStatus.ACTIVE)
                .build());

        ProductVariantDTO variantDto = variantService.addVariant(product.getId(), ProductVariantFormRequest.builder()
                .sku("DR-" + suffix + "-M")
                .size("M")
                .color("Kem")
                .price(new BigDecimal("320000"))
                .stockQuantity(10)
                .build());

        User customer = userRepository.save(User.builder()
                .email("buyer-" + suffix + "@utecommerce.com")
                .password("hashed-pass")
                .fullName("Khách Hàng Test")
                .role(Role.ROLE_USER)
                .active(true)
                .build());

        ProductVariant variantEntity = variantRepository.findById(variantDto.getId()).orElseThrow();
        Order order = Order.builder()
                .orderCode("ORD-" + suffix)
                .user(customer)
                .status(OrderStatus.DELIVERED)
                .paymentMethod("COD")
                .paymentStatus("PAID")
                .subtotal(new BigDecimal("320000"))
                .totalAmount(new BigDecimal("320000"))
                .recipientName("Khách Hàng Test")
                .recipientPhone("0909123456")
                .shippingAddress("1 Võ Văn Ngân, Thủ Đức")
                .build();

        OrderItem item = OrderItem.builder()
                .order(order)
                .variant(variantEntity)
                .skuSnapshot(variantEntity.getSku())
                .productNameSnapshot(product.getName())
                .sizeSnapshot(variantEntity.getSize())
                .colorSnapshot(variantEntity.getColor())
                .quantity(1)
                .unitPrice(new BigDecimal("320000"))
                .lineTotal(new BigDecimal("320000"))
                .build();
        order.getItems().add(item);
        Order savedOrder = orderRepository.saveAndFlush(order);
        Long savedItemId = savedOrder.getItems().get(0).getId();

        // Admin đổi tên, đổi giá sản phẩm & xóa mềm sản phẩm + thử xóa biến thể
        productService.updateProduct(product.getId(), ProductFormRequest.builder()
                .name("Tên Đã Đổi Mới Hoàn Toàn")
                .basePrice(new BigDecimal("999000"))
                .categoryId(category.getId())
                .status(Product.ProductStatus.ACTIVE)
                .build());
        boolean hardDeleted = variantService.deleteOrDeactivateVariant(product.getId(), variantDto.getId());
        assertThat(hardDeleted).isFalse(); // Đã có đơn hàng -> chỉ deactivate để giữ lịch sử
        productService.softDeleteProduct(product.getId());

        // Snapshot trong OrderItem vẫn nguyên vẹn 100%
        OrderItem reloadedItem = orderItemRepository.findById(savedItemId).orElseThrow();
        assertThat(reloadedItem.getProductNameSnapshot()).isEqualTo("Váy Chữ A Cổ Điển " + suffix);
        assertThat(reloadedItem.getSkuSnapshot()).isEqualTo(("DR-" + suffix + "-M").toUpperCase());
        assertThat(reloadedItem.getUnitPrice()).isEqualByComparingTo(new BigDecimal("320000"));
    }

    private String uniqueSuffix() {
        return UUID.randomUUID().toString().substring(0, 8);
    }
}
