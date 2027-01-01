package com.utecommerce.controller;

import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.entity.Product;
import com.utecommerce.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Controller
@RequestMapping("/collections")
@RequiredArgsConstructor
public class CollectionController {

    private final ProductRepository productRepository;

    @GetMapping
    @Transactional(readOnly = true)
    public String listCollections(Model model) {
        List<CollectionView> collections = buildAllCollections();
        List<StylingCard> stylingCards = buildStylingCards();

        model.addAttribute("collections", collections);
        model.addAttribute("stylingCards", stylingCards);
        model.addAttribute("pageTitle", "Bộ Sưu Tập & Gợi Ý Phối Đồ (Styling) - UTECommerce");
        return "client/collections";
    }

    @GetMapping("/{slug}")
    @Transactional(readOnly = true)
    public String collectionDetail(@PathVariable String slug, Model model) {
        List<CollectionView> all = buildAllCollections();
        CollectionView current = all.stream()
                .filter(c -> c.slug().equalsIgnoreCase(slug))
                .findFirst()
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy bộ sưu tập: " + slug));

        List<CollectionView> others = all.stream()
                .filter(c -> !c.slug().equalsIgnoreCase(current.slug()))
                .toList();

        model.addAttribute("collection", current);
        model.addAttribute("otherCollections", others);
        model.addAttribute("pageTitle", current.title() + " - Bộ Sưu Tập UTECommerce");
        return "client/collection-detail";
    }

    private List<CollectionView> buildAllCollections() {
        List<CollectionSpec> specs = List.of(
                new CollectionSpec(
                        "campus-lifewear-2027",
                        "Campus LifeWear 2027",
                        "UTE LIFEWEAR",
                        "New!",
                        "Bộ sưu tập tối giản năng động cho ngày đi học — thoáng mát, dễ phối và bền đẹp suốt 4 mùa.",
                        "#14532D",
                        List.of(
                                "https://images.unsplash.com/photo-1556905055-8f358a7a47b2?w=1800&q=85",
                                "https://images.unsplash.com/photo-1490481651871-ab68de25d43d?w=1800&q=85",
                                "https://images.unsplash.com/photo-1523381210434-271e8be1f52b?w=1800&q=85"
                        ),
                        "https://images.unsplash.com/photo-1556905055-8f358a7a47b2?w=600&q=85",
                        List.of(
                                "ao-ni-co-keo-half-zip-pullover",
                                "ao-thun-nam-cotton-oversize-ute",
                                "ao-polo-nam-pique-coolmax",
                                "quan-ong-rong-pleated-wide-pants",
                                "ao-thun-dai-tay-waffle-thermal",
                                "ao-so-mi-oxford-tay-dai"
                        )
                ),
                new CollectionSpec(
                        "saigon-streetwear-drop",
                        "Saigon Streetwear Drop",
                        "UTE STREET",
                        "Hot!",
                        "Hoodie Boxy, Denim Trucker và UV Parka chống nắng công nghệ NANO chuẩn chất đường phố Sài Gòn.",
                        "#312E81",
                        List.of(
                                "https://images.unsplash.com/photo-1614975059251-992f11792b9f?w=1800&q=85",
                                "https://images.unsplash.com/photo-1556821840-3a63f95609a7?w=1800&q=85",
                                "https://images.unsplash.com/photo-1576995853123-5a10305d93c0?w=1800&q=85"
                        ),
                        "https://images.unsplash.com/photo-1614975059251-992f11792b9f?w=600&q=85",
                        List.of(
                                "ao-khoac-du-chong-nang-uv-parka",
                                "ao-hoodie-zip-boxy-ute",
                                "ao-khoac-denim-trucker-jacket",
                                "ao-khoac-bomber-du-2-lop",
                                "quan-jean-nam-straight-fit",
                                "quan-jogger-ni-unisex-streetwear"
                        )
                ),
                new CollectionSpec(
                        "minimalist-atelier",
                        "Minimalist Atelier & Tiệc Nhẹ",
                        "UTE ATELIER",
                        "New!",
                        "Đầm midi tencel, đầm len thu đông, cardigan len mềm và sơ mi linen thanh lịch cho mọi dịp đặc biệt.",
                        "#7F1D1D",
                        List.of(
                                "https://images.unsplash.com/photo-1485968579580-b6d095142e6e?w=1800&q=85",
                                "https://images.unsplash.com/photo-1595777457583-95e059d581b8?w=1800&q=85",
                                "https://images.unsplash.com/photo-1469334031218-e382a71b716b?w=1800&q=85"
                        ),
                        "https://images.unsplash.com/photo-1595777457583-95e059d581b8?w=600&q=85",
                        List.of(
                                "dam-midi-xoe-co-vuong",
                                "dam-len-bodycon-thu-dong",
                                "ao-khoac-cardigan-len-han-quoc",
                                "chan-vay-xep-ly-chu-a",
                                "ao-so-mi-linen-form-rong",
                                "ao-thun-nu-baby-tee-minimal"
                        )
                ),
                new CollectionSpec(
                        "ute-tech-accessories",
                        "UTE Tech & Campus Utility",
                        "UTE UTILITY",
                        "Limited",
                        "Balo laptop chống thấm 15.6 inch, túi bán nguyệt hot trend, túi tote canvas & mũ lưỡi trai tối giản.",
                        "#0F172A",
                        List.of(
                                "https://images.unsplash.com/photo-1553062407-98eeb64c6a62?w=1800&q=85",
                                "https://images.unsplash.com/photo-1548036328-c9fa89d128fa?w=1800&q=85",
                                "https://images.unsplash.com/photo-1544816155-12df9643f363?w=1800&q=85"
                        ),
                        "https://images.unsplash.com/photo-1553062407-98eeb64c6a62?w=600&q=85",
                        List.of(
                                "balo-laptop-ute-waterproof",
                                "tui-deo-cheo-mini-round-bag",
                                "tui-tote-canvas-utecommerce",
                                "mu-luoi-trai-cotton-twill-ute"
                        )
                )
        );

        List<CollectionView> views = new ArrayList<>();
        for (CollectionSpec spec : specs) {
            List<Product> products = spec.productSlugs().stream()
                    .map(s -> productRepository.findBySlugAndStatusAndDeletedAtIsNull(s, Product.ProductStatus.ACTIVE).orElse(null))
                    .filter(Objects::nonNull)
                    .toList();
            BigDecimal minPrice = products.stream()
                    .map(Product::getBasePrice)
                    .filter(Objects::nonNull)
                    .min(BigDecimal::compareTo)
                    .orElse(new BigDecimal("199000"));
            views.add(new CollectionView(
                    spec.slug(),
                    spec.title(),
                    spec.kicker(),
                    spec.badge(),
                    spec.subtitle(),
                    spec.accentColor(),
                    spec.motionFrames(),
                    spec.thumbUrl(),
                    minPrice,
                    products
            ));
        }
        return views;
    }

    private List<StylingCard> buildStylingCards() {
        return List.of(
                new StylingCard(
                        "CAMPUS",
                        "Đi học",
                        "Soft Pastel Layering",
                        "Sweat Half-Zip Hồng Pastel phối Quần Tây Ống Rộng xám thanh lịch.",
                        "https://images.unsplash.com/photo-1556905055-8f358a7a47b2?w=800&q=85",
                        "ao-ni-co-keo-half-zip-pullover",
                        "499.000 đ"
                ),
                new StylingCard(
                        "STREET",
                        "Dạo phố",
                        "Urban UV Active Look",
                        "Áo khoác dù chống nắng NANO đỏ san hô kết hợp quần jeans ống đứng.",
                        "https://images.unsplash.com/photo-1614975059251-992f11792b9f?w=800&q=85",
                        "ao-khoac-du-chong-nang-uv-parka",
                        "549.000 đ"
                ),
                new StylingCard(
                        "OFFICE",
                        "Thuyết trình",
                        "Smart-Casual Oxford",
                        "Áo sơ mi Oxford dài tay kết hợp Quần Kaki Chino co giãn gọn gàng.",
                        "https://images.unsplash.com/photo-1596755094514-f87e34085b2c?w=800&q=85",
                        "ao-so-mi-oxford-tay-dai",
                        "289.000 đ"
                ),
                new StylingCard(
                        "STREET",
                        "Dạo phố",
                        "UTE Boxy Streetwear",
                        "Hoodie Zip Nỉ Bông Boxy phối cùng Quần Jogger và Balo chống thấm.",
                        "https://images.unsplash.com/photo-1556821840-3a63f95609a7?w=800&q=85",
                        "ao-hoodie-zip-boxy-ute",
                        "429.000 đ"
                ),
                new StylingCard(
                        "OFFICE",
                        "Thuyết trình",
                        "Minimalist Elegance",
                        "Đầm Midi Xòe Cổ Vuông chất tencel rủ nhẹ kết hợp Cardigan len mỏng.",
                        "https://images.unsplash.com/photo-1595777457583-95e059d581b8?w=800&q=85",
                        "dam-midi-xoe-co-vuong",
                        "359.000 đ"
                ),
                new StylingCard(
                        "CAMPUS",
                        "Đi học",
                        "Retro Denim Campus",
                        "Áo Khoác Denim Trucker khoác ngoài áo thun Waffle cổ tròn trắng kem.",
                        "https://images.unsplash.com/photo-1576995853123-5a10305d93c0?w=800&q=85",
                        "ao-khoac-denim-trucker-jacket",
                        "529.000 đ"
                ),
                new StylingCard(
                        "ACCESSORY",
                        "Phụ kiện",
                        "Daily Round Bag Minimal",
                        "Túi đeo chéo Mini Round siêu nhẹ đi cùng Baby Tee và chân váy xếp ly.",
                        "https://images.unsplash.com/photo-1548036328-c9fa89d128fa?w=800&q=85",
                        "tui-deo-cheo-mini-round-bag",
                        "199.000 đ"
                ),
                new StylingCard(
                        "ACCESSORY",
                        "Phụ kiện",
                        "IT Student Carryall",
                        "Balo Laptop 15.6\" chống thấm phối cùng Mũ lưỡi trai Cotton Twill tối giản.",
                        "https://images.unsplash.com/photo-1553062407-98eeb64c6a62?w=800&q=85",
                        "balo-laptop-ute-waterproof",
                        "349.000 đ"
                )
        );
    }

    private record CollectionSpec(
            String slug, String title, String kicker, String badge, String subtitle,
            String accentColor, List<String> motionFrames, String thumbUrl, List<String> productSlugs) {}

    public record CollectionView(
            String slug, String title, String kicker, String badge, String subtitle,
            String accentColor, List<String> motionFrames, String thumbUrl,
            BigDecimal startingPrice, List<Product> products) {}

    public record StylingCard(
            String group, String groupLabel, String title, String description,
            String imageUrl, String productSlug, String priceText) {}
}