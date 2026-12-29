package com.utecommerce.controller;

import com.utecommerce.dto.product.CategoryDTO;
import com.utecommerce.dto.product.ProductDTO;
import com.utecommerce.entity.Product;
import com.utecommerce.entity.Promotion;
import com.utecommerce.entity.StoreStatus;
import com.utecommerce.repository.ProductRepository;
import com.utecommerce.repository.PromotionRepository;
import com.utecommerce.repository.StoreRepository;
import com.utecommerce.service.CategoryService;
import com.utecommerce.service.ProductService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import java.time.LocalDateTime;
import java.util.List;

@Controller
@RequiredArgsConstructor
public class HomeController {

    private final ProductService productService;
    private final CategoryService categoryService;
    private final ProductRepository productRepository;
    private final StoreRepository storeRepository;
    private final PromotionRepository promotionRepository;

    @GetMapping({"/", "/home"})
    public String index(Model model) {
        List<CategoryDTO> categories = categoryService.getAllActiveCategories();
        List<ProductDTO> featuredProducts = productService.getFeaturedProducts();
        List<Product> topSellingOver10 = productRepository.findTopSellingOverThreshold(10, PageRequest.of(0, 12));
        var activeStores = storeRepository.searchAdminStores(StoreStatus.ACTIVE, null, PageRequest.of(0, 6)).getContent();
        List<Promotion> heroCampaigns = promotionRepository.findActiveHomeBannerCampaigns(LocalDateTime.now());

        model.addAttribute("categories", categories);
        model.addAttribute("featuredProducts", featuredProducts);
        model.addAttribute("topSellingOver10", topSellingOver10);
        model.addAttribute("activeStores", activeStores);
        model.addAttribute("heroCampaigns", heroCampaigns);
        model.addAttribute("pageTitle", "UTECommerce - Sàn Thời Trang Đa Gian Hàng");
        return "client/home";
    }

    /** Endpoint siêu nhẹ không chạm DB để cron-job.org / UptimeRobot giữ Render thức 24/7 mà không tốn quota DB. */
    @GetMapping("/health")
    @ResponseBody
    public String health() {
        return "OK";
    }
}
