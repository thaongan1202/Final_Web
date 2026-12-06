package com.utecommerce.repository;

import com.utecommerce.entity.Order;
import com.utecommerce.entity.OrderStatus;
import com.utecommerce.entity.Product;
import com.utecommerce.entity.ProductImage;
import com.utecommerce.entity.ProductVariant;
import com.utecommerce.entity.User;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Read-only query repository owned by M4 (Dashboard).
 * Queries Order, OrderItem, Product, ProductVariant, and User without modifying
 * or duplicating M1/M2/M3 repository files to avoid cross-module merge conflicts.
 */
@Repository
public class DashboardQueryRepository {

    @PersistenceContext
    private EntityManager entityManager;

    public BigDecimal sumRevenueByOrderStatus(OrderStatus status) {
        BigDecimal total = entityManager.createQuery(
                        "SELECT COALESCE(SUM(o.totalAmount), 0) FROM Order o WHERE o.status = :status",
                        BigDecimal.class)
                .setParameter("status", status)
                .getSingleResult();
        return total == null ? BigDecimal.ZERO : total;
    }

    public BigDecimal sumCommissionByOrderStatus(OrderStatus status) {
        BigDecimal total = entityManager.createQuery(
                        "SELECT COALESCE(SUM(o.commissionAmount), 0) FROM Order o WHERE o.status = :status",
                        BigDecimal.class)
                .setParameter("status", status)
                .getSingleResult();
        return total == null ? BigDecimal.ZERO : total;
    }

    public List<Object[]> findTopStoresByRevenue(OrderStatus status, int limit) {
        return entityManager.createQuery(
                        "SELECT s.id, s.name, ow.fullName, COALESCE(c.ratePercent, 0), " +
                        "COUNT(o), COALESCE(SUM(o.totalAmount), 0), " +
                        "COALESCE(SUM(o.commissionAmount), 0), COALESCE(SUM(o.storeNetAmount), 0) " +
                        "FROM Order o " +
                        "JOIN o.store s " +
                        "JOIN s.owner ow " +
                        "LEFT JOIN s.commission c " +
                        "WHERE o.status = :status " +
                        "GROUP BY s.id, s.name, ow.fullName, c.ratePercent " +
                        "ORDER BY SUM(o.totalAmount) DESC",
                        Object[].class)
                .setParameter("status", status)
                .setMaxResults(limit)
                .getResultList();
    }

    public List<Order> findOrdersByStatusBetween(OrderStatus status, LocalDateTime start, LocalDateTime end) {
        return entityManager.createQuery(
                        "SELECT o FROM Order o WHERE o.status = :status " +
                        "AND o.createdAt >= :start AND o.createdAt <= :end " +
                        "ORDER BY o.createdAt ASC",
                        Order.class)
                .setParameter("status", status)
                .setParameter("start", start)
                .setParameter("end", end)
                .getResultList();
    }

    public List<Object[]> countOrdersGroupedByStatus() {
        return entityManager.createQuery(
                        "SELECT o.status, COUNT(o) FROM Order o GROUP BY o.status",
                        Object[].class)
                .getResultList();
    }

    public List<User> findUsersCreatedBetween(LocalDateTime start, LocalDateTime end) {
        return entityManager.createQuery(
                        "SELECT u FROM User u WHERE u.createdAt >= :start AND u.createdAt <= :end " +
                        "ORDER BY u.createdAt ASC",
                        User.class)
                .setParameter("start", start)
                .setParameter("end", end)
                .getResultList();
    }

    public List<Object[]> findTopSellingProducts(OrderStatus status, int limit) {
        return entityManager.createQuery(
                        "SELECT p.id, p.name, SUM(oi.quantity), SUM(oi.lineTotal) " +
                        "FROM OrderItem oi " +
                        "JOIN oi.order o " +
                        "JOIN oi.variant v " +
                        "JOIN v.product p " +
                        "WHERE o.status = :status " +
                        "GROUP BY p.id, p.name " +
                        "ORDER BY SUM(oi.quantity) DESC, SUM(oi.lineTotal) DESC",
                        Object[].class)
                .setParameter("status", status)
                .setMaxResults(limit)
                .getResultList();
    }

    public Map<Long, String> findPrimaryImageUrlsByProductIds(Collection<Long> productIds) {
        if (productIds == null || productIds.isEmpty()) {
            return Map.of();
        }
        List<ProductImage> images = entityManager.createQuery(
                        "SELECT img FROM ProductImage img WHERE img.product.id IN :ids " +
                        "ORDER BY img.isPrimary DESC, img.sortOrder ASC, img.id ASC",
                        ProductImage.class)
                .setParameter("ids", productIds)
                .getResultList();
        Map<Long, String> result = new HashMap<>();
        for (ProductImage img : images) {
            result.putIfAbsent(img.getProduct().getId(), img.getSecureUrl());
        }
        return result;
    }

    public List<Order> findRecentOrders(int limit) {
        return entityManager.createQuery(
                        "SELECT o FROM Order o JOIN FETCH o.user u " +
                        "ORDER BY o.createdAt DESC, o.id DESC",
                        Order.class)
                .setMaxResults(limit)
                .getResultList();
    }

    public List<ProductVariant> findLowStockVariants(int threshold) {
        return entityManager.createQuery(
                        "SELECT v FROM ProductVariant v " +
                        "JOIN FETCH v.product p " +
                        "LEFT JOIN FETCH p.category c " +
                        "LEFT JOIN FETCH p.brand b " +
                        "WHERE v.active = true AND p.status = :activeStatus " +
                        "AND v.stockQuantity <= :threshold " +
                        "ORDER BY v.stockQuantity ASC, v.id ASC",
                        ProductVariant.class)
                .setParameter("activeStatus", Product.ProductStatus.ACTIVE)
                .setParameter("threshold", threshold)
                .getResultList();
    }
}
