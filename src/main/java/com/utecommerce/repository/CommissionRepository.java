package com.utecommerce.repository;

import com.utecommerce.entity.Commission;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CommissionRepository extends JpaRepository<Commission, Long> {
    boolean existsByNameIgnoreCase(String name);
    Optional<Commission> findByNameIgnoreCase(String name);
    List<Commission> findAllByOrderByRatePercentAsc();
    List<Commission> findByActiveTrueOrderByRatePercentAsc();
}
