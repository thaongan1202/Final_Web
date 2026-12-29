package com.utecommerce.controller.admin;

import com.utecommerce.dto.product.ProductImageDTO;
import com.utecommerce.exception.BusinessException;
import com.utecommerce.service.ProductImageService;
import com.utecommerce.service.ProductService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

@Controller
@RequestMapping("/admin/media")
@PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
@RequiredArgsConstructor
public class AdminMediaController {

    private final ProductImageService productImageService;
    private final ProductService productService;

    @GetMapping
    public String mediaGallery(
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "pageSize", defaultValue = "12") int pageSize,
            Model model
    ) {
        Pageable pageable = PageRequest.of(Math.max(0, page), Math.min(Math.max(pageSize, 1), 48));
        Page<ProductImageDTO> imagePage = productImageService.getAllImages(pageable);

        model.addAttribute("images", imagePage.getContent());
        model.addAttribute("products", productService.getAllProductsForAdminSelect());
        model.addAttribute("currentPage", Math.max(0, page));
        model.addAttribute("totalPages", imagePage.getTotalPages());
        model.addAttribute("totalItems", imagePage.getTotalElements());
        model.addAttribute("activeNav", "media");
        model.addAttribute("pageTitle", "Quản lý thư viện ảnh Cloudinary - UTECommerce Admin");
        return "admin/catalog/media-gallery";
    }

    @PostMapping("/upload")
    public String uploadMedia(
            @RequestParam("productId") Long productId,
            @RequestParam("files") List<MultipartFile> files,
            @RequestParam(value = "altText", required = false) String altText,
            RedirectAttributes redirectAttributes
    ) {
        try {
            var uploaded = productImageService.uploadProductImages(productId, files, altText);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Đã tải lên Cloudinary " + uploaded.size() + " ảnh thành công!");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/media";
    }

    @PostMapping("/{productId}/{imageId}/primary")
    public String setPrimary(
            @PathVariable Long productId,
            @PathVariable Long imageId,
            RedirectAttributes redirectAttributes
    ) {
        try {
            productImageService.setPrimaryImage(productId, imageId);
            redirectAttributes.addFlashAttribute("successMessage", "Đã đặt ảnh đại diện chính cho sản phẩm!");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/media";
    }

    @PostMapping("/{productId}/{imageId}/delete")
    public String deleteMedia(
            @PathVariable Long productId,
            @PathVariable Long imageId,
            RedirectAttributes redirectAttributes
    ) {
        try {
            productImageService.deleteProductImage(productId, imageId);
            redirectAttributes.addFlashAttribute("successMessage", "Đã xóa ảnh khỏi hệ thống và Cloudinary!");
        } catch (BusinessException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/media";
    }
}
