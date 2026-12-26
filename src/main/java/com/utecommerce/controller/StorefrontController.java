package com.utecommerce.controller;

import com.utecommerce.common.CurrentUserHelper;
import com.utecommerce.entity.Product;
import com.utecommerce.entity.Store;
import com.utecommerce.service.CustomerEngagementService;
import com.utecommerce.service.VendorService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

@Controller
@RequestMapping("/stores")
@RequiredArgsConstructor
public class StorefrontController {

    private final VendorService vendorService;
    private final CustomerEngagementService engagementService;
    private final CurrentUserHelper currentUserHelper;

    @GetMapping
    public String listStores(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            Model model) {
        Page<Store> storePage = vendorService.getPublicActiveStores(
                keyword, PageRequest.of(Math.max(0, page), 12, Sort.by(Sort.Direction.DESC, "ratingAvg")));
        model.addAttribute("storePage", storePage);
        model.addAttribute("keyword", keyword);
        model.addAttribute("pageTitle", "Danh sách Cửa hàng (Shops) - UTECommerce");
        return "client/stores";
    }

    @GetMapping("/{slug}")
    public String storeDetail(@PathVariable String slug, Model model) {
        Store store = vendorService.getPublicStoreBySlug(slug);
        List<Product> products = vendorService.getPublicStoreProducts(store.getId());
        Long userId = currentUserHelper.getCurrentUserIdOptional().orElse(null);

        model.addAttribute("store", store);
        model.addAttribute("products", products);
        model.addAttribute("followerCount", engagementService.countStoreFollowers(store.getId()));
        model.addAttribute("isFollowing", engagementService.isFollowingStore(userId, store.getId()));
        model.addAttribute("pageTitle", store.getName() + " - Cửa hàng UTECommerce");
        return "client/store-detail";
    }
}
