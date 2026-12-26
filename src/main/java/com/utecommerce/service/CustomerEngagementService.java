package com.utecommerce.service;

import com.utecommerce.entity.ProductViewHistory;
import com.utecommerce.entity.StoreFollow;
import com.utecommerce.entity.WishlistItem;

import java.util.List;

public interface CustomerEngagementService {
    boolean toggleWishlist(Long userId, Long productId);
    boolean isWishlisted(Long userId, Long productId);
    long countProductWishlists(Long productId);
    List<WishlistItem> getUserWishlist(Long userId);

    void recordProductView(Long userId, Long productId);
    List<ProductViewHistory> getViewedProducts(Long userId);

    boolean toggleStoreFollow(Long userId, Long storeId);
    boolean isFollowingStore(Long userId, Long storeId);
    long countStoreFollowers(Long storeId);
    List<StoreFollow> getFollowedStores(Long userId);
}
