package com.utecommerce.repository;

import com.utecommerce.entity.ShippingCarrier;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ShippingCarrierRepository extends JpaRepository<ShippingCarrier, Long> {
    boolean existsByNameIgnoreCase(String name);
    Optional<ShippingCarrier> findByNameIgnoreCase(String name);
    List<ShippingCarrier> findAllByOrderByBaseFeeAsc();
    List<ShippingCarrier> findByActiveTrueOrderByBaseFeeAsc();
    long countByActiveTrue();
}
