package com.utecommerce.controller;

import com.utecommerce.common.CurrentUserHelper;
import com.utecommerce.dto.product.BrandDTO;
import com.utecommerce.dto.product.CategoryDTO;
import com.utecommerce.dto.product.ProductDTO;
import com.utecommerce.dto.product.ProductSearchFilter;
import com.utecommerce.dto.review.CreateReviewRequest;
import com.utecommerce.exception.BusinessException;
import com.utecommerce.exception.ResourceNotFoundException;
import com.utecommerce.service.BrandService;
import com.utecommerce.service.CategoryService;
import com.utecommerce.service.ProductService;
import com.utecommerce.service.ReviewService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Controller
@RequestMapping("/products")
@RequiredArgsConstructor
public class ProductController {

    private static final Map<String, Sort> ALLOWED_SORTS = Map.of(
            "createdAt,desc", Sort.by(Sort.Direction.DESC, "createdAt"),
            "basePrice,asc", Sort.by(Sort.Direction.ASC, "basePrice"),
            "basePrice,desc", Sort.by(Sort.Direction.DESC, "basePrice"),
            "name,asc", Sort.by(Sort.Direction.ASC, "name")
    );

    private final ProductService productService;
    private final CategoryService categoryService;
    private final BrandService brandService;
    private final ReviewService reviewService;
    private final CurrentUserHelper currentUserHelper;

    @GetMapping
    public String listProducts(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "categoryId", required = false) Long categoryId,
            @RequestParam(value = "brandId", required = false) Long brandId,
            @RequestParam(value = "minPrice", required = false) BigDecimal minPrice,
            @RequestParam(value = "maxPrice", required = false) BigDecimal maxPrice,
            @RequestParam(value = "size", required = false) String clothingSize,
            @RequestParam(value = "color", required = false) String color,
            @RequestParam(value = "inStockOnly", required = false) Boolean inStockOnly,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "pageSize", defaultValue = "12") int pageSize,
            @RequestParam(value = "sort", defaultValue = "createdAt,desc") String sortParam,
            Model model
    ) {
        int safePage = Math.max(0, page);
        int safePageSize = Math.min(Math.max(pageSize, 1), 48);
        String resolvedSortKey = ALLOWED_SORTS.containsKey(sortParam) ? sortParam : "createdAt,desc";
        Sort sort = ALLOWED_SORTS.get(resolvedSortKey);
        Pageable pageable = PageRequest.of(safePage, safePageSize, sort);

        ProductSearchFilter filter = ProductSearchFilter.builder()
                .keyword(keyword != null ? keyword.trim() : null)
                .categoryId(categoryId)
                .brandId(brandId)
                .minPrice(minPrice)
                .maxPrice(maxPrice)
                .size(clothingSize != null ? clothingSize.trim() : null)
                .color(color != null ? color.trim() : null)
                .inStockOnly(inStockOnly)
                .sort(resolvedSortKey)
                .build();

        Page<ProductDTO> productPage;
        try {
            productPage = productService.discoverProducts(filter, pageable);
        } catch (BusinessException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            productPage = Page.empty(pageable);
        }

        List<CategoryDTO> categories = categoryService.getAllActiveCategories();
        List<BrandDTO> brands = brandService.getAllActiveBrands();
        List<String> availableSizes = productService.getAvailableFilterSizes();
        List<String> availableColors = productService.getAvailableFilterColors();

        model.addAttribute("products", productPage.getContent());
        model.addAttribute("currentPage", safePage);
        model.addAttribute("totalPages", productPage.getTotalPages());
        model.addAttribute("totalItems", productPage.getTotalElements());
        model.addAttribute("pageSize", safePageSize);
        model.addAttribute("sort", resolvedSortKey);
        model.addAttribute("filter", filter);

        model.addAttribute("keyword", filter.getKeyword());
        model.addAttribute("selectedCategoryId", categoryId);
        model.addAttribute("selectedBrandId", brandId);
        model.addAttribute("categories", categories);
        model.addAttribute("brands", brands);
        model.addAttribute("availableSizes", availableSizes);
        model.addAttribute("availableColors", availableColors);
        model.addAttribute("pageTitle", "Danh sách sản phẩm - UTECommerce");

        return "client/products";
    }

    @GetMapping("/{slug}")
    public String productDetail(@PathVariable String slug, Model model) {
        ProductDTO product = productService.getPublicProductBySlug(slug)
                .orElseThrow(() -> new ResourceNotFoundException("Sản phẩm không tồn tại hoặc đã ngừng kinh doanh."));

        List<ProductDTO> relatedProducts = productService.getRelatedProducts(
                product.getCategoryId(), product.getId(), 4);
        Long currentUserId = currentUserHelper.getCurrentUserIdOptional().orElse(null);

        model.addAttribute("product", product);
        model.addAttribute("relatedProducts", relatedProducts);
        model.addAttribute("reviewData", reviewService.getProductReviews(product.getId(), currentUserId));
        if (!model.containsAttribute("reviewForm")) {
            model.addAttribute("reviewForm", new CreateReviewRequest());
        }
        model.addAttribute("pageTitle", product.getName() + " - UTECommerce");
        return "client/product-detail";
    }
}
