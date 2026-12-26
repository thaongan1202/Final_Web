package com.utecommerce.repository;

import com.utecommerce.entity.Product;
import com.utecommerce.entity.WishlistItem;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface WishlistItemRepository extends JpaRepository<WishlistItem, Long> {
    List<WishlistItem> findByUserIdOrderByCreatedAtDesc(Long userId);

    @Query("SELECT w FROM WishlistItem w JOIN FETCH w.product p LEFT JOIN FETCH p.store s " +
           "WHERE w.user.id = :userId ORDER BY w.createdAt DESC")
    List<WishlistItem> findByUserIdWithProduct(@Param("userId") Long userId);

    boolean existsByUserIdAndProductId(Long userId, Long productId);
    void deleteByUserIdAndProductId(Long userId, Long productId);
    long countByProductId(Long productId);

    @Query("SELECT p FROM Product p LEFT JOIN WishlistItem w ON w.product.id = p.id " +
           "WHERE p.status = com.utecommerce.entity.Product.ProductStatus.ACTIVE " +
           "AND p.approved = true AND p.deletedAt IS NULL " +
           "GROUP BY p.id ORDER BY COUNT(w.id) DESC, p.soldCount DESC, p.id DESC")
    List<Product> findTopWishlistedProducts(Pageable pageable);
}
