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
import java.util.Locale;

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
            @RequestParam(required = false) String city,
            @RequestParam(required = false) Store.StoreType storeType,
            @RequestParam(required = false) Boolean clickCollect,
            @RequestParam(required = false) Boolean hasParking,
            @RequestParam(required = false) Boolean alteration,
            @RequestParam(required = false) Boolean inStoreExchange,
            @RequestParam(required = false) Boolean openOnly,
            @RequestParam(defaultValue = "0") int page,
            Model model) {
        Page<Store> allActivePage = vendorService.getPublicActiveStores(
                null, PageRequest.of(0, 100, Sort.by(Sort.Direction.DESC, "ratingAvg")));
        List<Store> allActive = allActivePage.getContent();

        String normalizedKw = keyword != null ? keyword.trim().toLowerCase(Locale.ROOT) : "";
        List<Store> filtered = allActive.stream()
                .filter(s -> normalizedKw.isEmpty()
                        || (s.getName() != null && s.getName().toLowerCase(Locale.ROOT).contains(normalizedKw))
                        || (s.getAddress() != null && s.getAddress().toLowerCase(Locale.ROOT).contains(normalizedKw))
                        || (s.getCity() != null && s.getCity().toLowerCase(Locale.ROOT).contains(normalizedKw)))
                .filter(s -> city == null || city.isBlank()
                        || (s.getCity() != null && s.getCity().equalsIgnoreCase(city.trim())))
                .filter(s -> storeType == null || s.getStoreType() == storeType)
                .filter(s -> !Boolean.TRUE.equals(clickCollect) || Boolean.TRUE.equals(s.getSupportClickCollect()))
                .filter(s -> !Boolean.TRUE.equals(hasParking) || Boolean.TRUE.equals(s.getHasParking()))
                .filter(s -> !Boolean.TRUE.equals(alteration) || Boolean.TRUE.equals(s.getSupportAlteration()))
                .filter(s -> !Boolean.TRUE.equals(inStoreExchange) || Boolean.TRUE.equals(s.getSupportInStoreExchange()))
                .filter(s -> !Boolean.TRUE.equals(openOnly) || Boolean.TRUE.equals(s.getIsOpen()))
                .toList();

        List<String> availableCities = allActive.stream()
                .map(Store::getCity)
                .filter(c -> c != null && !c.isBlank())
                .distinct()
                .sorted()
                .toList();

        model.addAttribute("storePage", allActivePage);
        model.addAttribute("stores", filtered);
        model.addAttribute("availableCities", availableCities);
        model.addAttribute("storeTypes", Store.StoreType.values());
        model.addAttribute("keyword", keyword);
        model.addAttribute("selectedCity", city);
        model.addAttribute("selectedStoreType", storeType);
        model.addAttribute("clickCollect", Boolean.TRUE.equals(clickCollect));
        model.addAttribute("hasParking", Boolean.TRUE.equals(hasParking));
        model.addAttribute("alteration", Boolean.TRUE.equals(alteration));
        model.addAttribute("inStoreExchange", Boolean.TRUE.equals(inStoreExchange));
        model.addAttribute("openOnly", Boolean.TRUE.equals(openOnly));
        model.addAttribute("pageTitle", "Hệ thống Cửa hàng & Bản đồ Dịch vụ - UTECommerce");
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
