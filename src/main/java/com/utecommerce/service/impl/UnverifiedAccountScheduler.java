package com.utecommerce.service.impl;

import com.utecommerce.entity.Role;
import com.utecommerce.entity.User;
import com.utecommerce.repository.OrderRepository;
import com.utecommerce.repository.OtpTokenRepository;
import com.utecommerce.repository.StoreRepository;
import com.utecommerce.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Tự động xóa các tài khoản đăng ký chưa xác thực Email OTP sau thời gian quy định,
 * giải phóng Gmail/Username để khách có thể đăng ký lại về sau.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class UnverifiedAccountScheduler {

    private final UserRepository userRepository;
    private final OtpTokenRepository otpTokenRepository;
    private final OrderRepository orderRepository;
    private final StoreRepository storeRepository;
    private final Clock clock;

    @Value("${utecommerce.auth.unverified-expiry-minutes:30}")
    private int unverifiedExpiryMinutes;

    @Scheduled(initialDelay = 120_000, fixedDelayString = "${utecommerce.auth.cleanup-interval-ms:600000}")
    @Transactional
    public int purgeExpiredUnverifiedAccounts() {
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDateTime cutoff = now.minusMinutes(Math.max(1, unverifiedExpiryMinutes));

        otpTokenRepository.deleteByExpiresAtBefore(now.minusHours(24));

        List<User> expired = userRepository.findByEmailVerifiedFalseAndCreatedAtBefore(cutoff);
        int deletedCount = 0;
        for (User user : expired) {
            if (user.getRole() != Role.ROLE_USER
                    || (user.getEmail() != null && user.getEmail().toLowerCase().endsWith("@utecommerce.com"))
                    || !orderRepository.findByUserIdOrderByCreatedAtDesc(user.getId()).isEmpty()
                    || !storeRepository.findByOwnerId(user.getId()).isEmpty()) {
                continue;
            }
            otpTokenRepository.deleteByEmailIgnoreCase(user.getEmail());
            userRepository.delete(user);
            deletedCount++;
        }
        if (deletedCount > 0) {
            log.info("Purged {} unverified accounts older than {} minutes", deletedCount, unverifiedExpiryMinutes);
        }
        return deletedCount;
    }
}
