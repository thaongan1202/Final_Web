package com.utecommerce.service.impl;

import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.dto.cart.CartDTO;
import com.utecommerce.dto.cart.CartItemDTO;
import com.utecommerce.dto.cart.CartStoreGroupDTO;
import com.utecommerce.entity.Cart;
import com.utecommerce.entity.CartItem;
import com.utecommerce.entity.Product;
import com.utecommerce.entity.ProductImage;
import com.utecommerce.entity.ProductVariant;
import com.utecommerce.entity.Store;
import com.utecommerce.entity.StoreStatus;
import com.utecommerce.repository.CartItemRepository;
import com.utecommerce.repository.CartRepository;
import com.utecommerce.repository.ProductVariantRepository;
import com.utecommerce.repository.UserRepository;
import com.utecommerce.service.CartService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class CartServiceImpl implements CartService {

    static final int MAX_QUANTITY_PER_ITEM = 99;
    private static final String PLATFORM_STORE_NAME = "UTECommerce";

    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final ProductVariantRepository variantRepository;
    private final UserRepository userRepository;

    @Override
    @Transactional(readOnly = true)
    public CartDTO getCartByUserId(Long userId) {
        List<CartItemDTO> items = cartItemRepository.findDetailedByUserId(userId).stream()
                .map(this::toItemDTO)
                .toList();

        Map<Long, CartStoreGroupDTO> groups = new LinkedHashMap<>();
        for (CartItemDTO item : items) {
            groups.computeIfAbsent(item.getStoreId(), id -> CartStoreGroupDTO.builder()
                    .storeId(id)
                    .storeName(item.getStoreName())
                    .build()).getItems().add(item);
        }
        groups.values().forEach(group -> group.setSubtotal(sum(group.getItems())));

        return CartDTO.builder()
                .userId(userId)
                .items(items)
                .groups(new ArrayList<>(groups.values()))
                .totalAmount(sum(items))
                .totalQuantity(items.stream().mapToInt(CartItemDTO::getQuantity).sum())
                .build();
    }

    @Override
    @Transactional
    public CartDTO addToCart(Long userId, Long variantId, Integer quantity) {
        requireValidQuantity(quantity);
        ProductVariant variant = variantRepository.findById(variantId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy phân loại sản phẩm đã chọn."));

        Cart cart = cartRepository.findByUserIdForUpdate(userId)
                .orElseGet(() -> cartRepository.saveAndFlush(
                        Cart.builder().user(userRepository.getReferenceById(userId)).build()));
        CartItem item = cartItemRepository.findByCartIdAndVariantId(cart.getId(), variantId)
                .orElseGet(() -> CartItem.builder().cart(cart).variant(variant).quantity(0).build());

        int newQuantity = item.getQuantity() + quantity;
        requirePurchasable(variant, newQuantity);
        item.setQuantity(newQuantity);
        cartItemRepository.saveAndFlush(item);
        return getCartByUserId(userId);
    }

    @Override
    @Transactional
    public CartDTO updateQuantity(Long userId, Long cartItemId, Integer quantity) {
        requireValidQuantity(quantity);
        CartItem item = requireOwnItem(userId, cartItemId);
        requirePurchasable(item.getVariant(), quantity);
        item.setQuantity(quantity);
        cartItemRepository.saveAndFlush(item);
        return getCartByUserId(userId);
    }

    @Override
    @Transactional
    public void removeFromCart(Long userId, Long cartItemId) {
        cartItemRepository.delete(requireOwnItem(userId, cartItemId));
    }

    @Override
    @Transactional
    public void clearCart(Long userId) {
        cartItemRepository.deleteByCartUserId(userId);
    }

    @Override
    @Transactional(readOnly = true)
    public long countItems(Long userId) {
        return cartItemRepository.sumQuantityByUserId(userId);
    }

    private CartItem requireOwnItem(Long userId, Long cartItemId) {
        return cartItemRepository.findByIdAndCartUserId(cartItemId, userId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy sản phẩm trong giỏ hàng của bạn."));
    }

    private void requireValidQuantity(Integer quantity) {
        if (quantity == null || quantity < 1 || quantity > MAX_QUANTITY_PER_ITEM) {
            throw BusinessException.badRequest("Số lượng phải từ 1 đến " + MAX_QUANTITY_PER_ITEM + ".");
        }
    }

    private void requirePurchasable(ProductVariant variant, int quantity) {
        if (quantity > MAX_QUANTITY_PER_ITEM) {
            throw BusinessException.badRequest("Mỗi phân loại chỉ được mua tối đa " + MAX_QUANTITY_PER_ITEM + " sản phẩm.");
        }
        String problem = findProblem(variant, quantity);
        if (problem != null) {
            throw BusinessException.badRequest(problem);
        }
    }

    /** Null nếu mua được; ngược lại là lý do để hiển thị cho khách. */
    private String findProblem(ProductVariant variant, int quantity) {
        Product product = variant.getProduct();
        Store store = product.getStore();
        if (!Boolean.TRUE.equals(variant.getActive())
                || !product.isPubliclyVisible()
                || Boolean.FALSE.equals(product.getApproved())) {
            return "Sản phẩm đã ngừng kinh doanh.";
        }
        if (store != null && (store.getStatus() != StoreStatus.ACTIVE || Boolean.FALSE.equals(store.getIsOpen()))) {
            return "Shop đang tạm đóng cửa.";
        }
        int stock = variant.getStockQuantity() == null ? 0 : variant.getStockQuantity();
        if (stock <= 0) {
            return "Sản phẩm đã hết hàng.";
        }
        if (quantity > stock) {
            return "Chỉ còn " + stock + " sản phẩm trong kho.";
        }
        return null;
    }

    private CartItemDTO toItemDTO(CartItem item) {
        ProductVariant variant = item.getVariant();
        Product product = variant.getProduct();
        Store store = product.getStore();
        String imageUrl = product.getImages().stream()
                .min(Comparator.comparing(img -> !Boolean.TRUE.equals(img.getIsPrimary())))
                .map(ProductImage::getSecureUrl)
                .orElse(null);
        return CartItemDTO.builder()
                .id(item.getId())
                .variantId(variant.getId())
                .storeId(store != null ? store.getId() : null)
                .storeName(store != null ? store.getName() : PLATFORM_STORE_NAME)
                .productName(product.getName())
                .productSlug(product.getSlug())
                .imageUrl(imageUrl)
                .sku(variant.getSku())
                .size(variant.getSize())
                .color(variant.getColor())
                .unitPrice(variant.getPrice())
                .quantity(item.getQuantity())
                .availableQuantity(variant.getStockQuantity())
                .subtotal(item.getSubtotal())
                .problem(findProblem(variant, item.getQuantity()))
                .build();
    }

    private BigDecimal sum(List<CartItemDTO> items) {
        return items.stream().map(CartItemDTO::getSubtotal).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
