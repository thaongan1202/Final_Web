package com.utecommerce.repository;

import com.utecommerce.entity.OtpToken;
import com.utecommerce.entity.OtpType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public interface OtpTokenRepository extends JpaRepository<OtpToken, Long> {
    Optional<OtpToken> findTopByEmailAndOtpTypeAndUsedFalseOrderByCreatedAtDesc(String email, OtpType otpType);
    void deleteByEmailIgnoreCase(String email);
    void deleteByExpiresAtBefore(LocalDateTime cutoff);
}
