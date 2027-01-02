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
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Controller
@RequiredArgsConstructor
public class HomeController {

    private static final DateTimeFormatter SHORT_DATE = DateTimeFormatter.ofPattern("dd.MM");
    private static final DateTimeFormatter FULL_DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private final ProductService productService;
    private final CategoryService categoryService;
    private final ProductRepository productRepository;
    private final StoreRepository storeRepository;
    private final PromotionRepository promotionRepository;
    private final Clock clock;

    @GetMapping({"/", "/home"})
    @Transactional(readOnly = true)
    public String index(Model model) {
        List<CategoryDTO> categories = categoryService.getAllActiveCategories();
        List<ProductDTO> featuredProducts = productService.getFeaturedProducts();
        List<Product> topSellingOver10 = productRepository.findTopSellingOverThreshold(10, PageRequest.of(0, 16));
        var activeStores = storeRepository.searchAdminStores(StoreStatus.ACTIVE, null, PageRequest.of(0, 6)).getContent();
        List<Promotion> heroCampaigns = promotionRepository.findActiveHomeBannerCampaigns(LocalDateTime.now(clock));

        List<HeroSlide> heroSlides = new ArrayList<>();
        List<EventSpotlightItem> eventShowcaseItems = new ArrayList<>();
        Set<Long> seenShowcaseIds = new LinkedHashSet<>();

        for (Promotion promo : heroCampaigns) {
            String themeName = promo.getBannerTheme() != null ? promo.getBannerTheme().name() : "NEW_YEAR_BLUSH";
            String rangeShort = promo.getStartsAt().format(SHORT_DATE) + " ▸ " + promo.getEndsAt().format(SHORT_DATE);
            String rangeFull = "Ưu đãi có hạn từ " + promo.getStartsAt().format(SHORT_DATE) + " – " + promo.getEndsAt().format(FULL_DATE);
            String discountLabel = buildDiscountLabel(promo);

            // 1. Cover slide for the campaign (e.g. UNIQLO New Year Celebration cover)
            heroSlides.add(HeroSlide.cover(
                    promo.getCode(),
                    promo.getTitle(),
                    promo.getBannerSubtitle(),
                    themeName,
                    rangeShort,
                    rangeFull,
                    discountLabel,
                    promo.getEndsAt()
            ));

            // 2. Full-bleed Product Spotlight slides selected by Admin for this event
            if (promo.getFeaturedProducts() != null) {
                for (Product p : promo.getFeaturedProducts()) {
                    if (p == null || !p.isPubliclyVisible()) {
                        continue;
                    }
                    String rawImg = (p.getImages() != null && !p.getImages().isEmpty())
                            ? p.getImages().get(0).getSecureUrl()
                            : "https://images.unsplash.com/photo-1556905055-8f358a7a47b2?w=1800&q=85";
                    String heroImg = upgradeToHeroResolution(rawImg);
                    BigDecimal eventPrice = promo.computeEventSalePrice(p.getBasePrice());
                    BigDecimal strikePrice = (p.getOriginalPrice() != null && p.getOriginalPrice().compareTo(eventPrice) > 0)
                            ? p.getOriginalPrice()
                            : (p.getBasePrice().compareTo(eventPrice) > 0 ? p.getBasePrice() : null);

                    heroSlides.add(HeroSlide.product(
                            promo.getCode(),
                            promo.getTitle(),
                            themeName,
                            rangeFull,
                            discountLabel,
                            p.getName(),
                            p.getSlug(),
                            p.getShortDescription(),
                            p.getStore() != null ? p.getStore().getName() : "UTE Official Store",
                            heroImg,
                            eventPrice,
                            strikePrice
                    ));

                    if (seenShowcaseIds.add(p.getId())) {
                        eventShowcaseItems.add(new EventSpotlightItem(
                                p.getId(),
                                p.getName(),
                                p.getSlug(),
                                p.getShortDescription(),
                                rawImg,
                                p.getStore() != null ? p.getStore().getName() : "UTE Mall",
                                promo.getTitle(),
                                promo.getCode(),
                                rangeFull,
                                eventPrice,
                                strikePrice
                        ));
                    }
                }
            }
        }

        model.addAttribute("categories", categories);
        model.addAttribute("featuredProducts", featuredProducts);
        model.addAttribute("topSellingOver10", topSellingOver10);
        model.addAttribute("activeStores", activeStores);
        model.addAttribute("heroCampaigns", heroCampaigns);
        model.addAttribute("heroSlides", heroSlides);
        model.addAttribute("eventShowcaseItems", eventShowcaseItems);
        model.addAttribute("pageTitle", "UTECommerce - Sàn Thời Trang Đa Gian Hàng");
        return "client/home";
    }

    private String buildDiscountLabel(Promotion promo) {
        if (promo.getPercentValue() != null) {
            return "Giảm " + promo.getPercentValue() + "%";
        }
        if (promo.getFixedAmount() != null) {
            return "Giảm " + promo.getFixedAmount().longValue() + "đ";
        }
        return "Ưu đãi đặc biệt";
    }

    private String upgradeToHeroResolution(String url) {
        if (url == null || url.isBlank()) {
            return "https://images.unsplash.com/photo-1556905055-8f358a7a47b2?w=1800&q=85";
        }
        if (url.contains("images.unsplash.com") && url.contains("w=")) {
            return url.replaceAll("w=\\d+", "w=1800");
        }
        return url;
    }

    public record HeroSlide(
            String type,
            String promoCode,
            String campaignTitle,
            String subtitle,
            String themeName,
            String dateRangeShort,
            String dateRangeFull,
            String discountLabel,
            LocalDateTime endsAt,
            String productName,
            String productSlug,
            String storeName,
            String heroImageUrl,
            BigDecimal eventPrice,
            BigDecimal strikePrice
    ) {
        static HeroSlide cover(String code, String title, String subtitle, String themeName,
                               String rangeShort, String rangeFull, String discountLabel, LocalDateTime endsAt) {
            return new HeroSlide("COVER", code, title, subtitle, themeName, rangeShort, rangeFull, discountLabel,
                    endsAt, null, null, null, null, null, null);
        }

        static HeroSlide product(String code, String campaignTitle, String themeName, String rangeFull,
                                 String discountLabel, String productName, String productSlug, String shortDesc,
                                 String storeName, String heroImageUrl, BigDecimal eventPrice, BigDecimal strikePrice) {
            return new HeroSlide("PRODUCT", code, campaignTitle, shortDesc, themeName, null, rangeFull, discountLabel,
                    null, productName, productSlug, storeName, heroImageUrl, eventPrice, strikePrice);
        }
    }

    public record EventSpotlightItem(
            Long productId,
            String productName,
            String productSlug,
            String shortDescription,
            String imageUrl,
            String storeName,
            String campaignTitle,
            String promoCode,
            String dateRangeFull,
            BigDecimal eventPrice,
            BigDecimal strikePrice
    ) {}

    /** Endpoint siêu nhẹ không chạm DB để cron-job.org / UptimeRobot giữ Render thức 24/7 mà không tốn quota DB. */
    @GetMapping("/health")
    @ResponseBody
    public String health() {
        return "OK";
    }
}
