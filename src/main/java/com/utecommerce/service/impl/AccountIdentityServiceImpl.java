package com.utecommerce.service.impl;

import com.utecommerce.entity.OtpToken;
import com.utecommerce.entity.OtpType;
import com.utecommerce.entity.User;
import com.utecommerce.repository.OtpTokenRepository;
import com.utecommerce.repository.UserRepository;
import com.utecommerce.service.AccountIdentityService;
import com.utecommerce.service.EmailService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class AccountIdentityServiceImpl implements AccountIdentityService {

    private static final int OTP_MINUTES = 5;
    private static final int MAX_ATTEMPTS = 5;
    private final SecureRandom secureRandom = new SecureRandom();

    private final UserRepository userRepository;
    private final OtpTokenRepository otpTokenRepository;
    private final EmailService emailService;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    @Override
    @Transactional
    public void requestRegistrationOtp(User user) {
        issueOtp(normalizeEmail(user.getEmail()), user.getFullName(), OtpType.REGISTER);
    }

    @Override
    @Transactional
    public void resendRegistrationOtp(String email) {
        String normalizedEmail = normalizeEmail(email);
        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy tài khoản với email này."));
        if (Boolean.TRUE.equals(user.getEmailVerified())) {
            throw new IllegalArgumentException("Tài khoản đã được kích hoạt, bạn có thể đăng nhập ngay.");
        }
        issueOtp(user.getEmail(), user.getFullName(), OtpType.REGISTER);
    }

    @Override
    @Transactional
    public boolean verifyRegistrationOtp(String email, String otp) {
        String normalizedEmail = normalizeEmail(email);
        User user = userRepository.findByEmail(normalizedEmail).orElse(null);
        OtpToken token = otpTokenRepository
                .findTopByEmailAndOtpTypeAndUsedFalseOrderByCreatedAtDesc(normalizedEmail, OtpType.REGISTER)
                .orElse(null);
        if (user == null || token == null || token.getAttemptCount() >= MAX_ATTEMPTS
                || token.getExpiresAt().isBefore(now())) {
            return false;
        }
        if (!constantTimeEquals(token.getOtpCode(), otp)) {
            token.setAttemptCount(token.getAttemptCount() + 1);
            otpTokenRepository.save(token);
            return false;
        }
        token.setUsed(true);
        user.setEmailVerified(true);
        userRepository.save(user);
        otpTokenRepository.save(token);
        return true;
    }

    @Override
    @Transactional
    public void requestPasswordReset(String email) {
        String normalizedEmail = normalizeEmail(email);
        userRepository.findByEmail(normalizedEmail).ifPresent(user -> issueOtp(
                user.getEmail(), user.getFullName(), OtpType.FORGOT_PASSWORD));
    }

    @Override
    @Transactional
    public boolean resetPassword(String email, String otp, String newPassword) {
        String normalizedEmail = normalizeEmail(email);
        User user = userRepository.findByEmail(normalizedEmail).orElse(null);
        OtpToken token = otpTokenRepository
                .findTopByEmailAndOtpTypeAndUsedFalseOrderByCreatedAtDesc(normalizedEmail, OtpType.FORGOT_PASSWORD)
                .orElse(null);
        if (user == null || token == null || token.getAttemptCount() >= MAX_ATTEMPTS
                || token.getExpiresAt().isBefore(now())) {
            return false;
        }
        if (!constantTimeEquals(token.getOtpCode(), otp)) {
            token.setAttemptCount(token.getAttemptCount() + 1);
            otpTokenRepository.save(token);
            return false;
        }
        token.setUsed(true);
        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);
        otpTokenRepository.save(token);
        return true;
    }

    @Override
    @Transactional
    public void requestEmailChange(User user, String newEmail) {
        String normalizedEmail = normalizeEmail(newEmail);
        if (!normalizedEmail.matches("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")) {
            throw new IllegalArgumentException("Gmail mới không hợp lệ.");
        }
        if (normalizedEmail.equalsIgnoreCase(user.getEmail())) {
            throw new IllegalArgumentException("Gmail mới đang trùng với Gmail hiện tại.");
        }
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new IllegalArgumentException("Gmail này đã được sử dụng.");
        }
        user.setPendingEmail(normalizedEmail);
        userRepository.save(user);
        issueOtp(normalizedEmail, user.getFullName(), OtpType.CHANGE_EMAIL);
    }

    @Override
    @Transactional
    public boolean confirmEmailChange(User user, String otp) {
        OtpToken token = otpTokenRepository
                .findTopByEmailAndOtpTypeAndUsedFalseOrderByCreatedAtDesc(user.getPendingEmail(), OtpType.CHANGE_EMAIL)
                .orElse(null);
        if (token == null || token.getAttemptCount() >= MAX_ATTEMPTS || token.getExpiresAt().isBefore(now())) {
            return false;
        }
        if (!constantTimeEquals(token.getOtpCode(), otp)) {
            token.setAttemptCount(token.getAttemptCount() + 1);
            otpTokenRepository.save(token);
            return false;
        }
        if (userRepository.existsByEmailIgnoreCase(user.getPendingEmail())) {
            token.setUsed(true);
            otpTokenRepository.save(token);
            return false;
        }
        token.setUsed(true);
        user.setEmail(user.getPendingEmail());
        user.setPendingEmail(null);
        user.setEmailVerified(true);
        userRepository.save(user);
        otpTokenRepository.save(token);
        return true;
    }

    private void issueOtp(String email, String fullName, OtpType type) {
        String code = String.format(Locale.ROOT, "%06d", secureRandom.nextInt(1_000_000));
        LocalDateTime now = now();
        otpTokenRepository.findTopByEmailAndOtpTypeAndUsedFalseOrderByCreatedAtDesc(email, type)
                .ifPresent(previous -> {
                    previous.setUsed(true);
                    otpTokenRepository.save(previous);
                });
        otpTokenRepository.save(OtpToken.builder()
                .email(email)
                .otpCode(code)
                .otpType(type)
                .expiresAt(now.plusMinutes(OTP_MINUTES))
                .used(false)
                .attemptCount(0)
                .build());
        emailService.sendOtpEmail(email, fullName, code, type);
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    private static String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean constantTimeEquals(String expected, String actual) {
        if (expected == null || actual == null) return false;
        return java.security.MessageDigest.isEqual(
                expected.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                actual.trim().getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
}
