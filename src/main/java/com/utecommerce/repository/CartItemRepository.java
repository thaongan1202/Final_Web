package com.utecommerce.repository;

import com.utecommerce.entity.CartItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CartItemRepository extends JpaRepository<CartItem, Long> {
    Optional<CartItem> findByCartIdAndVariantId(Long cartId, Long variantId);

    /** Tìm kèm điều kiện chủ giỏ, để user không sửa được giỏ của người khác. */
    Optional<CartItem> findByIdAndCartUserId(Long id, Long userId);

    @Query("SELECT ci FROM CartItem ci JOIN FETCH ci.variant v JOIN FETCH v.product p LEFT JOIN FETCH p.store " +
           "WHERE ci.cart.user.id = :userId ORDER BY ci.id")
    List<CartItem> findDetailedByUserId(@Param("userId") Long userId);

    @Query("SELECT COALESCE(SUM(ci.quantity), 0) FROM CartItem ci WHERE ci.cart.user.id = :userId")
    long sumQuantityByUserId(@Param("userId") Long userId);

    void deleteByCartId(Long cartId);

    void deleteByCartUserId(Long userId);
}
