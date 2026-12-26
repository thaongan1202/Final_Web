package com.utecommerce.service.impl;

import com.utecommerce.common.exception.BusinessException;
import com.utecommerce.entity.Product;
import com.utecommerce.entity.ProductViewHistory;
import com.utecommerce.entity.Store;
import com.utecommerce.entity.StoreFollow;
import com.utecommerce.entity.User;
import com.utecommerce.entity.WishlistItem;
import com.utecommerce.repository.ProductRepository;
import com.utecommerce.repository.ProductViewHistoryRepository;
import com.utecommerce.repository.StoreFollowRepository;
import com.utecommerce.repository.StoreRepository;
import com.utecommerce.repository.UserRepository;
import com.utecommerce.repository.WishlistItemRepository;
import com.utecommerce.service.CustomerEngagementService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CustomerEngagementServiceImpl implements CustomerEngagementService {

    private final WishlistItemRepository wishlistItemRepository;
    private final ProductViewHistoryRepository viewHistoryRepository;
    private final StoreFollowRepository storeFollowRepository;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final StoreRepository storeRepository;
    private final Clock clock;

    @Override
    @Transactional
    public boolean toggleWishlist(Long userId, Long productId) {
        if (wishlistItemRepository.existsByUserIdAndProductId(userId, productId)) {
            wishlistItemRepository.deleteByUserIdAndProductId(userId, productId);
            return false;
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy người dùng."));
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy sản phẩm."));
        wishlistItemRepository.save(WishlistItem.builder().user(user).product(product).build());
        return true;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isWishlisted(Long userId, Long productId) {
        return userId != null && productId != null
                && wishlistItemRepository.existsByUserIdAndProductId(userId, productId);
    }

    @Override
    @Transactional(readOnly = true)
    public long countProductWishlists(Long productId) {
        return productId == null ? 0L : wishlistItemRepository.countByProductId(productId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<WishlistItem> getUserWishlist(Long userId) {
        return wishlistItemRepository.findByUserIdWithProduct(userId);
    }

    @Override
    @Transactional
    public void recordProductView(Long userId, Long productId) {
        if (userId == null || productId == null) {
            return;
        }
        LocalDateTime now = LocalDateTime.now(clock);
        viewHistoryRepository.findByUserIdAndProductId(userId, productId).ifPresentOrElse(
                existing -> {
                    existing.setViewedAt(now);
                    viewHistoryRepository.save(existing);
                },
                () -> {
                    User user = userRepository.findById(userId).orElse(null);
                    Product product = productRepository.findById(productId).orElse(null);
                    if (user != null && product != null) {
                        viewHistoryRepository.save(ProductViewHistory.builder()
                                .user(user)
                                .product(product)
                                .viewedAt(now)
                                .build());
                    }
                }
        );
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProductViewHistory> getViewedProducts(Long userId) {
        List<ProductViewHistory> all = viewHistoryRepository.findByUserIdWithProduct(userId);
        return all.size() > 20 ? all.subList(0, 20) : all;
    }

    @Override
    @Transactional
    public boolean toggleStoreFollow(Long userId, Long storeId) {
        if (storeFollowRepository.existsByUserIdAndStoreId(userId, storeId)) {
            storeFollowRepository.deleteByUserIdAndStoreId(userId, storeId);
            return false;
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy người dùng."));
        Store store = storeRepository.findById(storeId)
                .orElseThrow(() -> BusinessException.notFound("Không tìm thấy cửa hàng."));
        storeFollowRepository.save(StoreFollow.builder().user(user).store(store).build());
        return true;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isFollowingStore(Long userId, Long storeId) {
        return userId != null && storeId != null
                && storeFollowRepository.existsByUserIdAndStoreId(userId, storeId);
    }

    @Override
    @Transactional(readOnly = true)
    public long countStoreFollowers(Long storeId) {
        return storeId == null ? 0L : storeFollowRepository.countByStoreId(storeId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<StoreFollow> getFollowedStores(Long userId) {
        return storeFollowRepository.findByUserIdWithStore(userId);
    }
}
