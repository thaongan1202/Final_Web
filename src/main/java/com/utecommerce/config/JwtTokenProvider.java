package com.utecommerce.config;

import com.utecommerce.entity.User;
import jakarta.servlet.http.Cookie;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Chuẩn RFC 7519 JWT (HMAC-SHA256 / HS256) hỗ trợ đồng thời REST API (Authorization: Bearer)
 * và HttpOnly cookie (UTE_JWT) đồng bộ với phiên đăng nhập Spring Security.
 */
@Component
@Slf4j
public class JwtTokenProvider {

    public static final String JWT_COOKIE_NAME = "UTE_JWT";
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final Base64.Encoder B64_URL_ENC = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder B64_URL_DEC = Base64.getUrlDecoder();

    private final ObjectMapper objectMapper;
    private final byte[] secretBytes;
    private final long expirationMs;

    public JwtTokenProvider(
            ObjectMapper objectMapper,
            @Value("${utecommerce.jwt.secret:utecommerce-hcmute-nhom11-jwt-hs256-signing-secret-key-2026-secure}") String secret,
            @Value("${utecommerce.jwt.expiration-ms:86400000}") long expirationMs) {
        this.objectMapper = objectMapper;
        this.secretBytes = secret.getBytes(StandardCharsets.UTF_8);
        this.expirationMs = expirationMs;
    }

    public String generateToken(User user) {
        Instant now = Instant.now();
        Instant exp = now.plusMillis(expirationMs);

        Map<String, Object> header = new LinkedHashMap<>();
        header.put("alg", "HS256");
        header.put("typ", "JWT");

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("sub", user.getEmail());
        payload.put("uid", user.getId());
        payload.put("role", user.getRole() != null ? user.getRole().name() : "ROLE_USER");
        payload.put("iat", now.getEpochSecond());
        payload.put("exp", exp.getEpochSecond());

        try {
            String encodedHeader = B64_URL_ENC.encodeToString(objectMapper.writeValueAsBytes(header));
            String encodedPayload = B64_URL_ENC.encodeToString(objectMapper.writeValueAsBytes(payload));
            String signingInput = encodedHeader + "." + encodedPayload;
            String signature = B64_URL_ENC.encodeToString(hmacSha256(signingInput));
            return signingInput + "." + signature;
        } catch (Exception ex) {
            throw new IllegalStateException("Không thể khởi tạo JWT token", ex);
        }
    }

    public Optional<JwtClaims> validateAndParse(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        String[] parts = token.trim().split("\\.");
        if (parts.length != 3) {
            return Optional.empty();
        }
        try {
            String signingInput = parts[0] + "." + parts[1];
            byte[] expectedSig = hmacSha256(signingInput);
            byte[] providedSig = B64_URL_DEC.decode(parts[2]);
            if (!MessageDigest.isEqual(expectedSig, providedSig)) {
                return Optional.empty();
            }

            Map<String, Object> header = objectMapper.readValue(
                    B64_URL_DEC.decode(parts[0]), new TypeReference<>() {});
            if (!"HS256".equals(header.get("alg"))) {
                return Optional.empty();
            }

            Map<String, Object> claims = objectMapper.readValue(
                    B64_URL_DEC.decode(parts[1]), new TypeReference<>() {});
            Object expObj = claims.get("exp");
            Object subObj = claims.get("sub");
            if (!(expObj instanceof Number expNum) || !(subObj instanceof String subject) || subject.isBlank()) {
                return Optional.empty();
            }
            if (Instant.now().getEpochSecond() >= expNum.longValue()) {
                return Optional.empty();
            }
            Long uid = claims.get("uid") instanceof Number n ? n.longValue() : null;
            String role = claims.get("role") instanceof String r ? r : "ROLE_USER";
            return Optional.of(new JwtClaims(subject, uid, role, expNum.longValue()));
        } catch (Exception ex) {
            log.debug("Rejected invalid JWT token: {}", ex.getMessage());
            return Optional.empty();
        }
    }

    public Cookie createJwtCookie(String token, boolean secure) {
        Cookie cookie = new Cookie(JWT_COOKIE_NAME, token);
        cookie.setHttpOnly(true);
        cookie.setSecure(secure);
        cookie.setPath("/");
        cookie.setMaxAge((int) Math.max(60, expirationMs / 1000));
        cookie.setAttribute("SameSite", "Lax");
        return cookie;
    }

    public Cookie createClearCookie() {
        Cookie cookie = new Cookie(JWT_COOKIE_NAME, "");
        cookie.setHttpOnly(true);
        cookie.setPath("/");
        cookie.setMaxAge(0);
        return cookie;
    }

    public long getExpirationSeconds() {
        return expirationMs / 1000;
    }

    private byte[] hmacSha256(String data) throws Exception {
        Mac mac = Mac.getInstance(HMAC_ALGORITHM);
        mac.init(new SecretKeySpec(secretBytes, HMAC_ALGORITHM));
        return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
    }

    public record JwtClaims(String subject, Long userId, String role, long expiresAtEpochSeconds) {
    }
}
