package com.utecommerce.repository;

import com.utecommerce.entity.Store;
import com.utecommerce.entity.StoreStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface StoreRepository extends JpaRepository<Store, Long> {

    Optional<Store> findBySlug(String slug);

    List<Store> findByOwnerId(Long ownerId);

    boolean existsByNameIgnoreCase(String name);

    boolean existsBySlug(String slug);

    long countByStatus(StoreStatus status);

    @Query(value = "SELECT s FROM Store s JOIN FETCH s.owner o LEFT JOIN FETCH s.commission c " +
                   "WHERE (:status IS NULL OR s.status = :status) " +
                   "AND (:keyword IS NULL OR LOWER(s.name) LIKE LOWER(CONCAT('%', :keyword, '%')) " +
                   "     OR LOWER(o.email) LIKE LOWER(CONCAT('%', :keyword, '%')))",
           countQuery = "SELECT COUNT(s) FROM Store s JOIN s.owner o " +
                        "WHERE (:status IS NULL OR s.status = :status) " +
                        "AND (:keyword IS NULL OR LOWER(s.name) LIKE LOWER(CONCAT('%', :keyword, '%')) " +
                        "     OR LOWER(o.email) LIKE LOWER(CONCAT('%', :keyword, '%')))")
    Page<Store> searchAdminStores(
            @Param("status") StoreStatus status,
            @Param("keyword") String keyword,
            Pageable pageable);

    @Query("SELECT s FROM Store s JOIN FETCH s.owner o LEFT JOIN FETCH s.commission c WHERE s.id = :id")
    Optional<Store> findByIdWithDetails(@Param("id") Long id);
}
