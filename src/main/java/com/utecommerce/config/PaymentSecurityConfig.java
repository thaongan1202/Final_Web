package com.utecommerce.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Chuỗi bảo mật riêng cho IPN của VNPAY/MoMo: cổng thanh toán gọi server-to-server nên không có
 * phiên đăng nhập và CSRF token. Dữ liệu được xác thực bằng chữ ký HMAC trong PaymentService.
 */
@Configuration
public class PaymentSecurityConfig {

    @Bean
    @Order(1)
    public SecurityFilterChain paymentIpnFilterChain(HttpSecurity http) throws Exception {
        http
            .securityMatcher("/api/v1/payments/**")
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth.anyRequest().permitAll());
        return http.build();
    }
}
