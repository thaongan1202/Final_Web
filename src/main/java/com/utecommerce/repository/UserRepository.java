package com.utecommerce.repository;

import com.utecommerce.entity.Role;
import com.utecommerce.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmail(String email);
    Optional<User> findByUsernameIgnoreCase(String username);
    List<User> findByEmailVerifiedFalseAndCreatedAtBefore(LocalDateTime cutoff);
    boolean existsByEmail(String email);
    boolean existsByEmailIgnoreCase(String email);
    boolean existsByUsernameIgnoreCase(String username);
    long countByRoleAndActiveTrue(Role role);

    @Query("SELECT u FROM User u " +
           "WHERE (:role IS NULL OR u.role = :role) " +
           "AND (:active IS NULL OR u.active = :active) " +
           "AND (:keyword IS NULL OR LOWER(u.fullName) LIKE LOWER(CONCAT('%', :keyword, '%')) " +
           "     OR LOWER(u.email) LIKE LOWER(CONCAT('%', :keyword, '%')) " +
           "     OR (u.phone IS NOT NULL AND u.phone LIKE CONCAT('%', :keyword, '%')))")
    Page<User> searchAdminUsers(
            @Param("keyword") String keyword,
            @Param("role") Role role,
            @Param("active") Boolean active,
            Pageable pageable);
}

