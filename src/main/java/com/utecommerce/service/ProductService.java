package com.utecommerce.service;

import com.utecommerce.dto.product.ProductDTO;
import com.utecommerce.dto.product.ProductFormRequest;
import com.utecommerce.dto.product.ProductSearchFilter;
import com.utecommerce.entity.Product;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

public interface ProductService {

    List<ProductDTO> getFeaturedProducts();

    Page<ProductDTO> getAllProducts(Pageable pageable);

    Page<ProductDTO> searchProducts(String keyword, Pageable pageable);

    Page<ProductDTO> getProductsByCategory(Long categoryId, Pageable pageable);

    Page<ProductDTO> discoverProducts(ProductSearchFilter filter, Pageable pageable);

    Optional<ProductDTO> getProductBySlug(String slug);

    Optional<ProductDTO> getPublicProductBySlug(String slug);

    List<ProductDTO> getRelatedProducts(Long categoryId, Long excludeProductId, int limit);

    List<String> getAvailableFilterSizes();

    List<String> getAvailableFilterColors();

    // Admin Catalog CRUD 
    Page<ProductDTO> getAdminProducts(String keyword, Long categoryId, Long brandId, Product.ProductStatus status, Pageable pageable);

    List<ProductDTO> getAllProductsForAdminSelect();

    ProductDTO getProductDetailForAdmin(Long id);

    ProductFormRequest getProductFormById(Long id);

    ProductDTO createProduct(ProductFormRequest request);

    ProductDTO updateProduct(Long id, ProductFormRequest request);

    void updateProductStatus(Long id, Product.ProductStatus status);

    void softDeleteProduct(Long id);

    Product save(Product product);
}
