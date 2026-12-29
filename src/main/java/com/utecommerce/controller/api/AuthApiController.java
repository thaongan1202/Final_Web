package com.utecommerce.controller.api;

import com.utecommerce.common.CurrentUserHelper;
import com.utecommerce.config.JwtTokenProvider;
import com.utecommerce.entity.User;
import com.utecommerce.repository.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * REST API xác thực bằng JWT (HS256):
 * - POST /api/v1/auth/login : cấp Bearer Access Token + HttpOnly cookie UTE_JWT
 * - GET  /api/v1/auth/me    : trả về thông tin người dùng hiện tại qua Bearer JWT hoặc Cookie
 * - POST /api/v1/auth/logout: thu hồi cookie UTE_JWT
 */
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthApiController {

    private final AuthenticationManager authenticationManager;
    private final JwtTokenProvider jwtTokenProvider;
    private final UserRepository userRepository;
    private final CurrentUserHelper currentUserHelper;

    @PostMapping("/login")
    public ResponseEntity<Map<String, Object>> login(
            @RequestBody(required = false) LoginPayload payload,
            HttpServletRequest request,
            HttpServletResponse response) {
        if (payload == null || payload.username() == null || payload.username().isBlank()
                || payload.password() == null || payload.password().isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "Vui lòng nhập đầy đủ username/email và mật khẩu."));
        }
        String identity = payload.username().trim();
        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(identity, payload.password()));
        } catch (DisabledException ex) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("error", "Tài khoản chưa kích hoạt OTP qua Email hoặc đang bị khóa."));
        } catch (AuthenticationException ex) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Sai tài khoản hoặc mật khẩu."));
        }

        User user = (identity.contains("@")
                ? userRepository.findByEmail(identity.toLowerCase(Locale.ROOT))
                : userRepository.findByUsernameIgnoreCase(identity))
                .orElseThrow();

        String token = jwtTokenProvider.generateToken(user);
        response.addCookie(jwtTokenProvider.createJwtCookie(token, request.isSecure()));

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("accessToken", token);
        body.put("tokenType", "Bearer");
        body.put("expiresInSeconds", jwtTokenProvider.getExpirationSeconds());
        body.put("user", toUserSummary(user));
        return ResponseEntity.ok(body);
    }

    @GetMapping("/me")
    public ResponseEntity<Map<String, Object>> me() {
        User user = currentUserHelper.getCurrentUserOptional().orElse(null);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Chưa xác thực. Vui lòng gửi header Authorization: Bearer <JWT>."));
        }
        return ResponseEntity.ok(toUserSummary(user));
    }

    @PostMapping("/logout")
    public ResponseEntity<Map<String, Object>> logout(HttpServletResponse response) {
        response.addCookie(jwtTokenProvider.createClearCookie());
        return ResponseEntity.ok(Map.of("message", "Đã đăng xuất và xóa JWT cookie."));
    }

    private Map<String, Object> toUserSummary(User user) {
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("id", user.getId());
        summary.put("username", user.getUsername());
        summary.put("email", user.getEmail());
        summary.put("fullName", user.getFullName());
        summary.put("role", user.getRole() != null ? user.getRole().name() : null);
        summary.put("walletBalance", user.getWalletBalance() != null ? user.getWalletBalance() : BigDecimal.ZERO);
        return summary;
    }

    public record LoginPayload(String username, String password) {
    }
}
