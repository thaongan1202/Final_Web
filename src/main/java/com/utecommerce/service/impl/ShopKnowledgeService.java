package com.utecommerce.service.impl;

import com.utecommerce.dto.chat.AiChatMessage.ProductCard;
import com.utecommerce.entity.Order;
import com.utecommerce.entity.Product;
import com.utecommerce.entity.ProductVariant;
import com.utecommerce.entity.Promotion;
import com.utecommerce.repository.OrderRepository;
import com.utecommerce.repository.ProductRepository;
import com.utecommerce.repository.PromotionRepository;
import com.utecommerce.repository.ShippingCarrierRepository;
import com.utecommerce.util.OrderUi;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Dữ liệu thật của shop mà chatbox AI được phép dùng để trả lời: sản phẩm, voucher, phí ship, đơn của chính khách. */
@Service
@RequiredArgsConstructor
public class ShopKnowledgeService {

    /** Đủ cho quy mô đồ án; nếu catalog lớn hơn thì cần chuyển sang tìm kiếm bằng DB. */
    private static final int MAX_CATALOG = 300;
    private static final Pattern PRICE = Pattern.compile(
            "(duoi|toi da|khong qua|tren|tu)\\s+(\\d+(?:[.,]\\d+)*)\\s*(k|nghin|ngan|trieu|tr|d|dong|vnd)?\\b");
    private static final Set<String> STOP_WORDS = Set.of(
            "toi", "minh", "em", "anh", "chi", "ban", "shop", "co", "khong", "ko", "k", "cho", "xem", "tim", "mua",
            "muon", "can", "goi", "y", "tu", "van", "giup", "voi", "va", "la", "cua", "mot", "cai", "chiec", "nao", "gi",
            "mau", "san", "pham", "loai", "gia", "duoi", "tren", "khoang", "da", "qua", "nhe", "a", "oi", "di",
            "de", "nen", "hang", "con", "nay", "do", "re", "dep", "ben", "nhat", "nhung", "cac", "hay", "the", "thi");

    private final ProductRepository productRepository;
    private final PromotionRepository promotionRepository;
    private final ShippingCarrierRepository carrierRepository;
    private final OrderRepository orderRepository;
    private final OrderUi orderUi;

    @Value("${utecommerce.return.window-days:7}")
    private int returnWindowDays;

    /** Thông tin một sản phẩm đã đọc sẵn khỏi entity để dùng ngoài transaction. */
    public record ProductInfo(ProductCard card, String summary) {
    }

    private record PriceRange(BigDecimal min, BigDecimal max) {
        boolean contains(BigDecimal price) {
            return (min == null || price.compareTo(min) >= 0) && (max == null || price.compareTo(max) <= 0);
        }
    }

    /** Bỏ dấu, chữ thường, mọi ký tự khác chữ/số thành khoảng trắng (giữ dấu chấm, phẩy để đọc số tiền). */
    public static String normalize(String text) {
        String noAccent = Normalizer.normalize(text == null ? "" : text, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return noAccent.toLowerCase(Locale.ROOT).replace('đ', 'd').replaceAll("[^a-z0-9.,]+", " ").trim();
    }

    /** Sản phẩm khớp câu hỏi nhất; rỗng nếu câu hỏi không nhắc tới sản phẩm nào. */
    @Transactional(readOnly = true)
    public List<ProductInfo> searchProducts(String question, int limit) {
        // "từ 200k đến 400k": chữ "đến" bỏ dấu trùng với màu "đen" nên chỉ đổi khi đứng giữa hai mức giá
        String normalized = normalize(question)
                .replaceAll("(tu \\d[\\d.,]*\\s*(?:k|nghin|ngan|trieu|tr)?) den (?=\\d)", "$1 duoi ");
        PriceRange range = parsePrice(normalized);
        List<String> words = Arrays.stream(PRICE.matcher(normalized).replaceAll(" ").split("[\\s.,]+"))
                .filter(w -> !w.isBlank() && !STOP_WORDS.contains(w)).distinct().toList();
        boolean hasRange = range.min() != null || range.max() != null;

        record Scored(Product product, int score) {
        }
        List<Scored> scored = new ArrayList<>();
        for (Product product : publicProducts()) {
            if (!range.contains(product.getBasePrice())) {
                continue;
            }
            int score = score(product, words);
            if (score > 0 || (words.isEmpty() && hasRange)) {
                scored.add(new Scored(product, score));
            }
        }
        int best = scored.stream().mapToInt(Scored::score).max().orElse(0);
        return scored.stream()
                .filter(s -> s.score() * 10 >= best * 6)
                .sorted(Comparator.comparingInt(Scored::score).reversed())
                .limit(limit).map(s -> toInfo(s.product())).toList();
    }

    @Transactional(readOnly = true)
    public List<ProductInfo> bestSellers(int limit) {
        return publicProducts().stream().limit(limit).map(this::toInfo).toList();
    }

    @Transactional(readOnly = true)
    public List<String> usableVouchers() {
        return promotionRepository.findUsable(LocalDateTime.now(), List.of(-1L)).stream().map(this::describe).toList();
    }

    @Transactional(readOnly = true)
    public List<String> shippingOptions() {
        return carrierRepository.findByActiveTrueOrderByBaseFeeAsc().stream()
                .map(c -> c.getName() + ": " + orderUi.money(c.getBaseFee()) + " mỗi shop, dự kiến "
                        + c.getEstimatedDays() + " ngày").toList();
    }

    public String returnPolicy() {
        return "Đơn đã giao được yêu cầu đổi trả trong " + returnWindowDays
                + " ngày, kèm ảnh hoặc video minh chứng, tại mục Đổi trả trong tài khoản. Khi được duyệt, tiền hoàn về ví UTECommerce.";
    }

    public String paymentPolicy() {
        return "Shop nhận thanh toán khi nhận hàng (COD) và VNPAY. Nếu thanh toán online không thành công, "
                + "bạn có thể thanh toán lại hoặc đổi sang COD trong trang chi tiết đơn.";
    }

    /** Chỉ gồm mã đơn, trạng thái và tổng tiền; không lấy tên, số điện thoại hay địa chỉ. */
    @Transactional(readOnly = true)
    public List<String> recentOrders(Long userId) {
        return orderRepository.findByUserId(userId, PageRequest.of(0, 5, Sort.by(Sort.Direction.DESC, "id"))).stream()
                .map(this::describe).toList();
    }

    private List<Product> publicProducts() {
        return productRepository.findTopBestSellingProducts(PageRequest.of(0, MAX_CATALOG));
    }

    private int score(Product product, List<String> words) {
        Set<String> name = words(product.getName());
        Set<String> colors = words(product.getVariants().stream().map(ProductVariant::getColor)
                .filter(Objects::nonNull).collect(Collectors.joining(" ")));
        // "Thời Trang" có trong nhiều tên danh mục, bỏ dấu trùng với "thời tiết" và màu "trắng"
        Set<String> group = words(normalize((product.getCategory() == null ? "" : product.getCategory().getName()) + " "
                + (product.getBrand() == null ? "" : product.getBrand().getName())).replace("thoi trang", ""));
        Set<String> description = words(product.getShortDescription());
        int score = 0;
        for (String word : words) {
            if (name.contains(word)) {
                score += 3;
            } else if (colors.contains(word) || group.contains(word)) {
                score += 2;
            } else if (description.contains(word)) {
                score += 1;
            }
        }
        return score;
    }

    private static Set<String> words(String text) {
        return new LinkedHashSet<>(Arrays.asList(normalize(text).split("[\\s.,]+")));
    }

    private static PriceRange parsePrice(String normalized) {
        BigDecimal min = null;
        BigDecimal max = null;
        Matcher matcher = PRICE.matcher(normalized);
        while (matcher.find()) {
            String unit = matcher.group(3) == null ? "" : matcher.group(3);
            BigDecimal amount;
            if (unit.startsWith("tr")) {
                amount = new BigDecimal(matcher.group(2).replace(',', '.').replaceAll("\\.(?=.*\\.)", ""))
                        .multiply(BigDecimal.valueOf(1_000_000));
            } else {
                amount = new BigDecimal(matcher.group(2).replaceAll("[.,]", ""));
                if (amount.compareTo(BigDecimal.valueOf(1000)) < 0) {
                    amount = amount.multiply(BigDecimal.valueOf(1000)); // "dưới 300" và "dưới 300k" đều là 300.000đ
                }
            }
            if (matcher.group(1).equals("tren") || matcher.group(1).equals("tu")) {
                min = amount;
            } else {
                max = amount;
            }
        }
        return new PriceRange(min, max);
    }

    private ProductInfo toInfo(Product product) {
        List<ProductVariant> sellable = product.getVariants().stream().filter(ProductVariant::isSellable).toList();
        String colors = distinct(sellable, ProductVariant::getColor);
        String sizes = distinct(sellable, ProductVariant::getSize);
        String price = orderUi.money(product.getBasePrice());
        String image = product.getImages().isEmpty() ? null : product.getImages().get(0).getSecureUrl();
        String summary = "slug=" + product.getSlug() + " | " + product.getName() + " | giá " + price
                + " | " + (sellable.isEmpty() ? "hết hàng" : "còn hàng, màu: " + colors + ", size: " + sizes)
                + " | đã bán " + product.getSoldCount()
                + (product.getShortDescription() == null ? "" : " | " + product.getShortDescription());
        return new ProductInfo(new ProductCard(product.getName(), product.getSlug(), price, image), summary);
    }

    private static String distinct(List<ProductVariant> variants, java.util.function.Function<ProductVariant, String> field) {
        return variants.stream().map(field).filter(v -> v != null && !v.isBlank()).distinct()
                .collect(Collectors.joining(", "));
    }

    private String describe(Promotion p) {
        String benefit = p.getPercentValue() != null && p.getPercentValue() > 0
                ? "giảm " + p.getPercentValue() + "%" : "giảm " + orderUi.money(p.getFixedAmount());
        if (p.getDiscountType() == Promotion.DiscountType.SHIPPING_DISCOUNT) {
            benefit += " phí vận chuyển";
        }
        if (p.getMaxDiscount() != null && p.getMaxDiscount().signum() > 0) {
            benefit += ", tối đa " + orderUi.money(p.getMaxDiscount());
        }
        if (p.getMinOrderAmount() != null && p.getMinOrderAmount().signum() > 0) {
            benefit += ", đơn từ " + orderUi.money(p.getMinOrderAmount());
        }
        return p.getCode() + ": " + benefit;
    }

    private String describe(Order order) {
        return order.getOrderCode() + ": " + orderUi.label(order.getStatus()) + ", tổng "
                + orderUi.money(order.getTotalAmount()) + ", " + orderUi.paymentStatus(order.getPaymentStatus()).toLowerCase(Locale.ROOT);
    }
}
