package com.utecommerce.controller.admin;

import com.utecommerce.dto.product.ProductDTO;
import com.utecommerce.dto.product.ProductFormRequest;
import com.utecommerce.dto.product.ProductVariantFormRequest;
import com.utecommerce.entity.Product;
import com.utecommerce.exception.BusinessException;
import com.utecommerce.service.BrandService;
import com.utecommerce.service.CategoryService;
import com.utecommerce.service.ProductImageService;
import com.utecommerce.service.ProductService;
import com.utecommerce.service.ProductVariantService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

@Controller
@RequestMapping("/admin/catalog-products")
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
@RequiredArgsConstructor
public class AdminProductController {

    private static final int DEFAULT_LOW_STOCK_THRESHOLD = 10;

    private final ProductService productService;
    private final CategoryService categoryService;
    private final BrandService brandService;
    private final ProductVariantService variantService;
    private final ProductImageService imageService;

    @GetMapping
    public String listProducts(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "categoryId", required = false) Long categoryId,
            @RequestParam(value = "brandId", required = false) Long brandId,
            @RequestParam(value = "status", required = false) Product.ProductStatus status,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "pageSize", defaultValue = "10") int pageSize,
            Model model
    ) {
        Pageable pageable = PageRequest.of(
                Math.max(0, page),
                Math.min(Math.max(pageSize, 1), 50),
                Sort.by(Sort.Direction.DESC, "createdAt")
        );

        Page<ProductDTO> productPage = productService.getAdminProducts(keyword, categoryId, brandId, status, pageable);

        model.addAttribute("products", productPage.getContent());
        model.addAttribute("currentPage", Math.max(0, page));
        model.addAttribute("totalPages", productPage.getTotalPages());
        model.addAttribute("totalItems", productPage.getTotalElements());
        model.addAttribute("keyword", keyword);
        model.addAttribute("selectedCategoryId", categoryId);
        model.addAttribute("selectedBrandId", brandId);
        model.addAttribute("selectedStatus", status);
        model.addAttribute("categories", categoryService.getAllCategoriesForAdmin());
        model.addAttribute("brands", brandService.getAllBrandsForAdmin());
        model.addAttribute("statuses", Product.ProductStatus.values());
        model.addAttribute("lowStockCount", variantService.countLowStockVariants(DEFAULT_LOW_STOCK_THRESHOLD));
        model.addAttribute("activeNav", "products");
        model.addAttribute("pageTitle", "Quản lý sản phẩm - UTECommerce Admin");
        return "admin/catalog/product-list";
    }

    @GetMapping("/new")
    public String showCreateForm(Model model) {
        model.addAttribute("productForm", new ProductFormRequest());
        populateFormOptions(model, false);
        model.addAttribute("pageTitle", "Thêm sản phẩm mới - UTECommerce Admin");
        return "admin/catalog/product-form";
    }

    @PostMapping
    public String createProduct(
            @Valid @ModelAttribute("productForm") ProductFormRequest form,
            BindingResult bindingResult,
            @RequestParam(value = "initialImages", required = false) List<MultipartFile> initialImages,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        if (bindingResult.hasErrors()) {
            populateFormOptions(model, false);
            model.addAttribute("pageTitle", "Thêm sản phẩm mới - UTECommerce Admin");
            return "admin/catalog/product-form";
        }

        try {
            ProductDTO created = productService.createProduct(form);

            // Nếu người dùng đính kèm ảnh ngay lúc tạo sản phẩm -> tải lên Cloudinary
            boolean hasFiles = initialImages != null && initialImages.stream().anyMatch(f -> f != null && !f.isEmpty());
            if (hasFiles) {
                try {
                    imageService.uploadProductImages(created.getId(), initialImages, created.getName());
                    redirectAttributes.addFlashAttribute("successMessage",
                            "Đã tạo sản phẩm và tải ảnh lên Cloudinary thành công!");
                } catch (BusinessException imgEx) {
                    redirectAttributes.addFlashAttribute("warningMessage",
                            "Đã tạo sản phẩm nhưng tải ảnh chưa thành công: " + imgEx.getMessage());
                }
            } else {
                redirectAttributes.addFlashAttribute("successMessage",
                        "Đã tạo sản phẩm \"" + created.getName() + "\" thành công! Bạn có thể thêm biến thể và ảnh gallery bên dưới.");
            }
            return "redirect:/admin/products/" + created.getId() + "/edit";
        } catch (BusinessException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            populateFormOptions(model, false);
            model.addAttribute("pageTitle", "Thêm sản phẩm mới - UTECommerce Admin");
            return "admin/catalog/product-form";
        }
    }

    @GetMapping("/{id}/edit")
    public String showEditForm(@PathVariable Long id, Model model) {
        ProductFormRequest form = productService.getProductFormById(id);
        ProductDTO productDetail = productService.getProductDetailForAdmin(id);

        model.addAttribute("productForm", form);
        populateEditContext(model, productDetail);
        populateFormOptions(model, true);
        model.addAttribute("pageTitle", "Chỉnh sửa sản phẩm - UTECommerce Admin");
        return "admin/catalog/product-form";
    }

    @PostMapping("/{id}")
    public String updateProduct(
            @PathVariable Long id,
            @Valid @ModelAttribute("productForm") ProductFormRequest form,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes
    ) {
        form.setId(id);
        if (bindingResult.hasErrors()) {
            populateEditContext(model, productService.getProductDetailForAdmin(id));
            populateFormOptions(model, true);
            model.addAttribute("pageTitle", "Chỉnh sửa sản phẩm - UTECommerce Admin");
            return "admin/catalog/product-form";
        }

        try {
            productService.updateProduct(id, form);
            redirectAttributes.addFlashAttribute("successMessage", "Cập nhật thông tin sản phẩm thành công!");
            return "redirect:/admin/products/" + id + "/edit";
        } catch (BusinessException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            populateEditContext(model, productService.getProductDetailForAdmin(id));
            populateFormOptions(model, true);
            model.addAttribute("pageTitle", "Chỉnh sửa sản phẩm - UTECommerce Admin");
            return "admin/catalog/product-form";
        }
    }

    @PostMapping("/{id}/status")
    public String updateStatus(
            @PathVariable Long id,
            @RequestParam("status") Product.ProductStatus status,
            RedirectAttributes redirectAttributes
    ) {
        try {
            productService.updateProductStatus(id, status);
            redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật trạng thái sản phẩm sang " + status.name() + ".");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/products";
    }

    @PostMapping("/{id}/delete")
    public String deleteProduct(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            productService.softDeleteProduct(id);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã ẩn/xóa mềm sản phẩm thành công (lịch sử đơn hàng vẫn được bảo toàn).");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/products";
    }

    @PostMapping("/{productId}/variants")
    public String addVariant(
            @PathVariable Long productId,
            @Valid @ModelAttribute("variantForm") ProductVariantFormRequest variantForm,
            BindingResult bindingResult,
            RedirectAttributes redirectAttributes
    ) {
        if (bindingResult.hasErrors()) {
            String msg = bindingResult.getAllErrors().get(0).getDefaultMessage();
            redirectAttributes.addFlashAttribute("errorMessage", "Dữ liệu biến thể chưa hợp lệ: " + msg);
            return "redirect:/admin/products/" + productId + "/edit#variants-section";
        }

        try {
            variantService.addVariant(productId, variantForm);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã thêm biến thể SKU " + variantForm.getSku().trim().toUpperCase() + " thành công!");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/products/" + productId + "/edit#variants-section";
    }

    @PostMapping("/{productId}/variants/{variantId}")
    public String updateVariant(
            @PathVariable Long productId,
            @PathVariable Long variantId,
            @Valid @ModelAttribute ProductVariantFormRequest variantForm,
            BindingResult bindingResult,
            RedirectAttributes redirectAttributes
    ) {
        if (bindingResult.hasErrors()) {
            String msg = bindingResult.getAllErrors().get(0).getDefaultMessage();
            redirectAttributes.addFlashAttribute("errorMessage", "Cập nhật biến thể thất bại: " + msg);
            return "redirect:/admin/products/" + productId + "/edit#variants-section";
        }

        try {
            variantService.updateVariant(productId, variantId, variantForm);
            redirectAttributes.addFlashAttribute("successMessage", "Cập nhật biến thể thành công!");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/products/" + productId + "/edit#variants-section";
    }

    @PostMapping("/{productId}/variants/{variantId}/stock")
    public String quickUpdateStock(
            @PathVariable Long productId,
            @PathVariable Long variantId,
            @RequestParam("stockQuantity") Integer stockQuantity,
            RedirectAttributes redirectAttributes
    ) {
        try {
            variantService.updateStock(variantId, stockQuantity);
            redirectAttributes.addFlashAttribute("successMessage", "Cập nhật tồn kho thành công!");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/products/" + productId + "/edit#variants-section";
    }

    @PostMapping("/{productId}/variants/{variantId}/delete")
    public String deleteVariant(
            @PathVariable Long productId,
            @PathVariable Long variantId,
            RedirectAttributes redirectAttributes
    ) {
        try {
            boolean hardDeleted = variantService.deleteOrDeactivateVariant(productId, variantId);
            if (hardDeleted) {
                redirectAttributes.addFlashAttribute("successMessage", "Đã xóa biến thể thành công!");
            } else {
                redirectAttributes.addFlashAttribute("warningMessage",
                        "Biến thể đã phát sinh đơn hàng/giỏ hàng nên đã được chuyển sang trạng thái Ngừng bán để bảo toàn dữ liệu.");
            }
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/products/" + productId + "/edit#variants-section";
    }

 

    @PostMapping("/{productId}/images/upload")
    public String uploadProductImages(
            @PathVariable Long productId,
            @RequestParam("files") List<MultipartFile> files,
            @RequestParam(value = "altText", required = false) String altText,
            RedirectAttributes redirectAttributes
    ) {
        try {
            var uploaded = imageService.uploadProductImages(productId, files, altText);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã tải lên Cloudinary " + uploaded.size() + " ảnh thành công!");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/products/" + productId + "/edit#gallery-section";
    }

    @PostMapping("/{productId}/images/{imageId}/primary")
    public String setPrimaryImage(
            @PathVariable Long productId,
            @PathVariable Long imageId,
            RedirectAttributes redirectAttributes
    ) {
        try {
            imageService.setPrimaryImage(productId, imageId);
            redirectAttributes.addFlashAttribute("successMessage", "Đã đặt ảnh đại diện chính cho sản phẩm!");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/products/" + productId + "/edit#gallery-section";
    }

    @PostMapping("/{productId}/images/{imageId}/metadata")
    public String updateImageMetadata(
            @PathVariable Long productId,
            @PathVariable Long imageId,
            @RequestParam(value = "altText", required = false) String altText,
            @RequestParam(value = "sortOrder", required = false) Integer sortOrder,
            RedirectAttributes redirectAttributes
    ) {
        try {
            imageService.updateImageMetadata(productId, imageId, altText, sortOrder);
            redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật thứ tự và mô tả ảnh!");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/products/" + productId + "/edit#gallery-section";
    }

    @PostMapping("/{productId}/images/{imageId}/delete")
    public String deleteProductImage(
            @PathVariable Long productId,
            @PathVariable Long imageId,
            RedirectAttributes redirectAttributes
    ) {
        try {
            imageService.deleteProductImage(productId, imageId);
            redirectAttributes.addFlashAttribute("successMessage", "Đã xóa ảnh khỏi sản phẩm và Cloudinary!");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/products/" + productId + "/edit#gallery-section";
    }

    private void populateFormOptions(Model model, boolean isEdit) {
        model.addAttribute("categories", categoryService.getAllCategoriesForAdmin());
        model.addAttribute("brands", brandService.getAllBrandsForAdmin());
        model.addAttribute("statuses", Product.ProductStatus.values());
        model.addAttribute("isEdit", isEdit);
        model.addAttribute("activeNav", "products");
    }

    private void populateEditContext(Model model, ProductDTO productDetail) {
        model.addAttribute("productDetail", productDetail);
        model.addAttribute("variants", productDetail.getVariants());
        model.addAttribute("images", productDetail.getImages());
        if (!model.containsAttribute("variantForm")) {
            model.addAttribute("variantForm", ProductVariantFormRequest.builder()
                    .price(productDetail.getBasePrice())
                    .stockQuantity(10)
                    .active(true)
                    .build());
        }
    }
}
