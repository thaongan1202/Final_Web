package com.utecommerce.service.impl;

import com.utecommerce.dto.auth.RegisterRequest;
import com.utecommerce.entity.OtpType;
import com.utecommerce.entity.Role;
import com.utecommerce.entity.User;
import com.utecommerce.repository.OtpTokenRepository;
import com.utecommerce.repository.UserRepository;
import com.utecommerce.service.AccountIdentityService;
import com.utecommerce.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;
    private final OtpTokenRepository otpTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final AccountIdentityService accountIdentityService;
    private final Clock clock;

    @Value("${utecommerce.auth.unverified-expiry-minutes:30}")
    private int unverifiedExpiryMinutes;

    @Override
    @Transactional
    public User register(RegisterRequest request) {
        String email = request.getEmail().trim().toLowerCase(Locale.ROOT);
        String username = request.getUsername().trim();

        if (!request.getPassword().equals(request.getConfirmPassword())) {
            throw new IllegalArgumentException("Mật khẩu và xác nhận mật khẩu không khớp!");
        }

        // Xử lý Gmail đã đăng ký trước đó nhưng chưa xác thực OTP
        Optional<User> existingByEmail = userRepository.findByEmail(email);
        if (existingByEmail.isPresent()) {
            User existing = existingByEmail.get();
            if (Boolean.TRUE.equals(existing.getEmailVerified())) {
                throw new IllegalArgumentException("Email đã tồn tại trong hệ thống: " + request.getEmail());
            }
            cleanupUnverifiedUser(existing);
        }

        // Kiểm tra trùng Username (nếu username thuộc tài khoản chưa xác thực quá hạn thì giải phóng luôn)
        Optional<User> existingByUsername = userRepository.findByUsernameIgnoreCase(username);
        if (existingByUsername.isPresent()) {
            User other = existingByUsername.get();
            if (Boolean.TRUE.equals(other.getEmailVerified())) {
                throw new IllegalArgumentException("Username đã tồn tại trong hệ thống: " + username);
            }
            LocalDateTime cutoff = LocalDateTime.now(clock).minusMinutes(Math.max(5, unverifiedExpiryMinutes));
            boolean hasActiveOtp = otpTokenRepository
                    .findTopByEmailAndOtpTypeAndUsedFalseOrderByCreatedAtDesc(other.getEmail(), OtpType.REGISTER)
                    .map(t -> !t.getExpiresAt().isBefore(LocalDateTime.now(clock)))
                    .orElse(false);
            if (!hasActiveOtp || (other.getCreatedAt() != null && other.getCreatedAt().isBefore(cutoff))) {
                cleanupUnverifiedUser(other);
            } else {
                throw new IllegalArgumentException("Username đang có tài khoản chờ xác thực OTP: " + username);
            }
        }

        User user = User.builder()
                .username(username)
                .fullName(request.getFullName().trim())
                .email(email)
                .phone(request.getPhone())
                .password(passwordEncoder.encode(request.getPassword()))
                .role(Role.ROLE_USER)
                .active(true)
                .emailVerified(false)
                .build();

        log.info("Registering new user with email (pending OTP verification): {}", user.getEmail());
        User saved = userRepository.saveAndFlush(user);
        accountIdentityService.requestRegistrationOtp(saved);
        return saved;
    }

    private void cleanupUnverifiedUser(User unverified) {
        log.info("Removing abandoned unverified account email={} username={} to allow fresh registration",
                unverified.getEmail(), unverified.getUsername());
        otpTokenRepository.deleteByEmailIgnoreCase(unverified.getEmail());
        userRepository.delete(unverified);
        userRepository.flush();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<User> findByEmail(String email) {
        return userRepository.findByEmail(email);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existsByEmail(String email) {
        return userRepository.existsByEmail(email);
    }
}
