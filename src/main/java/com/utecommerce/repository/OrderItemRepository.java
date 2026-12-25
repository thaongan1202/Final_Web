package com.utecommerce.repository;

import com.utecommerce.entity.OrderItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {
    List<OrderItem> findByOrderId(Long orderId);

    /** Cộng số lượng đã bán của sản phẩm khi đơn giao thành công. */
    @Modifying(flushAutomatically = true)
    @Query("UPDATE Product p SET p.soldCount = p.soldCount + :quantity WHERE p.id = :productId")
    int increaseSoldCount(@Param("productId") Long productId, @Param("quantity") int quantity);
}
