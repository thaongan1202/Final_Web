package com.utecommerce.catalog;

import com.utecommerce.dto.product.CategoryDTO;
import com.utecommerce.dto.product.CategoryFormRequest;
import com.utecommerce.dto.product.ProductDTO;
import com.utecommerce.dto.product.ProductFormRequest;
import com.utecommerce.entity.Product;
import com.utecommerce.service.CategoryService;
import com.utecommerce.service.ProductService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@SpringBootTest
class CatalogWebMvcSecurityTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private CategoryService categoryService;

    @Autowired
    private ProductService productService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
    }

    @Test
    @DisplayName("M2-T05 & M2-T06: Visitor duyệt /products với bộ lọc và không xem được sản phẩm INACTIVE")
    void publicCatalogBrowseAndHiddenInactiveProduct() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        CategoryDTO cat = categoryService.createCategory(
                CategoryFormRequest.builder().name("MVC Cat " + suffix).active(true).build(), null);

        ProductDTO activeProduct = productService.createProduct(ProductFormRequest.builder()
                .name("Áo Public " + suffix)
                .basePrice(new BigDecimal("200000"))
                .categoryId(cat.getId())
                .status(Product.ProductStatus.ACTIVE)
                .initialSku("PUB-" + suffix)
                .initialSize("L")
                .initialColor("Đen")
                .initialStock(5)
                .build());

        ProductDTO inactiveProduct = productService.createProduct(ProductFormRequest.builder()
                .name("Áo Hidden " + suffix)
                .basePrice(new BigDecimal("200000"))
                .categoryId(cat.getId())
                .status(Product.ProductStatus.INACTIVE)
                .build());

        mockMvc.perform(get("/products")
                        .param("keyword", suffix)
                        .param("categoryId", cat.getId().toString())
                        .param("size", "L")
                        .param("sort", "basePrice,asc"))
                .andExpect(status().isOk())
                .andExpect(view().name("client/products"))
                .andExpect(model().attribute("totalItems", 1L));

        mockMvc.perform(get("/products/" + activeProduct.getSlug()))
                .andExpect(status().isOk())
                .andExpect(view().name("client/product-detail"));

        mockMvc.perform(get("/products/" + inactiveProduct.getSlug()))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(username = "user@utecommerce.com", roles = "USER")
    @DisplayName("M2-T07: Tài khoản Customer (ROLE_USER) bị chặn 403 trên tất cả route /admin catalog")
    void customerBlockedFromAdminCatalogRoutes() throws Exception {
        mockMvc.perform(get("/admin/catalog-products")).andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/categories")).andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/brands")).andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/inventory/low-stock")).andExpect(status().isForbidden());
        mockMvc.perform(get("/admin/media")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin@utecommerce.com", roles = "ADMIN")
    @DisplayName("M2-T07b: Admin truy cập trang quản trị OK và POST thiếu CSRF bị chặn 403")
    void adminCanAccessCatalogAndCsrfIsEnforced() throws Exception {
        mockMvc.perform(get("/admin/catalog-products"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/catalog/product-list"));

        mockMvc.perform(get("/admin/categories"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/categories/index"));

        mockMvc.perform(get("/admin/brands"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/catalog/brand-list"));

        mockMvc.perform(get("/admin/inventory/low-stock"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/catalog/low-stock"));

        mockMvc.perform(get("/admin/media"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/catalog/media-gallery"));

        // Thiếu CSRF token khi POST -> bị Spring Security từ chối 403
        mockMvc.perform(post("/admin/brands")
                        .param("name", "Brand Without CSRF"))
                .andExpect(status().isForbidden());

        // Có CSRF token hợp lệ -> tạo thành công và redirect 3xx
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        mockMvc.perform(post("/admin/brands")
                        .with(csrf())
                        .param("name", "Brand Valid " + suffix)
                        .param("active", "true"))
                .andExpect(status().is3xxRedirection());
    }
}
